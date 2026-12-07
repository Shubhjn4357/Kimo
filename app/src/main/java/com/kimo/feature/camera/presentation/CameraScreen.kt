package com.kimo.feature.camera.presentation

import android.Manifest
import android.app.Activity
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.kimo.core.media.NativeGallerySaver
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.combineCameraLookGradeSpec
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraColorMode
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CameraTool
import com.kimo.feature.camera.domain.model.RecordingPhase
import com.kimo.feature.camera.domain.model.TimerCountdownMode
import com.kimo.feature.camera.permissions.CameraPermissionManager
import com.kimo.feature.camera.presentation.components.CameraActiveToolSheet
import com.kimo.feature.camera.presentation.components.CameraEffectsBottomDock
import com.kimo.feature.camera.presentation.components.CameraEffectsSwipeCarousel
import com.kimo.feature.camera.presentation.components.CameraEffectsViewfinderSwipeLayer
import com.kimo.feature.camera.presentation.components.CameraModeCarousel
import com.kimo.feature.camera.presentation.components.CameraMusicBottomDrawer
import com.kimo.feature.camera.presentation.components.CameraOpenerEditDrawer
import com.kimo.feature.camera.presentation.components.CameraPreview
import com.kimo.feature.camera.presentation.components.CameraRetouchBottomDock
import com.kimo.feature.camera.presentation.components.CameraRetouchParam
import com.kimo.feature.camera.presentation.components.CameraRetouchParamSelector
import com.kimo.feature.camera.presentation.components.CameraRetouchTelemetryHeader
import com.kimo.feature.camera.presentation.components.CameraRetouchViewfinderSwipeLayer
import com.kimo.feature.camera.presentation.components.CameraStudioDialSelector
import com.kimo.feature.camera.presentation.components.CameraToolRail
import com.kimo.feature.camera.presentation.components.CameraToolsOptionWindow
import com.kimo.feature.camera.presentation.components.CameraTopBar
import com.kimo.feature.camera.presentation.components.CameraZoomSelector
import com.kimo.feature.camera.presentation.components.ClipReviewSheet
import com.kimo.feature.camera.presentation.components.FrostedCameraCircleIcon
import com.kimo.feature.camera.presentation.components.IphoneFilterBottomDock
import com.kimo.feature.camera.presentation.components.IphoneFilterViewfinderIndicator
import com.kimo.feature.camera.presentation.components.IphoneFilterViewfinderSwipeLayer
import com.kimo.feature.camera.presentation.components.IphoneStyleTelemetryHeader
import com.kimo.feature.camera.presentation.components.NothingLiveFilterStrip
import com.kimo.feature.camera.presentation.components.RecordButtonBar
import com.kimo.feature.camera.presentation.components.StoryboardSheet
import com.kimo.feature.camera.presentation.components.TeleprompterOverlay
import com.kimo.feature.camera.presentation.components.rememberIphoneFilterLiveDragState
import kotlinx.coroutines.delay
import java.io.File

