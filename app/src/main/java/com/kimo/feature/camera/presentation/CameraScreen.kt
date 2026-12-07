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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.kimo.core.media.NativeGallerySaver
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.combineCameraLookGradeSpec
import com.kimo.design.tokens.JetBrainsMonoFontFamily
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.domain.model.CameraArLensPreset
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraColorMode
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CameraFlashMode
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
import com.kimo.feature.camera.presentation.components.NothingLutBottomDock
import com.kimo.feature.camera.presentation.components.RecordButtonBar
import com.kimo.feature.camera.presentation.components.StoryboardSheet
import com.kimo.feature.camera.presentation.components.TeleprompterOverlay
import com.kimo.feature.camera.presentation.components.rememberIphoneFilterLiveDragState
import com.kimo.feature.camera.presentation.state.CameraHudMode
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
    var rightRailExpanded by remember { mutableStateOf(false) }
    var arCarouselOpen by remember { mutableStateOf(false) }
    var holdBaseZoomRatio by remember { mutableFloatStateOf(1f) }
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

    LaunchedEffect(state.teleprompter.visible, state.activeTool, state.showSettingsSheet) {
        if (state.teleprompter.visible || state.activeTool != null) {
            railExpanded = false
        }
        if (state.activeTool != null || state.showSettingsSheet) {
            arCarouselOpen = false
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
    val cubeLutPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importCubeLutUri(uri)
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

    val hudMode = remember(state.recordingPhase, state.activeTool, state.showSettingsSheet, showNothingLutStrip) {
        CameraHudMode.resolve(state, showNothingLutStrip)
    }
    val isCapturing = hudMode is CameraHudMode.Recording
    val isIphoneFilterHud = hudMode is CameraHudMode.StylesFilter || hudMode is CameraHudMode.LutStrip
    val isEffectsSwipeHud = hudMode is CameraHudMode.EffectsSwipe
    val isRetouchHud = hudMode is CameraHudMode.Retouch
    var activeRetouchParam by remember { mutableStateOf(CameraRetouchParam.GLOW) }
    val iphoneFilterDragState = rememberIphoneFilterLiveDragState(
        style = state.photographicStyle,
        filterIntensity = state.filterIntensity
    )

    BackHandler(enabled = hudMode.supportsBackDismiss) {
        when (hudMode) {
            CameraHudMode.ToolsWindow -> viewModel.setShowSettingsSheet(false)
            else -> viewModel.selectTool(null)
        }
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
            val shouldSampleLiveTiles = hudMode.shouldSampleLiveTiles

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

            // Top Header: Single integrated pill-free optical scrim header for Styles & Nothing 3D LUTs
            if (isIphoneFilterHud) {
                val activeLutPreset = remember(nothingLutPresets, activeNothingLutSlot) {
                    nothingLutPresets.firstOrNull { it.atlasSlot == activeNothingLutSlot }
                }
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
                    showModeTabs = true,
                    isLutMode = showNothingLutStrip,
                    activeLutName = activeLutPreset?.name,
                    activeLutSlot = activeNothingLutSlot,
                    lutIntensity = nothingLutIntensity,
                    onSelectModeLut = { showNothingLutStrip = it },
                    onImportCubeClick = { runCatching { cubeLutPicker.launch(arrayOf("*/*")) } },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                )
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

            // Left Floating Borderless Creator Tool Rail (driven by unified CameraHudMode)
            if (!hudMode.hidesLeftToolRail) {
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

            // Collapsible Right-Edge Ghost Tool Rail (Flip, Flash, Night Boost, + expand)
            if (!isCapturing && !hudMode.isFullScreenLookHud && state.cameraPermissionGranted && state.cameraAvailable) {
                CameraRightGhostRail(
                    expanded = rightRailExpanded,
                    flashMode = state.flashMode,
                    nightBoostEnabled = state.nightBoostEnabled,
                    timerMode = state.timerMode,
                    gridEnabled = state.quality.showGrid,
                    horizontalLockEnabled = state.quality.horizontalLockEnabled,
                    flipEnabled = state.capabilities.hasFrontCamera && state.capabilities.hasBackCamera,
                    uiRotationDeg = uiRot,
                    flipSpinDeg = flipSpin,
                    hapticsEnabled = hapticsEnabled,
                    onFlipCamera = {
                        flipSpinDeg += 180f
                        viewModel.toggleLensFacing()
                    },
                    onCycleFlash = viewModel::cycleFlashMode,
                    onToggleNightBoost = viewModel::toggleNightBoost,
                    onToggleExpanded = { rightRailExpanded = !rightRailExpanded },
                    onCycleTimer = {
                        val nextTimer = when (state.timerMode) {
                            TimerCountdownMode.OFF -> TimerCountdownMode.SEC_3
                            TimerCountdownMode.SEC_3 -> TimerCountdownMode.SEC_5
                            TimerCountdownMode.SEC_5 -> TimerCountdownMode.SEC_10
                            else -> TimerCountdownMode.OFF
                        }
                        viewModel.setTimerMode(nextTimer)
                    },
                    onToggleGrid = { viewModel.updateQuality { it.copy(showGrid = !it.showGrid) } },
                    onToggleHorizontalLock = viewModel::toggleHorizontalLock,
                    onOpenSettings = {
                        rightRailExpanded = false
                        onOpenCameraSettings()
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 66.dp, end = 12.dp)
                )
            }

            // Full-frame Visual Countdown Overlay (Ghost Style)
            AnimatedVisibility(
                visible = state.recordingPhase == RecordingPhase.COUNTDOWN && state.countdownRemainingSec > 0,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = Color.Black.copy(alpha = 0.28f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.34f)),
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

            // Floating Status / Error / Thermal / Low Storage Safeguard Banners (Ghost Style)
            val banner = state.errorBanner ?: state.thermalWarningBanner ?: if (state.isLowStorage) {
                "Low storage (${state.availableStorageMb} MB free)"
            } else {
                state.statusBanner
            }
            if (banner != null) {
                val isAlert = state.errorBanner != null || state.thermalWarningBanner != null || state.isLowStorage
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 56.dp, start = 20.dp, end = 20.dp)
                        .clip(CircleShape)
                        .background(if (isAlert) KimoPalette.HardwareRed.copy(alpha = 0.82f) else Color.Black.copy(alpha = 0.24f))
                        .border(1.dp, Color.White.copy(alpha = if (isAlert) 0.55f else 0.30f), CircleShape)
                        .clickable { viewModel.clearBanners() }
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                        .testTag("camera_hud_banner")
                ) {
                    Text(
                        text = banner,
                        style = MaterialTheme.typography.labelMedium.copy(
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.72f),
                                offset = Offset(0f, 1f),
                                blurRadius = 4f
                            )
                        ),
                        color = Color.White,
                        maxLines = 2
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
                val activeSheetKey = hudMode.activeSheetToolOrNull

                // Single-source-of-truth Frosted Tools Option Window (opens on Tools tap OR long-pressing mode pill)
                CameraToolsOptionWindow(
                    visible = hudMode is CameraHudMode.ToolsWindow,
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
                                liveTileBitmapProvider = { liveTileBitmapState.value },
                                onSelectSlot = viewModel::selectNothingLutSlot,
                                onChangeIntensity = viewModel::setNothingLutIntensity,
                                onImportCubeUri = viewModel::importCubeLutUri,
                                modifier = Modifier.padding(bottom = 10.dp)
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
                            // Integrated borderless Slow-Mo FPS underline bar (visible ONLY in Slow-Mo mode)
                            if (state.captureMode == CameraCaptureMode.SLOW_MO && !isCapturing) {
                                val slowFpsOptions = state.capabilities.slowMoFpsOptions
                                val fpsShadow = Shadow(
                                    color = Color.Black.copy(alpha = 0.78f),
                                    offset = Offset(0f, 1.5f),
                                    blurRadius = 4f
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .padding(vertical = 2.dp)
                                        .testTag("camera_slomo_speed_fps_bar")
                                ) {
                                    slowFpsOptions.forEach { fpsTarget ->
                                        val isSelected = state.slowMoTargetFps == fpsTarget
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(3.dp),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable {
                                                    KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                                                    viewModel.selectSlowMoFps(fpsTarget)
                                                }
                                                .padding(horizontal = 6.dp, vertical = 3.dp)
                                                .testTag("camera_slomo_fps_$fpsTarget")
                                        ) {
                                            Text(
                                                text = "$fpsTarget FPS",
                                                style = MaterialTheme.typography.labelSmall.copy(shadow = fpsShadow),
                                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                color = if (isSelected) KimoPalette.FocusGold else Color.White.copy(alpha = 0.74f),
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .width(24.dp)
                                                    .height(2.dp)
                                                    .background(if (isSelected) KimoPalette.FocusGold else Color.Transparent)
                                            )
                                        }
                                    }
                                }
                            } else if (state.captureMode == CameraCaptureMode.ACTION && !isCapturing) {
                                Text(
                                    text = "ACTION · STEADY ${state.quality.fps} FPS · H-LOCK",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        shadow = Shadow(
                                            color = Color.Black.copy(alpha = 0.80f),
                                            offset = Offset(0f, 1.5f),
                                            blurRadius = 4f
                                        )
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    color = KimoPalette.FocusGold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                        .testTag("camera_action_movie_pill")
                                )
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
                                    onLiveDragBlur = { liveBlur ->
                                        viewModel.cameraController.liveGlProcessor.updateStudioBlurUniform(liveBlur)
                                    },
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

                // Inline Ghost AR Face Lens Carousel above Shutter Row
                AnimatedVisibility(
                    visible = arCarouselOpen && !isCapturing && activeSheetKey == null && !hudMode.isFullScreenLookHud && !state.showSettingsSheet,
                    enter = fadeIn(tween(150)) + slideInVertically(spring(dampingRatio = 0.82f, stiffness = 460f)) { it / 3 },
                    exit = fadeOut(tween(120)) + slideOutVertically(tween(140)) { it / 3 }
                ) {
                    CameraArLensCarousel(
                        activeLens = state.activeArLens,
                        hapticsEnabled = hapticsEnabled,
                        onSelectLens = { preset ->
                            viewModel.selectArLens(preset)
                        },
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                // Shutter Row (Effects | Shutter | AR Lens + Camera Tools — compact shutter-only when Filter, Effects, or Retouch HUD is active)
                RecordButtonBar(
                    state = state,
                    toolsWindowVisible = hudMode is CameraHudMode.ToolsWindow,
                    hapticsEnabled = hapticsEnabled,
                    sensorUiRotationDeg = sensorUiRotationDeg,
                    compactShutterOnly = hudMode.usesCompactShutterOnly,
                    arCarouselOpen = arCarouselOpen,
                    arLensActive = state.activeArLens != CameraArLensPreset.NONE,
                    onToggleArCarousel = {
                        viewModel.setShowSettingsSheet(false)
                        arCarouselOpen = !arCarouselOpen
                    },
                    onOpenEffects = {
                        arCarouselOpen = false
                        viewModel.setShowSettingsSheet(false)
                        viewModel.selectTool(CameraTool.EFFECTS)
                    },
                    onRecordTap = {
                        arCarouselOpen = false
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
                    onHoldRecordStarted = {
                        arCarouselOpen = false
                        viewModel.setShowSettingsSheet(false)
                        holdBaseZoomRatio = state.zoomRatio
                        viewModel.startHoldVideoRecording()
                    },
                    onHoldRecordZoomDelta = { upFraction ->
                        val minZ = state.capabilities.minZoomRatio.coerceAtLeast(0.1f)
                        val maxZ = state.capabilities.maxZoomRatio.coerceAtLeast(minZ + 0.1f)
                        val baseZ = holdBaseZoomRatio.coerceIn(minZ, maxZ)
                        val logStart = kotlin.math.ln(baseZ.toDouble())
                        val logMax = kotlin.math.ln(maxZ.toDouble())
                        val nextZoom = kotlin.math.exp(logStart + (logMax - logStart) * upFraction.coerceIn(0f, 1f)).toFloat()
                        viewModel.setZoomRatio(nextZoom)
                    },
                    onHoldRecordEnded = { lockHandsFree ->
                        viewModel.stopHoldVideoRecording(lockHandsFree)
                    },
                    onTogglePauseResume = viewModel::togglePauseResumeRecording,
                    onToggleToolsWindow = {
                        arCarouselOpen = false
                        viewModel.selectTool(null)
                        viewModel.setShowSettingsSheet(!state.showSettingsSheet)
                    }
                )

                // Bottom Dock: Nothing 3D LUT Scrubber OR iPhone Styles Dot-Matrix Pad OR Effects OR Retouch OR Gallery|Mode|Flip
                if (hudMode is CameraHudMode.LutStrip) {
                    NothingLutBottomDock(
                        activeSlot = activeNothingLutSlot,
                        lutIntensity = nothingLutIntensity,
                        sensorUiRotationDeg = sensorUiRotationDeg,
                        hapticsEnabled = hapticsEnabled,
                        onChangeIntensity = viewModel::setNothingLutIntensity,
                        onReset = { viewModel.selectNothingLutSlot(0) },
                        onDismiss = { viewModel.selectTool(null) }
                    )
                } else if (isIphoneFilterHud) {
                    IphoneFilterBottomDock(
                        dragState = iphoneFilterDragState,
                        activePreset = state.activeFilter,
                        sensorUiRotationDeg = sensorUiRotationDeg,
                        hapticsEnabled = hapticsEnabled,
                        onLiveDragStyle = { tone, color, skinProtect ->
                            viewModel.cameraController.liveGlProcessor.updateStyleUniforms(tone, color, skinProtect)
                            if (state.activeFilterId == CameraFilterCatalog.NONE.id) {
                                viewModel.cameraController.liveGlProcessor.updateStylePalette(1f)
                            }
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
                        // Left slot: Native Android Gallery shortcut (Ghost Style)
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
                            color = Color.Black.copy(alpha = 0.20f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.36f)),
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

/**
 * Collapsible Right-Edge Ghost Tool Rail modeled after Snapchat's minimalist edge rail:
 * `Flip`, `Flash`, `Night Boost`, and `+` expanding quick `Timer`, `Grid`, `H-Lock`, and `Settings`.
 */
@Composable
private fun CameraRightGhostRail(
    expanded: Boolean,
    flashMode: CameraFlashMode,
    nightBoostEnabled: Boolean,
    timerMode: TimerCountdownMode,
    gridEnabled: Boolean,
    horizontalLockEnabled: Boolean,
    flipEnabled: Boolean,
    uiRotationDeg: Float,
    flipSpinDeg: Float,
    hapticsEnabled: Boolean,
    onFlipCamera: () -> Unit,
    onCycleFlash: () -> Unit,
    onToggleNightBoost: () -> Unit,
    onToggleExpanded: () -> Unit,
    onCycleTimer: () -> Unit,
    onToggleGrid: () -> Unit,
    onToggleHorizontalLock: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.testTag("camera_right_ghost_rail")
    ) {
        FrostedCameraCircleIcon(
            icon = CameraIcons.FlipCamera,
            contentDescription = "Flip camera",
            enabled = flipEnabled,
            iconRotation = uiRotationDeg + flipSpinDeg,
            testTag = "camera_right_rail_flip_button",
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onFlipCamera()
            }
        )

        FrostedCameraCircleIcon(
            icon = when (flashMode) {
                CameraFlashMode.OFF -> CameraIcons.FlashOff
                CameraFlashMode.AUTO -> CameraIcons.FlashAuto
                CameraFlashMode.ON, CameraFlashMode.TORCH -> CameraIcons.FlashOn
            },
            contentDescription = "Flash ${flashMode.label}",
            active = flashMode != CameraFlashMode.OFF,
            iconRotation = uiRotationDeg,
            testTag = "camera_right_rail_flash_button",
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onCycleFlash()
            }
        )

        FrostedCameraCircleIcon(
            icon = if (nightBoostEnabled) AppIcons.SparkleFilled else AppIcons.Sparkle,
            contentDescription = "Night Boost low-light mode",
            active = nightBoostEnabled,
            iconRotation = uiRotationDeg,
            testTag = "camera_night_boost_button",
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onToggleNightBoost()
            }
        )

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(120))
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FrostedCameraCircleIcon(
                    icon = if (timerMode != TimerCountdownMode.OFF) CameraIcons.TimerActive else CameraIcons.Timer,
                    contentDescription = "Timer ${timerMode.label}",
                    active = timerMode != TimerCountdownMode.OFF,
                    iconRotation = uiRotationDeg,
                    testTag = "camera_right_rail_timer_button",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onCycleTimer()
                    }
                )
                FrostedCameraCircleIcon(
                    icon = CameraIcons.Grid,
                    contentDescription = "Toggle framing grid",
                    active = gridEnabled,
                    iconRotation = uiRotationDeg,
                    testTag = "camera_right_rail_grid_button",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onToggleGrid()
                    }
                )
                FrostedCameraCircleIcon(
                    icon = CameraIcons.HorizonLock,
                    contentDescription = "Toggle horizon lock",
                    active = horizontalLockEnabled,
                    iconRotation = uiRotationDeg,
                    testTag = "camera_right_rail_hlock_button",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onToggleHorizontalLock()
                    }
                )
                FrostedCameraCircleIcon(
                    icon = AppIcons.Settings,
                    contentDescription = "Camera settings",
                    iconRotation = uiRotationDeg,
                    testTag = "camera_right_rail_settings_button",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onOpenSettings()
                    }
                )
            }
        }

        FrostedCameraCircleIcon(
            icon = if (expanded) AppIcons.Close else AppIcons.Add,
            contentDescription = if (expanded) "Collapse quick tools" else "Expand quick tools",
            active = expanded,
            iconRotation = uiRotationDeg,
            testTag = "camera_right_rail_expand_button",
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onToggleExpanded()
            }
        )
    }
}

/**
 * Inline Ghost AR Face Lens Carousel docked right above the shutter bar.
 */
@Composable
private fun CameraArLensCarousel(
    activeLens: CameraArLensPreset,
    hapticsEnabled: Boolean,
    onSelectLens: (CameraArLensPreset) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        contentPadding = PaddingValues(horizontal = 20.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("camera_ar_lens_carousel")
    ) {
        items(items = CameraArLensPreset.entries, key = { it.id }) { preset ->
            val selected = preset == activeLens
            val accent = Color(preset.accentHex)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier
                    .clickable {
                        KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                        onSelectLens(preset)
                    }
                    .testTag("camera_ar_lens_${preset.id}")
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (selected) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.22f),
                    border = BorderStroke(
                        width = if (selected) 1.75.dp else 1.dp,
                        color = if (selected) accent else Color.White.copy(alpha = 0.34f)
                    ),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Text(
                            text = preset.badge,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.4.sp
                            ),
                            color = if (selected) Color.White else accent.copy(alpha = 0.92f),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                Text(
                    text = preset.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.8f),
                            offset = Offset(0f, 1f),
                            blurRadius = 3f
                        )
                    ),
                    color = if (selected) Color.White else Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
