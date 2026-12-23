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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.kimo.design.components.StudioSlider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraColorMode
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CameraFlashMode
import com.kimo.feature.camera.domain.model.CameraFrameCatalog
import com.kimo.feature.camera.domain.model.CameraFrameStyleId
import com.kimo.feature.camera.domain.model.CameraSpeedMode
import com.kimo.feature.camera.domain.model.CameraTool
import com.kimo.feature.camera.domain.model.DualCameraMode
import com.kimo.feature.camera.domain.model.RecordingPhase
import com.kimo.feature.camera.domain.model.TimerCountdownMode
import com.kimo.feature.camera.permissions.CameraPermissionManager
import com.kimo.feature.camera.presentation.components.CameraActiveToolSheet
import com.kimo.feature.camera.presentation.components.CameraEffectsBottomDock
import com.kimo.feature.camera.presentation.components.CameraEffectsSwipeCarousel
import com.kimo.feature.camera.presentation.components.CameraEffectsViewfinderSwipeLayer
import com.kimo.feature.camera.presentation.components.CameraFrameChevronPill
import com.kimo.feature.camera.presentation.components.CameraFramesFullScreenCardPicker
import com.kimo.feature.camera.presentation.components.CameraModeCarousel
import com.kimo.feature.camera.presentation.components.CameraMusicBottomDrawer
import com.kimo.feature.camera.presentation.components.CameraOpenerEditDrawer
import com.kimo.feature.camera.presentation.components.CameraPreview
import com.kimo.feature.camera.presentation.components.CameraProModeHud
import com.kimo.feature.camera.presentation.components.CameraProRightDrawer
import com.kimo.feature.camera.presentation.components.CameraRetouchBottomDock
import com.kimo.feature.camera.presentation.components.CameraRetouchParam
import com.kimo.feature.camera.presentation.components.CameraRetouchParamSelector
import com.kimo.feature.camera.presentation.components.CameraRetouchTelemetryHeader
import com.kimo.feature.camera.presentation.components.CameraRetouchViewfinderSwipeLayer
import com.kimo.feature.camera.presentation.components.CameraStudioDialSelector
import com.kimo.feature.camera.presentation.components.CameraToolsOptionWindow
import com.kimo.feature.camera.presentation.components.CameraTopBar
import com.kimo.feature.camera.presentation.components.CameraZoomSelector
import com.kimo.feature.camera.presentation.components.ClipReviewSheet
import com.kimo.feature.camera.presentation.components.FrontCameraScreenFlashOverlay
import com.kimo.feature.camera.presentation.components.FrostedCameraCircleIcon
import com.kimo.feature.camera.presentation.components.cameraFrostedGlass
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
import com.kimo.feature.camera.presentation.components.visibleRailToolsForMode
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
    val liveHistogramBins by viewModel.liveHistogramBins.collectAsStateWithLifecycle()
    val liveAudioTelemetry by viewModel.liveAudioTelemetry.collectAsStateWithLifecycle()

    var showNothingLutStrip by remember { mutableStateOf(false) }
    var proRightDrawerExpanded by remember { mutableStateOf(false) }
    var railExpanded by remember { mutableStateOf(true) }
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
        if (state.showSettingsSheet || state.activeTool != null) {
            proRightDrawerExpanded = false
        }
    }

    LaunchedEffect(state.captureMode, state.recordingPhase) {
        if (state.captureMode != CameraCaptureMode.PRO || state.recordingPhase != RecordingPhase.IDLE) {
            proRightDrawerExpanded = false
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

    // Google Play compliant foreground-only Location permission launcher (Approximate or Precise)
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_FINE_LOCATION] == true
        viewModel.onLocationPermissionResult(granted)
    }
    val requestLocationForFrameStamp: () -> Unit = {
        if (!CameraPermissionManager.hasLocationPermission(context)) {
            locationPermissionLauncher.launch(CameraPermissionManager.locationPermissionsToRequest())
        } else {
            viewModel.onLocationPermissionResult(true)
        }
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

    var pendingMultiPanelPickSlot by remember { mutableStateOf<Int?>(null) }
    val multiPanelSlotMediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val targetSlot = pendingMultiPanelPickSlot
        pendingMultiPanelPickSlot = null
        if (uri != null && targetSlot != null) {
            viewModel.attachMultiPanelSlotMedia(targetSlot, uri)
        }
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

    // Drive real-time Audio Level Meter lifecycle (yields mic cleanly during VideoCapture recording & screen dispose)
    LaunchedEffect(
        state.captureMode,
        state.manualPro.proSubModeVideo,
        state.quality.audioMeterEnabled,
        state.quality.recordAudio,
        state.quality.voiceIsolationEnabled,
        state.audioPermissionGranted,
        state.recordingPhase
    ) {
        viewModel.syncLiveAudioMeterLifecycle(activeOnScreen = true)
    }
    // Drive live clock & GPS stamp telemetry strictly when Frames Deck or a live Frame is active
    LaunchedEffect(state.activeFrame.frameId, state.activeTool, state.locationPermissionGranted) {
        viewModel.syncLiveStampTelemetry(activeOnScreen = true)
    }
    DisposableEffect(Unit) {
        onDispose {
            viewModel.onCameraScreenDisposed()
        }
    }

    val hudMode = remember(state.recordingPhase, state.activeTool, state.showSettingsSheet, showNothingLutStrip) {
        CameraHudMode.resolve(state, showNothingLutStrip)
    }
    val isCapturing = hudMode is CameraHudMode.Recording
    val isIphoneFilterHud = hudMode is CameraHudMode.StylesFilter || hudMode is CameraHudMode.LutStrip
    val isFramesDeckHud = hudMode is CameraHudMode.FramesDeck
    val isEffectsSwipeHud = hudMode is CameraHudMode.EffectsSwipe
    val isRetouchHud = hudMode is CameraHudMode.Retouch
    var activeFrameCategory by remember { mutableStateOf(com.kimo.feature.camera.domain.model.CameraFrameCategory.ALL) }
    val filteredFrames = remember(activeFrameCategory) {
        com.kimo.feature.camera.domain.model.CameraFrameCatalog.filtered(activeFrameCategory)
    }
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
            .testTag("camera_studio_screen")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 2.dp)
                .clip(RoundedCornerShape(30.dp))
                .background(Color.Black)
                .onSizeChanged { previewContainerSize = it }
        ) {
            // Stream throttled (~11fps, 144x180 4:5 aspect-fill offscreen FBO) live camera frame into GPU Filter & Effect cards
            val shouldSampleLiveTiles = hudMode.shouldSampleLiveTiles

            val frozenPanelRaw by viewModel.frozenPanelBitmaps.collectAsStateWithLifecycle()
            val frozenPanelImageBitmaps = remember(frozenPanelRaw) {
                frozenPanelRaw.mapValues { (_, bmp) -> bmp.asImageBitmap() }
            }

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
                onFlipCamera = {
                    if (state.captureMode == CameraCaptureMode.DUAL) {
                        viewModel.swapDualCamera()
                    } else {
                        viewModel.toggleLensFacing()
                    }
                },
                onSensorOrientationChanged = { sensorUiRotationDeg = it },
                onHorizonRollChanged = viewModel::onHorizonRollUpdated,
                onTapOpener = { focusSubtitle -> viewModel.openOpenerEditDrawer(focusSubtitle) },
                recordingStartedNonce = recordingStartedNonce,
                onUpdateGreenScreenTransform = viewModel::updateGreenScreenSubjectTransform,
                onResetGreenScreenTransform = viewModel::resetGreenScreenSubjectTransform,
                onSwipeCaptureMode = { step ->
                    val modes = CameraCaptureMode.entries
                    val curIdx = modes.indexOf(state.captureMode).coerceAtLeast(0)
                    val nextIdx = (curIdx + step).coerceIn(0, modes.lastIndex)
                    if (nextIdx != curIdx) {
                        viewModel.setCaptureMode(modes[nextIdx])
                    }
                },
                onHistogramUpdated = viewModel::onHistogramUpdated,
                onToggleVoiceIsolation = viewModel::toggleVoiceIsolation,
                onSwapDualCamera = viewModel::swapDualCamera,
                onCloseDualCamera = { viewModel.setDualCameraMode(DualCameraMode.OFF) },
                liveTileBitmapProvider = { liveTileBitmapState.value },
                liveHistogramBins = liveHistogramBins,
                liveAudioLevelDb = liveAudioTelemetry.levelDb,
                liveAudioPeakHoldDb = liveAudioTelemetry.peakHoldDb,
                liveAudioClipping = liveAudioTelemetry.isClipping,
                frozenSlotBitmaps = frozenPanelImageBitmaps,
                onDualHardwareStateChanged = viewModel::setDualHardwareConcurrentActive,
                onSelectMultiPanelSlot = viewModel::selectMultiPanelSlot,
                onUpdateMultiPanelSplitRatios = viewModel::updateMultiPanelSplitRatios,
                onUpdateMultiPanelPipTransform = viewModel::updateMultiPanelPipTransform,
                onUpdateMultiPanelSlotTransform = viewModel::updateMultiPanelSlotTransform,
                onResetMultiPanelSlotTransform = viewModel::resetMultiPanelSlotTransform,
                onToggleFreezeMultiPanelSlot = viewModel::toggleFreezePanelSlot,
                onFreezeAndFlipMultiPanelSlot = viewModel::freezeSlotAndFlipCamera,
                onClearFrozenMultiPanelSlots = viewModel::clearFrozenPanelBitmaps,
                onToggleMultiPanelSlotMirror = viewModel::toggleMultiPanelSlotMirror,
                onPickMultiPanelSlotMedia = { slotIdx ->
                    pendingMultiPanelPickSlot = slotIdx
                    runCatching {
                        multiPanelSlotMediaPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    }
                },
                onClearMultiPanelSlotMedia = viewModel::clearMultiPanelSlotMedia,
                onMultiPanelVideoPositionChanged = viewModel::onMultiPanelVideoSlotPositionChanged,
                onRequestLocationPermission = requestLocationForFrameStamp,
                onPhysicalLensSwitched = viewModel::onPhysicalLensSwitched,
                onSplitScreenDrag = viewModel::setSplitScreenPosition,
                onReady = viewModel::onCameraReady,
                onError = viewModel::onCameraError,
                modifier = Modifier.fillMaxSize()
            )

            // Subtle Top & Bottom Scrims (disabled over Pro controls so zero dark gradient shadow sits behind Pro HUD)
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(84.dp)
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.34f),
                            0.58f to Color.Black.copy(alpha = 0.12f),
                            1.0f to Color.Transparent
                        )
                    )
                    .testTag("camera_top_scrim")
            )
            if (state.captureMode != CameraCaptureMode.PRO) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(180.dp)
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.45f to Color.Black.copy(alpha = 0.18f),
                                1.0f to Color.Black.copy(alpha = 0.46f)
                            )
                        )
                        .testTag("camera_bottom_scrim")
                )
            }

            // Integrated viewfinder swipe layers for Filter, Effects, & Retouch modes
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

            // Top Header: Single integrated pill-free optical scrim header for Styles, Frames, Retouch, or Standard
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
                        viewModel.cameraController.liveGlProcessor.updateStylePalette(0.85f)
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
            } else if (!isFramesDeckHud) {
                CameraTopBar(
                    state = state,
                    sensorUiRotationDeg = sensorUiRotationDeg,
                    onOpenToolsWindow = {
                        if (!isCapturing) viewModel.setShowSettingsSheet(!state.showSettingsSheet)
                    },
                    onOpenStoryboard = { viewModel.setShowStoryboardSheet(true) },
                    onImportToEditor = onImportMediaToEditor,
                    onOpenClipReview = { viewModel.setShowClipReviewSheet(true) },
                    onSetProSubModeVideo = viewModel::setProSubModeVideo,
                    onCycleFlash = {
                        if (!isCapturing) {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            viewModel.cycleFlashMode()
                        }
                    },
                    onToggleHdr = {
                        if (!isCapturing) {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            viewModel.toggleHdrMode()
                        }
                    },
                    onCycleQuality = {
                        if (!isCapturing) {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            viewModel.cycleResolution()
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                )
            }

            // Minimal Frame Chevron Pill when a Frame is active (tapping opens the Nothing-style full-screen Card Picker)
            if (state.activeFrame.isActive && !isCapturing && !isFramesDeckHud && !isIphoneFilterHud && !isRetouchHud && !isEffectsSwipeHud) {
                CameraFrameChevronPill(
                    customization = state.activeFrame,
                    hapticsEnabled = hapticsEnabled,
                    onOpenPicker = {
                        viewModel.setShowSettingsSheet(false)
                        viewModel.selectTool(CameraTool.FRAMES)
                    },
                    onClearFrame = { viewModel.selectCameraFrame(CameraFrameStyleId.NONE) },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 56.dp)
                )
            }

            // Full-frame Visual Countdown Overlay (Ghost Style)
            AnimatedVisibility(
                visible = state.recordingPhase == RecordingPhase.COUNTDOWN && state.countdownRemainingSec > 0,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Box(
                    modifier = Modifier
                        .cameraFrostedGlass(shape = RoundedCornerShape(28.dp))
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

            // Floating Alert Banners only (keeps viewfinder clean of non-essential text toasts)
            val activeGuardrail = if (state.errorBanner == null) state.guardrailSuggestion else null
            val banner = state.errorBanner
                ?: activeGuardrail?.title
                ?: state.thermalWarningBanner
                ?: if (state.isLowStorage) {
                    "Low storage (${state.availableStorageMb} MB)"
                } else {
                    null
                }
            if (banner != null) {
                val isAlert = state.errorBanner != null ||
                    state.thermalWarningBanner != null ||
                    activeGuardrail != null ||
                    state.isLowStorage
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 56.dp, start = 20.dp, end = 20.dp)
                        .cameraFrostedGlass(
                            shape = CircleShape,
                            active = isAlert,
                            accentColor = if (isAlert) KimoPalette.HardwareRed else null
                        )
                        .then(
                            if (isAlert) Modifier.background(KimoPalette.HardwareRed.copy(alpha = 0.42f), CircleShape)
                            else Modifier
                        )
                        .clickable {
                            if (activeGuardrail != null) {
                                viewModel.dismissGuardrailSuggestion()
                            } else {
                                viewModel.clearBanners()
                            }
                        }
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
                        maxLines = 2,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (activeGuardrail != null) {
                        Surface(
                            onClick = {
                                KimoHaptics.performConfirm(view, hapticsEnabled)
                                viewModel.applyGuardrailPowerSaver()
                            },
                            shape = CircleShape,
                            color = KimoPalette.FocusGold,
                            modifier = Modifier.testTag("camera_guardrail_apply_btn")
                        ) {
                            Text(
                                text = activeGuardrail.actionLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 10.sp
                                ),
                                color = Color.Black,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Translucent tap-outside dismiss backdrop behind ALL open camera windows, tool sheets, Pro drawer & filter/effect docks
            val hasDismissibleOverlay = hudMode is CameraHudMode.ToolsWindow ||
                hudMode.activeSheetToolOrNull != null ||
                isIphoneFilterHud ||
                isEffectsSwipeHud ||
                isRetouchHud ||
                proRightDrawerExpanded
            AnimatedVisibility(
                visible = hasDismissibleOverlay,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(120)),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.28f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            proRightDrawerExpanded = false
                            if (hudMode is CameraHudMode.ToolsWindow) {
                                viewModel.setShowSettingsSheet(false)
                            } else {
                                viewModel.selectTool(null)
                            }
                        }
                        .testTag("camera_dismiss_backdrop")
                )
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

                // Single-source-of-truth Frosted Tools Option Window (Canvas Size + Creator Tools + Flash/Timer/Res/FPS/VU/Voice Iso)
                val availableCreatorTools = remember(state.captureMode) {
                    visibleRailToolsForMode(state.captureMode)
                }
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
                    nightBoostEnabled = state.nightBoostEnabled,
                    availableCreatorTools = availableCreatorTools,
                    activeCreatorTool = state.activeTool,
                    isCreatorToolActive = { tool ->
                        when (tool) {
                            CameraTool.GREEN_SCREEN -> state.greenScreen.enabled
                            CameraTool.TELEPROMPTER -> state.teleprompter.visible
                            CameraTool.MUSIC -> state.music.enabled && state.music.title.isNotBlank()
                            CameraTool.SPEED -> state.speedMode != CameraSpeedMode.NORMAL_1X
                            CameraTool.FILTERS -> state.activeFilter.id != CameraFilterCatalog.NONE.id || state.photographicStyle.isActive
                            CameraTool.RETOUCH -> state.retouch.enabled && !state.retouch.isDefault
                            CameraTool.FRAMES -> state.activeFrame.isActive
                            CameraTool.EFFECTS -> state.activeEffect.enabled && state.activeEffect.kind != CameraEffectKind.NONE
                            CameraTool.TIMER -> state.timerMode != TimerCountdownMode.OFF
                        }
                    },
                    speedLabel = state.speedMode.label.replace("x", "×"),
                    onSelectCreatorTool = { tool ->
                        viewModel.setShowSettingsSheet(false)
                        viewModel.selectTool(tool)
                    },
                    onSelectAspectRatio = { ratio ->
                        viewModel.updateQuality { it.copy(aspectRatio = ratio) }
                    },
                    onToggleNightBoost = viewModel::toggleNightBoost,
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
                    onToggleAudioMeter = { viewModel.updateQuality { it.copy(audioMeterEnabled = !it.audioMeterEnabled) } },
                    onToggleVoiceIsolation = viewModel::toggleVoiceIsolation,
                    onOpenFullSettings = {
                        viewModel.setShowSettingsSheet(false)
                        onOpenCameraSettings()
                    },
                    onDismiss = { viewModel.setShowSettingsSheet(false) },
                    faceTrackingEnabled = state.faceTrackingEnabled,
                    onToggleFaceTracking = viewModel::toggleFaceTracking,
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
                                    text = "ACTION",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        letterSpacing = 1.0.sp,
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
                            } else if (state.captureMode == CameraCaptureMode.PRO && !isCapturing) {
                                val proTelemetry by viewModel.cameraController.dslrTelemetry.collectAsStateWithLifecycle()
                                if (state.manualPro.intervalRunning) {
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .cameraFrostedGlass(
                                                shape = RoundedCornerShape(14.dp),
                                                active = true,
                                                accentColor = KimoPalette.RecordingCrimson
                                            )
                                            .clickable {
                                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                viewModel.stopIntervalometer()
                                            }
                                            .testTag("camera_intervalometer_stop_pill")
                                    ) {
                                        Text(
                                            text = "INTERVAL ${state.manualPro.intervalometerMode.label} · ${state.manualPro.intervalShotsCaptured} SHOTS · TAP TO STOP",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.5.sp
                                            ),
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                                CameraProModeHud(
                                    config = state.manualPro,
                                    capabilities = state.capabilities,
                                    telemetry = proTelemetry,
                                    anamorphic = state.quality.anamorphicDeSqueeze,
                                    frameGuide = state.quality.cinemaFrameGuide,
                                    dualCameraMode = state.dualCameraMode,
                                    hapticsEnabled = hapticsEnabled,
                                    liveHistogramBins = liveHistogramBins,
                                    savedPresets = state.savedProPresets,
                                    pinnedQuickRecipes = state.savedFramePresets.filter { it.isPinnedQuickRecipe }.take(2),
                                    onSetSubModeVideo = viewModel::setProSubModeVideo,
                                    onSelectParameter = viewModel::selectProParameter,
                                    onSetIso = viewModel::setManualIso,
                                    onSetShutterNs = viewModel::setManualShutterNs,
                                    onSetFocusDiopters = viewModel::setManualFocusDiopters,
                                    onSetWhiteBalanceKelvin = viewModel::setManualWhiteBalanceKelvin,
                                    onToggleFocusPeaking = viewModel::toggleFocusPeaking,
                                    onToggleZebraStripes = viewModel::toggleZebraStripes,
                                    onToggleFalseColor = viewModel::toggleFalseColor,
                                    onCycleCineMist = viewModel::cycleCineMist,
                                    onToggleShutter180Lock = viewModel::toggleShutterAngle180Lock,
                                    onToggleHistogram = viewModel::toggleExposureHistogram,
                                    onCycleAnamorphic = viewModel::cycleAnamorphicDeSqueeze,
                                    onCycleFrameGuide = viewModel::cycleCinemaFrameGuide,
                                    onCycleDualCamera = viewModel::cycleDualCameraMode,
                                    onTapPreset = viewModel::onProPresetTapped,
                                    onLongPressSavePreset = viewModel::saveProPreset,
                                    onTapPinnedRecipe = viewModel::applySavedFramePreset,
                                    onSetRackPointA = viewModel::setRackFocusPointA,
                                    onSetRackPointB = viewModel::setRackFocusPointB,
                                    onCycleRackSpeed = viewModel::cycleRackFocusSpeed,
                                    onTriggerRackPull = viewModel::triggerRackFocusPull,
                                    onToggleSplitScreen = viewModel::toggleSplitScreen,
                                    onToggleLightTrails = viewModel::toggleLightTrails,
                                    onCycleIntervalometer = viewModel::cycleIntervalometerMode,
                                    onToggleIntervalometerRun = viewModel::toggleIntervalometerCapture,
                                    onCycleMicGain = viewModel::cycleMicGainPreset,
                                    onToggleHeadphoneMonitor = viewModel::toggleHeadphoneMonitor,
                                    onResetSelectedToAuto = viewModel::resetSelectedProParameterToAuto,
                                    renderRightDrawerInOverlay = false,
                                    drawerExpanded = proRightDrawerExpanded,
                                    onDrawerExpandedChange = { proRightDrawerExpanded = it },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else if (isCapturing) {
                                // Live Ghost Recording Action Strip: Good-Take Shot Marker (all video modes) + Rack Focus (Pro mode)
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .cameraFrostedGlass(
                                                shape = RoundedCornerShape(14.dp),
                                                active = true,
                                                accentColor = KimoPalette.FocusGold
                                            )
                                            .clickable {
                                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                viewModel.markGoodTakeShot()
                                            }
                                            .testTag("camera_record_mark_good_take")
                                    ) {
                                        val count = state.activeRecordingMarkersMs.size
                                        Text(
                                            text = if (count > 0) "★ MARK ($count)" else "★ MARK TAKE",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.5.sp
                                            ),
                                            color = KimoPalette.FocusGold,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                        )
                                    }
                                    if (state.captureMode == CameraCaptureMode.PRO && state.manualPro.canRackFocusPull) {
                                        val rackAccent = if (state.manualPro.rackFocusPulling) KimoPalette.FocusGold else Color(0xFF00E5FF)
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .cameraFrostedGlass(
                                                    shape = RoundedCornerShape(14.dp),
                                                    active = true,
                                                    accentColor = rackAccent
                                                )
                                                .clickable {
                                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                    viewModel.triggerRackFocusPull()
                                                }
                                                .testTag("camera_pro_live_rack_pull")
                                        ) {
                                            Text(
                                                text = when {
                                                    state.manualPro.rackFocusPulling -> "PULLING…"
                                                    state.manualPro.rackFocusAtB -> "RACK B→A (${state.manualPro.rackFocusSpeed.label})"
                                                    else -> "RACK A→B (${state.manualPro.rackFocusSpeed.label})"
                                                },
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 0.5.sp
                                                ),
                                                color = rackAccent,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            val hasQuickLookActive = state.activeFilterId != CameraFilterCatalog.NONE.id || activeNothingLutSlot > 0
                            if (hasQuickLookActive &&
                                !isCapturing &&
                                !state.showSettingsSheet &&
                                activeSheetKey == null &&
                                !state.captureMode.isStudioMode &&
                                state.captureMode != CameraCaptureMode.DUAL
                            ) {
                                val isLutLook = activeNothingLutSlot > 0
                                val lookLabel = if (isLutLook) {
                                    nothingLutPresets.firstOrNull { it.atlasSlot == activeNothingLutSlot }?.name?.uppercase(java.util.Locale.US)
                                        ?: "LUT $activeNothingLutSlot"
                                } else {
                                    state.activeFilter.name.uppercase(java.util.Locale.US)
                                }
                                val lookIntensity = if (isLutLook) nothingLutIntensity else state.filterIntensity
                                val frostedFill = remember {
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = 0.22f),
                                            Color.White.copy(alpha = 0.10f),
                                            Color.White.copy(alpha = 0.15f)
                                        )
                                    )
                                }
                                val frostedBorder = remember {
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = 0.52f),
                                            Color.White.copy(alpha = 0.16f)
                                        )
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth(0.86f)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.26f))
                                        .background(frostedFill)
                                        .border(0.9.dp, frostedBorder, CircleShape)
                                        .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)
                                        .testTag("camera_quick_look_intensity_slider")
                                ) {
                                    Text(
                                        text = lookLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.4.sp
                                        ),
                                        color = KimoPalette.FocusGold,
                                        maxLines = 1
                                    )
                                    StudioSlider(
                                        label = "",
                                        valueText = "",
                                        value = lookIntensity.coerceIn(0f, 1f),
                                        onValueChange = { nextVal ->
                                            if (isLutLook) {
                                                viewModel.setNothingLutIntensity(nextVal)
                                            } else {
                                                val liveGrade = combineCameraLookGradeSpec(
                                                    filter = state.activeFilter,
                                                    filterIntensity = 1.0f,
                                                    retouch = state.retouch,
                                                    effect = state.activeEffect
                                                )
                                                viewModel.cameraController.liveGlProcessor.updateColorMatrixUniforms(liveGrade)
                                                viewModel.cameraController.liveGlProcessor.updateStylePalette(nextVal)
                                                viewModel.setFilterIntensity(nextVal)
                                            }
                                        },
                                        compact = true,
                                        hapticsEnabled = hapticsEnabled,
                                        activeColor = KimoPalette.FocusGold,
                                        inactiveColor = Color.White.copy(alpha = 0.28f),
                                        thumbIdleColor = KimoPalette.FocusGold,
                                        testTag = "camera_quick_look_intensity_studio_slider",
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${(lookIntensity * 100f).toInt()}%",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                    IconButton(
                                        onClick = {
                                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                                            if (isLutLook) {
                                                viewModel.selectNothingLutSlot(0)
                                            } else {
                                                viewModel.resetFilter()
                                            }
                                        },
                                        modifier = Modifier.testTag("camera_quick_look_intensity_reset")
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Close,
                                            contentDescription = "Clear active filter or LUT",
                                            tint = Color.White.copy(alpha = 0.85f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            if (state.captureMode.isStudioMode) {
                                CameraStudioDialSelector(
                                    selectedMode = state.studioPortraitMode,
                                    blurIntensity = state.studioBlurIntensity,
                                    cutoutBackdropHex = state.studioCutoutBackdropHex,
                                    stageWhiteBackdrop = state.studioStageWhiteBackdrop,
                                    showDepthMapOverlay = state.showDepthMapOverlay,
                                    onToggleDepthMap = viewModel::toggleDepthMapOverlay,
                                    hapticsEnabled = hapticsEnabled,
                                    onSelectMode = viewModel::selectStudioPortraitMode,
                                    onChangeBlur = viewModel::setStudioBlurIntensity,
                                    onLiveDragBlur = { liveBlur ->
                                        viewModel.cameraController.liveGlProcessor.updateStudioBlurUniform(liveBlur)
                                    },
                                    onSelectCutoutBackdropHex = viewModel::setStudioCutoutBackdropHex,
                                    onSelectStageWhiteBackdrop = viewModel::setStudioStageWhiteBackdrop
                                )
                            } else if (state.captureMode == CameraCaptureMode.PORTRAIT && !isCapturing) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    com.kimo.feature.camera.presentation.components.CameraPortraitBlurBar(
                                        blurIntensity = state.studioBlurIntensity,
                                        supportsHardwareBokeh = state.capabilities.supportsBokehExtension,
                                        hapticsEnabled = hapticsEnabled,
                                        onChangeBlur = viewModel::setStudioBlurIntensity,
                                        onLiveDragBlur = { liveBlur ->
                                            viewModel.cameraController.liveGlProcessor.updateStudioBlurUniform(liveBlur)
                                        }
                                    )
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
                            } else if (state.captureMode == CameraCaptureMode.DUAL && !isCapturing) {
                                val frozenSlotsNow by viewModel.frozenPanelBitmaps.collectAsStateWithLifecycle()
                                com.kimo.feature.camera.presentation.components.CameraMultiPanelHudBar(
                                    panelState = state.multiPanel,
                                    hasFrozenSlots = frozenSlotsNow.isNotEmpty(),
                                    isConcurrentDualHardware = state.isDualHardwareConcurrentActive,
                                    lensFacing = state.lensFacing,
                                    showAudioMixControl = state.quality.recordAudio,
                                    pinnedRecipes = state.savedFramePresets.filter { it.isPinnedQuickRecipe }.take(2),
                                    hapticsEnabled = hapticsEnabled,
                                    onSelectLayout = viewModel::selectMultiPanelLayout,
                                    onCycleGutter = viewModel::cycleMultiPanelGutter,
                                    onResetSplits = viewModel::resetMultiPanelSplits,
                                    onToggleSequentialCapture = viewModel::toggleSequentialMultiPanelCapture,
                                    onClearFrozenSlots = viewModel::clearFrozenPanelBitmaps,
                                    onSetDualAudioMix = viewModel::setDualAudioMixBalance,
                                    onPinCurrentRecipe = {
                                        viewModel.saveCurrentFrameRecipe(
                                            includeMultiPanel = true,
                                            pinToQuickBar = true
                                        )
                                    },
                                    onApplyPinnedRecipe = viewModel::applySavedFramePreset,
                                    onOpenFramesDeck = { viewModel.selectTool(CameraTool.FRAMES) },
                                    onSwapDualLenses = viewModel::swapDualCamera,
                                    onPickMediaForActiveSlot = {
                                        pendingMultiPanelPickSlot = state.multiPanel.activeSlotIndex
                                        runCatching {
                                            multiPanelSlotMediaPicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                            )
                                        }
                                    }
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
                    toolsWindowVisible = hudMode is CameraHudMode.ToolsWindow,
                    hapticsEnabled = hapticsEnabled,
                    sensorUiRotationDeg = sensorUiRotationDeg,
                    compactShutterOnly = hudMode.usesCompactShutterOnly,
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
                        if (!state.isEffectiveStillCaptureMode &&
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
                        },
                        onCommitStyle = viewModel::updatePhotographicStyle,
                        onLiveDragPalette = { intensity ->
                            // Pass unscaled filter matrix (1.0) so uStylePalette is the single live intensity scaler (zero double-scaling)
                            val hasFilter = state.activeFilter.id != CameraFilterCatalog.NONE.id
                            val liveGrade = combineCameraLookGradeSpec(
                                filter = state.activeFilter,
                                filterIntensity = if (hasFilter) 1.0f else 0f,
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
                            viewModel.cameraController.liveGlProcessor.updateStylePalette(0.85f)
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
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 2.dp)
                    ) {
                        // Left slot: Native Android Gallery shortcut (Frosted Glass Style)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .minimumInteractiveComponentSize()
                                .size(44.dp)
                                .cameraFrostedGlass(shape = CircleShape)
                                .clickable {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    val savedUri = state.lastSavedGalleryUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
                                    val intent = NativeGallerySaver.buildOpenNativeGalleryIntent(
                                        lastSavedUri = savedUri,
                                        isVideo = state.lastSavedGalleryIsVideo
                                    )
                                    runCatching { context.startActivity(intent) }
                                }
                                .testTag("camera_gallery_shortcut_button")
                        ) {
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
                            },
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 56.dp)
                        )

                        // Right slot: Flip Camera button (hidden in Dual Mode where the Dual HUD owns the single Swap action)
                        if (state.captureMode != CameraCaptureMode.DUAL) {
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
                                },
                                modifier = Modifier.align(Alignment.CenterEnd)
                            )
                        }
                    }
                }
            }

            // Full-Screen Nothing OS Presets-style Frame Card Picker overlay
            if (isFramesDeckHud && !isCapturing) {
                val tel by viewModel.cameraController.dslrTelemetry.collectAsStateWithLifecycle()
                val exifText = "24mm · f/1.8 · ISO ${tel.iso} · ${tel.formattedShutterSpeed()}"
                CameraFramesFullScreenCardPicker(
                    frames = filteredFrames,
                    selectedCategory = activeFrameCategory,
                    customization = state.activeFrame,
                    stampData = state.liveStampData,
                    exifSummary = exifText,
                    savedPresets = state.savedFramePresets,
                    locationPermissionGranted = state.locationPermissionGranted,
                    sensorUiRotationDeg = sensorUiRotationDeg,
                    hapticsEnabled = hapticsEnabled,
                    mirrorPreview = false,
                    liveTileBitmapProvider = { liveTileBitmapState.value },
                    onSelectCategory = { activeFrameCategory = it },
                    onPreviewFrame = { frameId ->
                        viewModel.selectCameraFrame(frameId)
                        val spec = CameraFrameCatalog.byId(frameId)
                        if (spec.usesLocation && !state.locationPermissionGranted) {
                            requestLocationForFrameStamp()
                        }
                    },
                    onConfirmFrame = { frameId ->
                        viewModel.selectCameraFrame(frameId)
                        val spec = CameraFrameCatalog.byId(frameId)
                        if (spec.usesLocation && !state.locationPermissionGranted) {
                            requestLocationForFrameStamp()
                        }
                        viewModel.selectTool(null)
                    },
                    onRequestLocationPermission = requestLocationForFrameStamp,
                    onSetBorderColor = viewModel::setFrameBorderColor,
                    onSetThickness = viewModel::setFrameThickness,
                    onSetCornerRadius = viewModel::setFrameCornerRadius,
                    onToggleClock = viewModel::toggleFrameClock,
                    onToggleDate = viewModel::toggleFrameDate,
                    onToggleLocation = {
                        if (!state.locationPermissionGranted) {
                            requestLocationForFrameStamp()
                        } else {
                            viewModel.toggleFrameLocation()
                        }
                    },
                    onToggle24Hour = viewModel::toggleFrame24Hour,
                    onToggleExif = viewModel::toggleFrameExif,
                    onToggleCompass = viewModel::toggleFrameCompass,
                    onToggleAltitude = viewModel::toggleFrameAltitude,
                    onToggleWeather = viewModel::toggleFrameWeather,
                    onSetCaption = viewModel::setFrameCaption,
                    onSavePreset = { name -> viewModel.saveCurrentFrameAsPreset(name) },
                    onApplyPreset = viewModel::applySavedFramePreset,
                    onTogglePinPreset = viewModel::togglePinSavedFramePreset,
                    onDeletePreset = viewModel::deleteSavedFramePreset,
                    onResetFrame = viewModel::resetCameraFrame,
                    onDismiss = { viewModel.selectTool(null) },
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(900f)
                )
            }
        }

        // Right-side Interactive Drag Drawer anchored directly to the screen right edge (0dp gap)
        val showProRightDrawer = state.captureMode == CameraCaptureMode.PRO &&
            !isCapturing &&
            !isFramesDeckHud &&
            hudMode.activeSheetToolOrNull == null &&
            !isIphoneFilterHud &&
            !isEffectsSwipeHud &&
            !isRetouchHud &&
            hudMode !is CameraHudMode.ToolsWindow
        if (showProRightDrawer) {
            CameraProRightDrawer(
                expanded = proRightDrawerExpanded,
                onExpandedChange = { proRightDrawerExpanded = it },
                config = state.manualPro,
                anamorphic = state.quality.anamorphicDeSqueeze,
                frameGuide = state.quality.cinemaFrameGuide,
                dualCameraMode = state.dualCameraMode,
                hapticsEnabled = hapticsEnabled,
                liveHistogramBins = liveHistogramBins,
                savedPresets = state.savedProPresets,
                pinnedQuickRecipes = state.savedFramePresets.filter { it.isPinnedQuickRecipe }.take(2),
                onToggleFocusPeaking = viewModel::toggleFocusPeaking,
                onToggleZebraStripes = viewModel::toggleZebraStripes,
                onToggleFalseColor = viewModel::toggleFalseColor,
                onCycleCineMist = viewModel::cycleCineMist,
                onToggleShutter180Lock = viewModel::toggleShutterAngle180Lock,
                onToggleHistogram = viewModel::toggleExposureHistogram,
                onCycleAnamorphic = viewModel::cycleAnamorphicDeSqueeze,
                onCycleFrameGuide = viewModel::cycleCinemaFrameGuide,
                onCycleDualCamera = viewModel::cycleDualCameraMode,
                onTapPreset = viewModel::onProPresetTapped,
                onLongPressSavePreset = viewModel::saveProPreset,
                onTapPinnedRecipe = viewModel::applySavedFramePreset,
                onToggleSplitScreen = viewModel::toggleSplitScreen,
                onToggleLightTrails = viewModel::toggleLightTrails,
                onCycleIntervalometer = viewModel::cycleIntervalometerMode,
                onToggleIntervalometerRun = viewModel::toggleIntervalometerCapture,
                onCycleMicGain = viewModel::cycleMicGainPreset,
                onToggleHeadphoneMonitor = viewModel::toggleHeadphoneMonitor,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .zIndex(30f)
            )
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

        // Full-screen warm-white Front Camera Flash ring with central circular cutout (zero touch blocking)
        if (!isFramesDeckHud) {
            FrontCameraScreenFlashOverlay(
                lensFacing = state.lensFacing,
                flashMode = state.flashMode,
                screenFlashActive = state.screenFlashActive,
                shutterFlashNonce = state.shutterFlashNonce,
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(950f)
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