/**
 * Full-bleed rounded Camera Studio (iPhone Reference Architecture — Zero Duplicate Controls):
 * - Minimal top bar (Import, Storyboard, live Recording timer, active Flash/HDR badges, Review badge).
 * - Smooth Big "D" semicircular radial zoom dial with focal-length equivalents.
 * - Clean shutter row (Effects | Shutter | Camera Tools) above bottom capsule mode bar (Video | Photo | Slow-Mo) + Flip.
 * - Unified frosted-glass Tools Option Window triggered by either Camera Tools tap or mode long-press.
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
    val recordingStartedNonce by viewModel.recordingStartedNonce.collectAsStateWithLifecycle()
    val nothingLutPresets by viewModel.nothingLutPresets.collectAsStateWithLifecycle()
    val activeNothingLutSlot by viewModel.activeNothingLutSlot.collectAsStateWithLifecycle()
    val nothingLutIntensity by viewModel.nothingLutIntensity.collectAsStateWithLifecycle()

    var showNothingLutStrip by remember { mutableStateOf(false) }
    var railExpanded by remember { mutableStateOf(true) }
    var railInteractionToken by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // Held as State<ImageBitmap?> (never read inside CameraScreen) so live filter thumbnails cause 0 parent recompositions
    val liveTileBitmapState = remember { mutableStateOf<ImageBitmap?>(null) }
    var sensorUiRotationDeg by remember { mutableFloatStateOf(0f) }
    var previewContainerSize by remember { mutableStateOf(IntSize.Zero) }

    // Pro Camera Orientation Lock: keep viewfinder & chrome locked in Portrait while ONLY icons & Teleprompter smoothly rotate
    DisposableEffect(context) {
        val activity = context as? Activity
        val previousOrientation = activity?.requestedOrientation ?: android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        onDispose {
            activity?.requestedOrientation = previousOrientation
        }
    }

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

    // Legacy WRITE_EXTERNAL_STORAGE only on Android 8–9 (API <= 28); zero storage permissions needed on Android 10+
    val legacyGalleryWriteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.refreshPermissionsAndHardware()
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
    val isIphoneFilterHud = !isCapturing && state.activeTool == CameraTool.FILTERS
    val isEffectsSwipeHud = !isCapturing && state.activeTool == CameraTool.EFFECTS
    val isRetouchHud = !isCapturing && state.activeTool == CameraTool.RETOUCH
    var activeRetouchParam by remember { mutableStateOf(CameraRetouchParam.GLOW) }
    val iphoneFilterDragState = rememberIphoneFilterLiveDragState(
        style = state.photographicStyle,
        filterIntensity = state.filterIntensity
    )

    BackHandler(enabled = isIphoneFilterHud || isEffectsSwipeHud || isRetouchHud) {
        viewModel.selectTool(null)
    }

    var flipSpinDeg by remember { mutableFloatStateOf(0f) }
    val uiRot by animateFloatAsState(
        targetValue = sensorUiRotationDeg,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 360f),
        label = "camera_bottom_rot"
    )
    val flipSpin by animateFloatAsState(
        targetValue = flipSpinDeg,
        animationSpec = spring(dampingRatio = 0.74f, stiffness = 340f),
        label = "camera_flip_spin"
    )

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
            // Stream throttled (~11fps, 72x90 offscreen FBO) live camera frame into GPU Filter & Effect cards
            val shouldSampleLiveTiles = state.activeTool == CameraTool.FILTERS || state.activeTool == CameraTool.EFFECTS

            CameraPreview(
                state = state,
                controller = viewModel.cameraController,
                sampleLiveTiles = shouldSampleLiveTiles,
                hapticsEnabled = hapticsEnabled,
                onLiveTileFrame = { liveTileBitmapState.value = it },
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
                onTapOpener = { focusSubtitle -> viewModel.openOpenerEditDrawer(focusSubtitle) },
                recordingStartedNonce = recordingStartedNonce,
                onUpdateGreenScreenTransform = viewModel::updateGreenScreenSubjectTransform,
                onResetGreenScreenTransform = viewModel::resetGreenScreenSubjectTransform,
                onReady = viewModel::onCameraReady,
                onError = viewModel::onCameraError,
                modifier = Modifier.fillMaxSize()
            )

            // Integrated viewfinder swipe layers for Filter & Effects modes (leaves taps & pinch untouched)
            if (isIphoneFilterHud && !showNothingLutStrip) {
                IphoneFilterViewfinderSwipeLayer(
                    presets = CameraFilterCatalog.presets,
                    activePresetId = state.activeFilterId,
                    hapticsEnabled = hapticsEnabled,
                    onSelectPreset = viewModel::selectFilter,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 84.dp, bottom = 260.dp)
                )
            } else if (isEffectsSwipeHud) {
                CameraEffectsViewfinderSwipeLayer(
                    effects = CameraEffectKind.entries,
                    activeKind = if (state.activeEffect.enabled) state.activeEffect.kind else CameraEffectKind.NONE,
                    hapticsEnabled = hapticsEnabled,
                    onSelectEffect = viewModel::selectEffect,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 84.dp, bottom = 240.dp)
                )
            } else if (isRetouchHud) {
                CameraRetouchViewfinderSwipeLayer(
                    activeParam = activeRetouchParam,
                    hapticsEnabled = hapticsEnabled,
                    onSelectParam = { activeRetouchParam = it },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 84.dp, bottom = 240.dp)
                )
            }

            // Top Header: Integrated iPhone TONE/COLOR/PALETTE telemetry + STYLES/3D LUTS switcher when Filter HUD is open
            if (isIphoneFilterHud) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                ) {
                    IphoneStyleTelemetryHeader(
                        dragState = iphoneFilterDragState,
                        activePreset = state.activeFilter,
                        hapticsEnabled = hapticsEnabled,
                        onReset = {
                            viewModel.resetFilter()
                            viewModel.resetPhotographicStyle()
                            viewModel.cameraController.liveGlProcessor.updateStyleUniforms(0f, 0f, 0.8f)
                            viewModel.cameraController.liveGlProcessor.updateStylePalette(1f)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color(0xCC141416),
                        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.12f)),
                        modifier = Modifier.testTag("camera_filter_mode_switcher")
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(3.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (!showNothingLutStrip) Color.White else Color.Transparent,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                                        showNothingLutStrip = false
                                    }
                                    .testTag("camera_filter_tab_styles")
                            ) {
                                Text(
                                    text = "STYLES",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (!showNothingLutStrip) Color.Black else Color.White.copy(alpha = 0.78f),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = if (showNothingLutStrip) Color(0xFFD71921) else Color.Transparent,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                                        showNothingLutStrip = true
                                    }
                                    .testTag("camera_filter_tab_luts")
                            ) {
                                Text(
                                    text = if (activeNothingLutSlot > 0) "3D LUTS • ON" else "3D LUTS",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (showNothingLutStrip) Color.White else Color.White.copy(alpha = 0.78f),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            } else if (isRetouchHud) {
                CameraRetouchTelemetryHeader(
                    retouch = state.retouch,
                    activeParam = activeRetouchParam,
                    hapticsEnabled = hapticsEnabled,
                    onReset = viewModel::resetRetouch,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                )
            } else {
                CameraTopBar(
                    state = state,
                    sensorUiRotationDeg = sensorUiRotationDeg,
                    onOpenToolsWindow = {
                        if (!isCapturing) viewModel.setShowSettingsSheet(!state.showSettingsSheet)
                    },
                    onOpenStoryboard = { viewModel.setShowStoryboardSheet(true) },
                    onImportToEditor = onImportMediaToEditor,
                    onOpenClipReview = { viewModel.setShowClipReviewSheet(true) },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                )
            }

            // Left Floating Borderless Creator Tool Rail (hidden during capture, Filter HUD, Effects Swipe HUD, or Retouch HUD)
            if (!isCapturing && !isIphoneFilterHud && !isEffectsSwipeHud && !isRetouchHud) {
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
                        if (state.showSettingsSheet) viewModel.setShowSettingsSheet(false)
                        viewModel.selectTool(tool)
                    },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(top = 56.dp, bottom = 166.dp)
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
                    .padding(bottom = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val activeSheetKey = if (
                    !isCapturing &&
                    state.activeTool != CameraTool.MUSIC &&
                    state.activeTool != CameraTool.TELEPROMPTER &&
                    state.activeTool != CameraTool.FILTERS &&
                    state.activeTool != CameraTool.EFFECTS &&
                    state.activeTool != CameraTool.RETOUCH
                ) {
                    state.activeTool
                } else {
                    null
                }

                // Single-source-of-truth Frosted Tools Option Window (opens on Tools tap OR long-pressing mode pill)
                CameraToolsOptionWindow(
                    visible = state.showSettingsSheet && !isCapturing && !isIphoneFilterHud && !isEffectsSwipeHud && !isRetouchHud && activeSheetKey == null,
                    captureMode = state.captureMode,
                    flashMode = state.flashMode,
                    quality = state.quality,
                    timerMode = state.timerMode,
                    supportedResolutions = state.capabilities.supportedResolutions,
                    supportedFps = state.capabilities.supportedFps,
                    supportsHdr = state.capabilities.supportsHdr,
                    hapticsEnabled = hapticsEnabled,
                    onCycleFlash = viewModel::cycleFlashMode,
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
                    onCycleResolution = viewModel::cycleResolution,
                    onCycleFps = viewModel::cycleFps,
                    onToggleGrid = { viewModel.updateQuality { it.copy(showGrid = !it.showGrid) } },
                    onToggleLevel = { viewModel.updateQuality { it.copy(showLevelIndicator = !it.showLevelIndicator) } },
                    onToggleHdr = {
                        viewModel.updateQuality {
                            it.copy(colorMode = if (it.colorMode == CameraColorMode.HDR) CameraColorMode.SDR else CameraColorMode.HDR)
                        }
                    },
                    onToggleAudio = { viewModel.updateQuality { it.copy(recordAudio = !it.recordAudio) } },
                    onOpenFullSettings = {
                        viewModel.setShowSettingsSheet(false)
                        onOpenCameraSettings()
                    },
                    onDismiss = { viewModel.setShowSettingsSheet(false) },
                    sensorUiRotationDeg = sensorUiRotationDeg,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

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
                            liveTileBitmapProvider = { liveTileBitmapState.value },
                            onDismiss = { viewModel.selectTool(null) },
                            onUpdateGreenScreen = viewModel::updateGreenScreen,
                            onSetGreenScreenColor = viewModel::setGreenScreenColor,
                            onSetGreenScreenCustomKeyColor = viewModel::setGreenScreenCustomKeyColor,
                            onSetGreenScreenSolidBackdrop = viewModel::setGreenScreenSolidBackdropColor,
                            onSelectGreenScreenBackdrop = viewModel::selectGreenScreenBackdrop,
                            onPickGreenScreenImage = {
                                runCatching { gsImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                            },
                            onPickGreenScreenVideo = {
                                runCatching { gsVideoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }
                            },
                            onCaptureBgPlate = {
                                viewModel.cameraController.liveGlProcessor.captureGreenScreenBackgroundPlate()
                                viewModel.updateGreenScreen { it.copy(enabled = true, useOfflinePersonSegmentation = true, bgPlateLocked = true) }
                            },
                            onClearBgPlate = {
                                viewModel.cameraController.liveGlProcessor.clearGreenScreenBackgroundPlate()
                                viewModel.updateGreenScreen { it.copy(bgPlateLocked = false) }
                            },
                            onOpenAiModels = onOpenAiModels,
                            onSetTimerMode = viewModel::setTimerMode,
                            onSetCustomTimerSec = viewModel::setCustomTimerSeconds,
                            onSetTimerAudioTick = viewModel::setTimerAudioTick,
                            onSetTimerHapticTick = viewModel::setTimerHapticTick,
                            onSetSpeedMode = viewModel::setSpeedMode,
                            onSelectFilter = viewModel::selectFilter,
                            onSetFilterIntensity = viewModel::setFilterIntensity,
                            onUpdatePhotographicStyle = viewModel::updatePhotographicStyle,
                            onLiveDragPhotographicStyle = { tone, color, skinProtect ->
                                viewModel.cameraController.liveGlProcessor.updateStyleUniforms(tone, color, skinProtect)
                            },
                            onResetPhotographicStyle = viewModel::resetPhotographicStyle,
                            onToggleFavoriteFilter = viewModel::toggleFavoriteFilter,
                            onResetFilter = viewModel::resetFilter,
                            onUpdateRetouch = viewModel::updateRetouch,
                            onResetRetouch = viewModel::resetRetouch,
                            onSelectEffect = viewModel::selectEffect,
                            onSelectOpener = viewModel::selectOpener,
                            onOpenOpenerEditDrawer = { focusSub -> viewModel.openOpenerEditDrawer(focusSub) },
                            onUpdateOpenerCustomization = viewModel::updateOpenerCustomization,
                            onSetEffectIntensity = viewModel::setEffectIntensity,
                            onResetEffect = viewModel::resetEffect,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    } else if (isIphoneFilterHud) {
                        if (showNothingLutStrip) {
                            NothingLiveFilterStrip(
                                presets = nothingLutPresets,
                                activeSlot = activeNothingLutSlot,
                                lutIntensity = nothingLutIntensity,
                                glProcessor = viewModel.cameraController.liveGlProcessor,
                                hapticsEnabled = hapticsEnabled,
                                onSelectSlot = viewModel::selectNothingLutSlot,
                                onChangeIntensity = viewModel::setNothingLutIntensity,
                                onImportCubeUri = viewModel::importCubeLutUri,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        } else {
                            IphoneFilterViewfinderIndicator(
                                presets = CameraFilterCatalog.presets,
                                activePresetId = state.activeFilterId,
                                hapticsEnabled = hapticsEnabled,
                                onSelectPreset = viewModel::selectFilter,
                                liveTileBitmapProvider = { liveTileBitmapState.value },
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }
                    } else if (isEffectsSwipeHud) {
                        CameraEffectsSwipeCarousel(
                            activeEffect = state.activeEffect,
                            hapticsEnabled = hapticsEnabled,
                            liveTileBitmapProvider = { liveTileBitmapState.value },
                            onSelectEffect = viewModel::selectEffect,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    } else if (isRetouchHud) {
                        CameraRetouchParamSelector(
                            retouch = state.retouch,
                            activeParam = activeRetouchParam,
                            sensorUiRotationDeg = sensorUiRotationDeg,
                            hapticsEnabled = hapticsEnabled,
                            onSelectParam = { activeRetouchParam = it },
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    } else if (state.cameraPermissionGranted && state.cameraAvailable && !state.showSettingsSheet) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // Dedicated aligned Slow-Mo FPS-only control bar (visible ONLY in Slow-Mo mode)
                            if (state.captureMode == CameraCaptureMode.SLOW_MO && !isCapturing) {
                                val slowFpsOptions = remember(state.capabilities.highSpeedFpsOptions, state.capabilities.supportedFps) {
                                    val supported = (state.capabilities.highSpeedFpsOptions + state.capabilities.supportedFps)
                                        .distinct()
                                        .filter { it >= 60 }
                                        .sorted()
                                    if (supported.isNotEmpty()) {
                                        supported
                                    } else {
                                        listOf(30, 60)
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.50f),
                                    modifier = Modifier.testTag("camera_slomo_speed_fps_bar")
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp)
                                    ) {
                                        slowFpsOptions.forEach { fpsTarget ->
                                            val isSelected = state.slowMoTargetFps == fpsTarget || state.quality.fps == fpsTarget
                                            Surface(
                                                shape = CircleShape,
                                                color = if (isSelected) KimoPalette.FocusGold else Color.Transparent,
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                                                        viewModel.selectSlowMoFps(fpsTarget)
                                                    }
                                                    .testTag("camera_slomo_fps_$fpsTarget")
                                            ) {
                                                Text(
                                                    text = "$fpsTarget FPS",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                    color = if (isSelected) KimoPalette.CameraTrayBackground else Color.White.copy(alpha = 0.90f),
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            } else if (state.captureMode == CameraCaptureMode.ACTION && !isCapturing) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.50f),
                                    modifier = Modifier.testTag("camera_action_movie_pill")
                                ) {
                                    Text(
                                        text = "ACTION • STEADY ${state.quality.fps} FPS • H-LOCK",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = KimoPalette.FocusGold,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            if (state.captureMode.isPortraitOrStudio) {
                                CameraStudioDialSelector(
                                    selectedMode = state.studioPortraitMode,
                                    blurIntensity = state.studioBlurIntensity,
                                    cutoutBackdropHex = state.studioCutoutBackdropHex,
                                    stageWhiteBackdrop = state.studioStageWhiteBackdrop,
                                    hapticsEnabled = hapticsEnabled,
                                    onSelectMode = viewModel::selectStudioPortraitMode,
                                    onChangeBlur = viewModel::setStudioBlurIntensity,
                                    onSelectCutoutBackdropHex = viewModel::setStudioCutoutBackdropHex,
                                    onSelectStageWhiteBackdrop = viewModel::setStudioStageWhiteBackdrop
                                )
                            } else {
                                CameraZoomSelector(
                                    stops = state.capabilities.zoomStops,
                                    currentZoom = state.zoomRatio,
                                    minZoom = state.capabilities.minZoomRatio,
                                    maxZoom = state.capabilities.maxZoomRatio,
                                    hapticsEnabled = hapticsEnabled,
                                    onSelectZoom = viewModel::setZoomRatio,
                                    onAnimateZoomTo = viewModel::animateZoomTo
                                )
                            }
                        }
                    }
                }

                // Shutter Row (Effects | Shutter | Camera Tools — compact shutter-only when Filter, Effects, or Retouch HUD is active)
                RecordButtonBar(
                    state = state,
                    toolsWindowVisible = state.showSettingsSheet,
                    hapticsEnabled = hapticsEnabled,
                    sensorUiRotationDeg = sensorUiRotationDeg,
                    compactShutterOnly = isIphoneFilterHud || isEffectsSwipeHud || isRetouchHud,
                    onOpenEffects = {
                        viewModel.setShowSettingsSheet(false)
                        viewModel.selectTool(CameraTool.EFFECTS)
                    },
                    onRecordTap = {
                        viewModel.setShowSettingsSheet(false)
                        if (state.quality.saveToGalleryCopy &&
                            CameraPermissionManager.needsLegacyGalleryWritePermission() &&
                            !CameraPermissionManager.hasLegacyGalleryWritePermission(context)
                        ) {
                            legacyGalleryWriteLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        }
                        if (!state.captureMode.isStillCaptureMode &&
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
                    onToggleToolsWindow = {
                        viewModel.selectTool(null)
                        viewModel.setShowSettingsSheet(!state.showSettingsSheet)
                    }
                )

                // Bottom Dock: Exact iPhone Filter Dock ([ × | Dot-Matrix Pad + Palette Pill | ↺ ]) OR standard Gallery | Mode | Flip row
                if (isIphoneFilterHud) {
                    IphoneFilterBottomDock(
                        dragState = iphoneFilterDragState,
                        activePreset = state.activeFilter,
                        sensorUiRotationDeg = sensorUiRotationDeg,
                        hapticsEnabled = hapticsEnabled,
                        onLiveDragStyle = { tone, color, skinProtect ->
                            viewModel.cameraController.liveGlProcessor.updateStyleUniforms(tone, color, skinProtect)
                        },
                        onCommitStyle = viewModel::updatePhotographicStyle,
                        onLiveDragPalette = { intensity ->
                            val liveGrade = combineCameraLookGradeSpec(
                                filter = state.activeFilter,
                                filterIntensity = intensity,
                                retouch = state.retouch,
                                effect = state.activeEffect
                            )
                            viewModel.cameraController.liveGlProcessor.updateColorMatrixUniforms(liveGrade)
                            viewModel.cameraController.liveGlProcessor.updateStylePalette(intensity)
                        },
                        onCommitPalette = viewModel::setFilterIntensity,
                        onReset = {
                            viewModel.resetFilter()
                            viewModel.resetPhotographicStyle()
                            viewModel.cameraController.liveGlProcessor.updateStyleUniforms(0f, 0f, 0.8f)
                            viewModel.cameraController.liveGlProcessor.updateStylePalette(1f)
                        },
                        onDismiss = { viewModel.selectTool(null) }
                    )
                } else if (isEffectsSwipeHud) {
                    CameraEffectsBottomDock(
                        activeEffect = state.activeEffect,
                        sensorUiRotationDeg = sensorUiRotationDeg,
                        hapticsEnabled = hapticsEnabled,
                        onChangeIntensity = viewModel::setEffectIntensity,
                        onReset = viewModel::resetEffect,
                        onDismiss = { viewModel.selectTool(null) }
                    )
                } else if (isRetouchHud) {
                    CameraRetouchBottomDock(
                        retouch = state.retouch,
                        activeParam = activeRetouchParam,
                        sensorUiRotationDeg = sensorUiRotationDeg,
                        hapticsEnabled = hapticsEnabled,
                        onUpdateValue = { param, value ->
                            viewModel.updateRetouch { cur -> param.writeValue(cur, value) }
                        },
                        onReset = viewModel::resetRetouch,
                        onDismiss = { viewModel.selectTool(null) }
                    )
                } else if (!isCapturing && activeSheetKey == null) {
                    val galleryThumbPath = state.lastSavedThumbnailPath ?: state.sessionTakes.lastOrNull()?.thumbnailPath
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Left slot: Native Android Gallery shortcut with last captured thumbnail
                        Surface(
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                val savedUri = state.lastSavedGalleryUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
                                val intent = NativeGallerySaver.buildOpenNativeGalleryIntent(
                                    lastSavedUri = savedUri,
                                    isVideo = state.lastSavedGalleryIsVideo
                                )
                                runCatching { context.startActivity(intent) }
                            },
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.45f),
                            border = BorderStroke(1.25.dp, Color.White.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("camera_gallery_shortcut_button")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                if (!galleryThumbPath.isNullOrBlank() && File(galleryThumbPath).exists()) {
                                    AsyncImage(
                                        model = File(galleryThumbPath),
                                        contentDescription = "Open Gallery",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                    )
                                } else {
                                    Icon(
                                        imageVector = MediaIcons.Image,
                                        contentDescription = "Open Android Gallery",
                                        tint = Color.White,
                                        modifier = Modifier
                                            .size(20.dp)
                                            .graphicsLayer { rotationZ = uiRot }
                                    )
                                }
                            }
                        }

                        CameraModeCarousel(
                            currentMode = state.captureMode,
                            maxSlowMoFps = state.capabilities.maxSlowMoFps,
                            quality = state.quality,
                            supportedResolutions = state.capabilities.supportedResolutions,
                            supportedFps = state.capabilities.supportedFps,
                            timerMode = state.timerMode,
                            hapticsEnabled = hapticsEnabled,
                            onSelectMode = viewModel::setCaptureMode,
                            showInlineToolsWindow = false,
                            onLongPressOpenToolsWindow = {
                                viewModel.setShowSettingsSheet(!state.showSettingsSheet)
                            }
                        )

                        // Right slot: Flip Camera button — pure Z-axis rotation so rotating phone never squishes on Y axis
                        FrostedCameraCircleIcon(
                            icon = CameraIcons.FlipCamera,
                            contentDescription = "Switch front and rear camera",
                            enabled = state.capabilities.hasFrontCamera && state.capabilities.hasBackCamera,
                            iconRotation = uiRot + flipSpin,
                            flip3DYAxis = false,
                            testTag = "camera_flip_button",
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                flipSpinDeg += 180f
                                viewModel.toggleLensFacing()
                            }
                        )
                    }
                }
            }
        }

        // Topmost Z-Index Floating Teleprompter Overlay — rotates cleanly with sensorUiRotationDeg while screen stays Portrait
        if (state.teleprompter.visible) {
            val topOffsetDp = (14f + state.teleprompter.verticalPositionFraction * 240f).dp
            val xShiftDp = (state.teleprompter.horizontalOffsetFraction * 200f).dp
            TeleprompterOverlay(
                config = state.teleprompter,
                scripts = state.scripts,
                activeScript = state.activeScript,
                isScrolling = state.teleprompterScrolling,
                resetNonce = state.teleprompterScrollResetNonce,
                voiceFollowingAvailableOffline = state.voiceFollowingAvailableOffline,
                voiceFollowingListening = state.voiceFollowingListening,
                onUpdateConfig = viewModel::updateTeleprompter,
                onUpdateConfigLive = viewModel::updateTeleprompterPreview,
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
                sensorUiRotationDeg = sensorUiRotationDeg,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(1000f)
                    .offset(x = xShiftDp)
                    .padding(top = topOffsetDp, start = 12.dp, end = 12.dp)
            )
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

    // Dynamic Bottom Drawer when user taps live Opener text on viewfinder
    val activeOpener = state.activeOpener
    if (state.showOpenerEditDrawer && activeOpener != null && !isCapturing) {
        CameraOpenerEditDrawer(
            opener = activeOpener,
            focusSubtitle = state.openerEditFocusSubtitle,
            onUpdateText = viewModel::updateOpenerCustomization,
            onUpdateStyle = { textHex, accentHex, scale ->
                viewModel.updateCustomOpenerStyle(
                    textColorHex = textHex,
                    accentHex = accentHex,
                    scale = scale
                )
            },
            onRemoveOpener = { viewModel.selectOpener(null) },
            onDismiss = viewModel::dismissOpenerEditDrawer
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
