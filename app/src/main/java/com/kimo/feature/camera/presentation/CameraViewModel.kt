package com.kimo.feature.camera.presentation

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.speech.SpeechRecognizer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kimo.application.KimoContainer
import com.kimo.core.audio.MusicMoodFilter
import com.kimo.core.audio.MusicSourceFilter
import com.kimo.core.audio.OpenSourceMusicRepository
import com.kimo.core.audio.SoundLibraryCatalog
import com.kimo.core.audio.SoundLibraryItem
import com.kimo.core.audio.StudioMusicTrack
import com.kimo.core.database.AppSettings
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.EditorProject
import com.kimo.feature.camera.data.audio.CameraSoundConfig
import com.kimo.feature.camera.data.audio.CameraSoundEngine
import com.kimo.feature.camera.data.camera.CameraXController
import com.kimo.feature.camera.data.recording.CameraRecordingProcessor
import com.kimo.feature.camera.data.repository.CameraStudioRepository
import com.kimo.feature.camera.domain.model.CameraAudioMixMode
import com.kimo.feature.camera.domain.model.CameraCapabilities
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraColorMode
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraEffectSpec
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CameraFlashMode
import com.kimo.feature.camera.domain.model.CameraLensFacing
import com.kimo.feature.camera.domain.model.CameraMicSource
import com.kimo.feature.camera.domain.model.CameraMusicConfig
import com.kimo.feature.camera.domain.model.CameraQualityConfig
import com.kimo.feature.camera.domain.model.CameraResolution
import com.kimo.feature.camera.domain.model.CameraSpeedMode
import com.kimo.feature.camera.domain.model.CameraTool
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.FocusTapIndicator
import com.kimo.feature.camera.domain.model.GreenScreenConfig
import com.kimo.feature.camera.domain.model.GreenScreenKeyColor
import com.kimo.feature.camera.domain.model.RecordedTake
import com.kimo.feature.camera.domain.model.RecordingPhase
import com.kimo.feature.camera.domain.model.RetouchConfig
import com.kimo.feature.camera.domain.model.StoryboardScene
import com.kimo.feature.camera.domain.model.StudioPortraitMode
import com.kimo.feature.camera.domain.model.TeleprompterConfig
import com.kimo.feature.camera.domain.model.TeleprompterScript
import com.kimo.feature.camera.domain.model.TimerCountdownMode
import com.kimo.feature.camera.permissions.CameraPermissionManager
import com.kimo.feature.camera.sensors.HorizonRollTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.roundToInt

class CameraViewModel(
    private val appContext: Context,
    private val repository: CameraStudioRepository,
    private val recordingProcessor: CameraRecordingProcessor,
    private val openSourceMusicRepository: OpenSourceMusicRepository,
    private val isSegmentationModelInstalled: () -> Boolean
) : ViewModel() {

    val cameraController = CameraXController(appContext)
    private val soundEngine = CameraSoundEngine()

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private val _musicCatalogTracks = MutableStateFlow<List<StudioMusicTrack>>(emptyList())
    val musicCatalogTracks: StateFlow<List<StudioMusicTrack>> = _musicCatalogTracks.asStateFlow()

    private val _musicMoodFilter = MutableStateFlow(MusicMoodFilter.FEATURED)
    val musicMoodFilter: StateFlow<MusicMoodFilter> = _musicMoodFilter.asStateFlow()

    private val _musicSourceFilter = MutableStateFlow(MusicSourceFilter.ALL)
    val musicSourceFilter: StateFlow<MusicSourceFilter> = _musicSourceFilter.asStateFlow()

    private val _isLoadingMusicCatalog = MutableStateFlow(false)
    val isLoadingMusicCatalog: StateFlow<Boolean> = _isLoadingMusicCatalog.asStateFlow()

    private val _downloadingMusicTrackId = MutableStateFlow<String?>(null)
    val downloadingMusicTrackId: StateFlow<String?> = _downloadingMusicTrackId.asStateFlow()

    private val _recordingStartedNonce = MutableStateFlow(0)
    val recordingStartedNonce: StateFlow<Int> = _recordingStartedNonce.asStateFlow()

    private val _nothingLutPresets = MutableStateFlow(com.kimo.feature.camera.effects.CubeLutAtlas.BUILT_IN_PRESETS)
    val nothingLutPresets: StateFlow<List<com.kimo.feature.camera.effects.NothingFilterPreset>> = _nothingLutPresets.asStateFlow()

    private val _activeNothingLutSlot = MutableStateFlow(0)
    val activeNothingLutSlot: StateFlow<Int> = _activeNothingLutSlot.asStateFlow()

    private val _nothingLutIntensity = MutableStateFlow(1f)
    val nothingLutIntensity: StateFlow<Float> = _nothingLutIntensity.asStateFlow()

    private var countdownJob: Job? = null
    private var musicSearchJob: Job? = null
    private var zoomAnimJob: Job? = null
    private var musicPlayer: MediaPlayer? = null
    private var isPreviewingMusicOnly = false
    private var lastZoomTickStep = -1
    private var lastUserZoomDispatchMs = 0L
    private var lastThermalStorageSampleMs = 0L
    private val activeHorizonRollTrack = HorizonRollTrack(maxAbsRollDegreesLimit = 180f)
    @Volatile
    private var latestRollDegrees: Float = 0f

    init {
        refreshPermissionsAndHardware()
        observePersistedData()
        refreshOpenSourceMusic(query = "", mood = MusicMoodFilter.FEATURED, source = MusicSourceFilter.ALL)
    }

    fun syncSoundSettings(settings: AppSettings) {
        val cfg = CameraSoundConfig(
            masterEnabled = settings.cameraSoundsEnabled,
            zoomTickEnabled = settings.cameraZoomSoundEnabled,
            shutterEnabled = settings.cameraShutterSoundEnabled,
            recordEnabled = settings.cameraRecordSoundEnabled,
            countdownEnabled = settings.cameraCountdownSoundEnabled
        )
        soundEngine.updateConfig(cfg)
        _uiState.update { it.copy(soundConfig = cfg) }
    }

    fun syncVisionModelSelection(
        settings: AppSettings,
        catalog: List<com.kimo.core.model.LocalModelSpec>,
        installedIds: Set<String>
    ) {
        val selectedId = settings.selectedVisionModelId?.takeIf { it.isNotBlank() }
        val spec = selectedId?.let { id ->
            catalog.firstOrNull { it.id == id && it.category == com.kimo.core.model.ModelCategory.VISION }
        }
        val selectedReady = selectedId != null && selectedId in installedIds
        _uiState.update {
            it.copy(
                selectedVisionModelId = selectedId,
                selectedVisionModelLabel = spec?.name,
                segmentationModelInstalled = selectedReady
            )
        }
    }

    private fun observePersistedData() {
        viewModelScope.launch {
            repository.preferencesFlow.collect { prefs ->
                _uiState.update { cur ->
                    cur.copy(
                        quality = prefs.quality,
                        teleprompter = cur.teleprompter.copy(
                            scrollSpeedPxPerSec = prefs.teleprompter.scrollSpeedPxPerSec,
                            fontSizeSp = prefs.teleprompter.fontSizeSp,
                            alignment = prefs.teleprompter.alignment,
                            textColorHex = prefs.teleprompter.textColorHex,
                            backgroundOpacity = prefs.teleprompter.backgroundOpacity,
                            verticalPositionFraction = prefs.teleprompter.verticalPositionFraction,
                            horizontalOffsetFraction = prefs.teleprompter.horizontalOffsetFraction,
                            lineSpacingMultiplier = prefs.teleprompter.lineSpacingMultiplier,
                            widthFraction = prefs.teleprompter.widthFraction,
                            heightDp = prefs.teleprompter.heightDp,
                            scrollDirection = prefs.teleprompter.scrollDirection,
                            mirrorMode = prefs.teleprompter.mirrorMode,
                            countdownBeforeScrollSec = prefs.teleprompter.countdownBeforeScrollSec,
                            autoScrollDuringRecording = prefs.teleprompter.autoScrollDuringRecording,
                            voiceFollowingEnabled = prefs.teleprompter.voiceFollowingEnabled,
                            highlightReadingLine = prefs.teleprompter.highlightReadingLine
                        ),
                        favoriteFilterIds = prefs.favoriteFilterIds,
                        activeScriptId = cur.activeScriptId ?: prefs.lastActiveScriptId
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.scriptsFlow.collect { scripts ->
                _uiState.update { cur ->
                    cur.copy(
                        scripts = scripts,
                        activeScriptId = cur.activeScriptId?.takeIf { id -> scripts.any { it.id == id } }
                            ?: scripts.firstOrNull()?.id
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.storyboardFlow.collect { scenes ->
                _uiState.update { it.copy(storyboardScenes = scenes) }
            }
        }
    }

    fun refreshPermissionsAndHardware() {
        val storage = CameraPermissionManager.queryStorageStatus(recordingProcessor.recordingsDirectory())
        val speechOffline = runCatching { SpeechRecognizer.isRecognitionAvailable(appContext) }.getOrDefault(false)
        val hasCamPerm = CameraPermissionManager.hasCameraPermission(appContext)
        val thermalBanner = readThermalWarningBanner()
        _uiState.update {
            it.copy(
                cameraPermissionGranted = hasCamPerm,
                cameraPermissionPermanentlyDenied = if (hasCamPerm) false else it.cameraPermissionPermanentlyDenied,
                audioPermissionGranted = CameraPermissionManager.hasAudioPermission(appContext),
                cameraAvailable = CameraPermissionManager.hasAnyCameraHardware(appContext),
                micAvailable = CameraPermissionManager.hasMicrophoneHardware(appContext),
                availableStorageMb = storage.availableMb,
                isLowStorage = storage.isLowStorage,
                thermalWarningBanner = thermalBanner,
                segmentationModelInstalled = it.selectedVisionModelId != null && runCatching { isSegmentationModelInstalled() }.getOrDefault(false),
                voiceFollowingAvailableOffline = speechOffline
            )
        }
    }

    private fun readThermalWarningBanner(): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return null
        val status = runCatching { pm.currentThermalStatus }.getOrDefault(PowerManager.THERMAL_STATUS_NONE)
        return when {
            status >= PowerManager.THERMAL_STATUS_CRITICAL ->
                "High device temperature — stop recording to cool down"
            status >= PowerManager.THERMAL_STATUS_SEVERE ->
                "Device warming up — consider lowering FPS/resolution"
            else -> null
        }
    }

    fun onCameraPermissionResult(granted: Boolean, permanentlyDenied: Boolean) {
        _uiState.update {
            it.copy(
                cameraPermissionGranted = granted,
                cameraPermissionPermanentlyDenied = !granted && permanentlyDenied
            )
        }
        refreshPermissionsAndHardware()
    }

    fun onAudioPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(audioPermissionGranted = granted) }
        refreshPermissionsAndHardware()
    }

    fun onCapabilitiesReady(capabilities: CameraCapabilities) {
        _uiState.update { cur ->
            val clampedRes = if (cur.quality.resolution in capabilities.supportedResolutions) {
                cur.quality.resolution
            } else {
                capabilities.supportedResolutions.lastOrNull() ?: CameraResolution.FHD_1080P
            }
            val clampedFps = if (cur.quality.fps in capabilities.supportedFps) cur.quality.fps else 30
            val clampedColor = if (cur.quality.colorMode == CameraColorMode.HDR && !capabilities.supportsHdr) {
                CameraColorMode.SDR
            } else cur.quality.colorMode
            cur.copy(
                capabilities = capabilities,
                quality = cur.quality.copy(
                    resolution = clampedRes,
                    fps = clampedFps,
                    colorMode = clampedColor
                )
            )
        }
    }

    fun onCameraReady() {
        _uiState.update { it.copy(isCameraReady = true, errorBanner = null) }
    }

    fun onCameraError(message: String) {
        _uiState.update { it.copy(errorBanner = message) }
    }

    fun clearBanners() {
        _uiState.update { it.copy(statusBanner = null, errorBanner = null) }
    }

    fun toggleLensFacing() {
        val state = _uiState.value
        if (state.recordingPhase == RecordingPhase.RECORDING || state.recordingPhase == RecordingPhase.PAUSED) return
        val next = if (state.lensFacing == CameraLensFacing.FRONT) CameraLensFacing.BACK else CameraLensFacing.FRONT
        if (next == CameraLensFacing.FRONT && !state.capabilities.hasFrontCamera) return
        if (next == CameraLensFacing.BACK && !state.capabilities.hasBackCamera) return
        cameraController.liveGlProcessor.clearUserFocusOverride()
        _uiState.update { it.copy(lensFacing = next, zoomRatio = 1.0f, exposureIndex = 0) }
    }

    fun cycleFlashMode() {
        val next = when (_uiState.value.flashMode) {
            CameraFlashMode.OFF -> CameraFlashMode.ON
            CameraFlashMode.ON -> CameraFlashMode.AUTO
            CameraFlashMode.AUTO -> CameraFlashMode.TORCH
            CameraFlashMode.TORCH -> CameraFlashMode.OFF
        }
        _uiState.update { it.copy(flashMode = next) }
        cameraController.applyFlashMode(next, _uiState.value.lensFacing)
    }

    /**
     * Immediate zero-latency zoom dispatch used by continuous pinch-to-zoom and semicircular dial drags.
     */
    fun setZoomRatio(ratio: Float) {
        zoomAnimJob?.cancel()
        zoomAnimJob = null
        dispatchZoomImmediate(ratio, playTick = true)
    }

    /**
     * Butter-smooth logarithmic zoom transition (~210ms) when tapping discrete lens stops (0.5x, 1x, 2x, 3x, 5x).
     * Immediately cancelled if the user starts pinching or dragging.
     */
    fun animateZoomTo(targetRatio: Float) {
        val caps = _uiState.value.capabilities
        val target = targetRatio.coerceIn(caps.minZoomRatio, caps.maxZoomRatio)
        val start = _uiState.value.zoomRatio.coerceIn(caps.minZoomRatio, caps.maxZoomRatio)
        if (kotlin.math.abs(target - start) < 0.015f) {
            dispatchZoomImmediate(target, playTick = true)
            return
        }
        zoomAnimJob?.cancel()
        soundEngine.playZoomTick()
        zoomAnimJob = viewModelScope.launch {
            val startLog = kotlin.math.ln(start.coerceAtLeast(0.1f).toDouble())
            val endLog = kotlin.math.ln(target.coerceAtLeast(0.1f).toDouble())
            val durationMs = 210L
            val t0 = android.os.SystemClock.uptimeMillis()
            while (true) {
                val elapsed = android.os.SystemClock.uptimeMillis() - t0
                val raw = (elapsed.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                // Smooth cubic ease-out for cinematic optical lens glide
                val eased = 1f - (1f - raw) * (1f - raw) * (1f - raw)
                val interp = kotlin.math.exp(startLog + (endLog - startLog) * eased).toFloat()
                dispatchZoomImmediate(interp, playTick = false)
                if (raw >= 1f) break
                delay(12L)
            }
            dispatchZoomImmediate(target, playTick = false)
            zoomAnimJob = null
        }
    }

    private fun dispatchZoomImmediate(ratio: Float, playTick: Boolean) {
        val caps = _uiState.value.capabilities
        val clamped = ratio.coerceIn(caps.minZoomRatio, caps.maxZoomRatio)
        lastUserZoomDispatchMs = android.os.SystemClock.uptimeMillis()
        if (playTick) {
            val step = (clamped * 10f).roundToInt()
            if (lastZoomTickStep != -1 && step != lastZoomTickStep) {
                soundEngine.playZoomTick()
            }
            lastZoomTickStep = step
        } else {
            lastZoomTickStep = (clamped * 10f).roundToInt()
        }
        cameraController.setZoomRatio(clamped)
        if (kotlin.math.abs(_uiState.value.zoomRatio - clamped) > 0.003f) {
            _uiState.update { it.copy(zoomRatio = clamped) }
        }
    }

    fun onZoomObserved(ratio: Float) {
        // Ignore echo callbacks during user-driven gestures/animations to prevent redundant recompositions & double ticks
        val now = android.os.SystemClock.uptimeMillis()
        if (zoomAnimJob?.isActive == true || (now - lastUserZoomDispatchMs) < 160L) return
        if (kotlin.math.abs(_uiState.value.zoomRatio - ratio) > 0.008f) {
            lastZoomTickStep = (ratio * 10f).roundToInt()
            _uiState.update { it.copy(zoomRatio = ratio) }
        }
    }

    fun setExposureIndex(index: Int) {
        val caps = _uiState.value.capabilities
        val clamped = index.coerceIn(caps.exposureRangeMin, caps.exposureRangeMax)
        _uiState.update { it.copy(exposureIndex = clamped) }
        cameraController.setExposureIndex(clamped)
    }

    fun onFocusTap(xFraction: Float, yFraction: Float, lockAeAf: Boolean = false) {
        soundEngine.playFocusLock()
        _uiState.update {
            it.copy(
                focusIndicator = FocusTapIndicator(
                    xFraction = xFraction,
                    yFraction = yFraction,
                    timestampMs = System.currentTimeMillis(),
                    isAeAfLocked = lockAeAf
                ),
                statusBanner = if (lockAeAf) "AE/AF Lock On" else it.statusBanner
            )
        }
    }

    fun unlockAeAf() {
        cameraController.unlockFocusAndExposure()
        cameraController.liveGlProcessor.clearUserFocusOverride()
        _uiState.update {
            it.copy(
                focusIndicator = it.focusIndicator?.copy(isAeAfLocked = false),
                statusBanner = "AE/AF Unlocked"
            )
        }
    }

    fun onHorizonRollUpdated(rollDegrees: Float) {
        latestRollDegrees = rollDegrees
        val cur = _uiState.value
        if (cur.recordingPhase == RecordingPhase.RECORDING && cur.quality.horizontalLockEnabled) {
            activeHorizonRollTrack.recordSample(cur.recordingDurationMs, rollDegrees)
        }
    }

    fun setCaptureMode(mode: CameraCaptureMode) {
        val state = _uiState.value
        if (state.recordingPhase != RecordingPhase.IDLE) return
        val caps = state.capabilities
        val allowedTools = com.kimo.feature.camera.presentation.components.visibleRailToolsForMode(mode) + CameraTool.EFFECTS
        val sanitizedActiveTool = state.activeTool?.takeIf { it in allowedTools }
        val keepTeleprompter = (mode == CameraCaptureMode.VIDEO || mode == CameraCaptureMode.ACTION) && state.teleprompter.visible

        // Restore pre-Action movie settings when leaving ACTION mode
        val leavingAction = state.captureMode == CameraCaptureMode.ACTION && mode != CameraCaptureMode.ACTION
        val restoredBaseQuality = if (leavingAction && state.preActionQualitySnapshot != null) {
            state.preActionQualitySnapshot
        } else {
            state.quality
        }
        val restoredBaseZoom = if (leavingAction && state.preActionZoomSnapshot != null) {
            state.preActionZoomSnapshot.coerceIn(caps.minZoomRatio, caps.maxZoomRatio)
        } else {
            state.zoomRatio
        }
        val clearedActionSnapshotQuality = if (leavingAction) null else state.preActionQualitySnapshot
        val clearedActionSnapshotZoom = if (leavingAction) null else state.preActionZoomSnapshot
        if (leavingAction && state.preActionZoomSnapshot != null) {
            cameraController.setZoomRatio(restoredBaseZoom)
        }

        when (mode) {
            CameraCaptureMode.SLOW_MO -> {
                val availableSlowFps = (caps.highSpeedFpsOptions + caps.supportedFps.filter { it >= 60 })
                    .distinct()
                    .sorted()
                val slowFps = availableSlowFps.lastOrNull() ?: caps.maxSlowMoFps.coerceIn(30, 240)
                val banner = if (caps.supportsHardwareSlowMo) {
                    "Slow-Mo • ${slowFps} FPS"
                } else {
                    "Slow-Mo • ${slowFps.coerceAtLeast(30)} FPS"
                }
                _uiState.update {
                    it.copy(
                        captureMode = mode,
                        activeTool = sanitizedActiveTool,
                        teleprompter = it.teleprompter.copy(visible = false),
                        slowMoTargetFps = slowFps.coerceIn(30, 240),
                        quality = restoredBaseQuality.copy(fps = slowFps.coerceIn(30, 240)),
                        zoomRatio = restoredBaseZoom,
                        preActionQualitySnapshot = clearedActionSnapshotQuality,
                        preActionZoomSnapshot = clearedActionSnapshotZoom,
                        statusBanner = banner
                    )
                }
            }
            CameraCaptureMode.VIDEO -> {
                val restoredFps = if (state.captureMode == CameraCaptureMode.SLOW_MO && restoredBaseQuality.fps > 60) {
                    if (60 in caps.supportedFps) 60 else 30
                } else {
                    restoredBaseQuality.fps
                }
                _uiState.update {
                    it.copy(
                        captureMode = mode,
                        activeTool = sanitizedActiveTool,
                        teleprompter = it.teleprompter.copy(visible = keepTeleprompter),
                        quality = restoredBaseQuality.copy(fps = restoredFps),
                        zoomRatio = restoredBaseZoom,
                        preActionQualitySnapshot = clearedActionSnapshotQuality,
                        preActionZoomSnapshot = clearedActionSnapshotZoom
                    )
                }
            }
            CameraCaptureMode.PHOTO -> {
                val restoredFps = if (state.captureMode == CameraCaptureMode.SLOW_MO && restoredBaseQuality.fps > 60) {
                    if (60 in caps.supportedFps) 60 else 30
                } else {
                    restoredBaseQuality.fps
                }
                _uiState.update {
                    it.copy(
                        captureMode = mode,
                        activeTool = sanitizedActiveTool,
                        teleprompter = it.teleprompter.copy(visible = false),
                        quality = restoredBaseQuality.copy(fps = restoredFps),
                        zoomRatio = restoredBaseZoom,
                        preActionQualitySnapshot = clearedActionSnapshotQuality,
                        preActionZoomSnapshot = clearedActionSnapshotZoom
                    )
                }
            }
            CameraCaptureMode.PORTRAIT -> {
                val restoredFps = if (state.captureMode == CameraCaptureMode.SLOW_MO && restoredBaseQuality.fps > 60) {
                    if (60 in caps.supportedFps) 60 else 30
                } else {
                    restoredBaseQuality.fps
                }
                _uiState.update {
                    it.copy(
                        captureMode = mode,
                        activeTool = sanitizedActiveTool,
                        teleprompter = it.teleprompter.copy(visible = false),
                        quality = restoredBaseQuality.copy(fps = restoredFps),
                        zoomRatio = restoredBaseZoom,
                        preActionQualitySnapshot = clearedActionSnapshotQuality,
                        preActionZoomSnapshot = clearedActionSnapshotZoom,
                        statusBanner = "Portrait • ${it.studioPortraitMode.label}"
                    )
                }
            }
            CameraCaptureMode.ACTION -> {
                val snapshotQuality = state.preActionQualitySnapshot ?: restoredBaseQuality
                val snapshotZoom = state.preActionZoomSnapshot ?: restoredBaseZoom
                val actionFps = when {
                    60 in caps.supportedFps -> 60
                    caps.supportedFps.isNotEmpty() -> caps.supportedFps.max()
                    else -> 30
                }
                val actionResolution = when {
                    CameraResolution.QHD_1440P in caps.supportedResolutions -> CameraResolution.QHD_1440P
                    CameraResolution.FHD_1080P in caps.supportedResolutions -> CameraResolution.FHD_1080P
                    else -> snapshotQuality.resolution
                }
                val actionZoom = if (caps.minZoomRatio < 0.9f) caps.minZoomRatio else 1.0f.coerceIn(caps.minZoomRatio, caps.maxZoomRatio)
                cameraController.setZoomRatio(actionZoom)
                _uiState.update {
                    it.copy(
                        captureMode = mode,
                        activeTool = sanitizedActiveTool,
                        teleprompter = it.teleprompter.copy(visible = keepTeleprompter),
                        preActionQualitySnapshot = snapshotQuality,
                        preActionZoomSnapshot = snapshotZoom,
                        zoomRatio = actionZoom,
                        quality = snapshotQuality.copy(
                            resolution = actionResolution,
                            fps = actionFps,
                            videoStabilizationEnabled = true,
                            horizontalLockEnabled = true
                        ),
                        statusBanner = "Action • Steady ${actionFps} FPS • H-Lock"
                    )
                }
            }
        }
    }

    /**
     * Selects sensor FPS (`60 FPS`, `120 FPS`, `240 FPS`) inside Slow-Mo mode without
     * ever mutating the Video mode speed multiplier (`speedMode`).
     */
    fun selectSlowMoFps(targetFps: Int) {
        val state = _uiState.value
        if (state.recordingPhase != RecordingPhase.IDLE) return
        val caps = state.capabilities
        val availableFps = (caps.highSpeedFpsOptions + caps.supportedFps).distinct().sorted()
        val resolvedFps = availableFps.lastOrNull { it <= targetFps } ?: targetFps.coerceIn(30, 240)
        _uiState.update {
            it.copy(
                slowMoTargetFps = resolvedFps,
                quality = it.quality.copy(fps = resolvedFps),
                statusBanner = "Slow-Mo • ${resolvedFps} FPS"
            )
        }
    }

    fun selectStudioPortraitMode(mode: StudioPortraitMode) {
        _uiState.update {
            it.copy(
                studioPortraitMode = mode,
                statusBanner = "Portrait • ${mode.label}"
            )
        }
    }

    fun setStudioBlurIntensity(intensity: Float) {
        _uiState.update { it.copy(studioBlurIntensity = intensity.coerceIn(0f, 1.0f)) }
    }

    fun setStudioCutoutBackdropHex(colorHex: Long) {
        _uiState.update { it.copy(studioCutoutBackdropHex = colorHex) }
    }

    fun setStudioStageWhiteBackdrop(white: Boolean) {
        _uiState.update { it.copy(studioStageWhiteBackdrop = white) }
    }

    fun updateDeviceTilt(degrees: Float) {
        latestRollDegrees = degrees
        _uiState.update { it.copy(deviceTiltDegrees = degrees) }
    }

    // Tool Rail selection
    fun selectTool(tool: CameraTool?) {
        _uiState.update { cur ->
            val next = if (cur.activeTool == tool) null else tool
            val showTeleprompter = if (tool == CameraTool.TELEPROMPTER) {
                !cur.teleprompter.visible
            } else {
                cur.teleprompter.visible
            }
            cur.copy(
                activeTool = if (tool == CameraTool.TELEPROMPTER) null else next,
                teleprompter = cur.teleprompter.copy(visible = showTeleprompter),
                showSettingsSheet = false
            )
        }
    }

    fun setShowSettingsSheet(show: Boolean) {
        _uiState.update { it.copy(showSettingsSheet = show, activeTool = if (show) null else it.activeTool) }
    }

    fun setShowStoryboardSheet(show: Boolean) {
        _uiState.update { it.copy(showStoryboardSheet = show) }
    }

    fun setShowClipReviewSheet(show: Boolean) {
        _uiState.update { it.copy(showClipReviewSheet = show) }
    }

    // Quality & Settings
    fun updateQuality(transform: (CameraQualityConfig) -> CameraQualityConfig) {
        val updated = transform(_uiState.value.quality)
        _uiState.update { it.copy(quality = updated) }
        viewModelScope.launch { repository.saveQuality(updated) }
    }

    fun cycleResolution() {
        val cur = _uiState.value
        val supported = cur.capabilities.supportedResolutions
        if (supported.isEmpty()) return
        val idx = supported.indexOf(cur.quality.resolution)
        val next = supported[(idx + 1) % supported.size]
        updateQuality { it.copy(resolution = next) }
    }

    fun cycleFps() {
        val cur = _uiState.value
        val supported = cur.capabilities.supportedFps.ifEmpty { listOf(30, 60) }
        val idx = supported.indexOf(cur.quality.fps)
        val next = supported[(idx + 1) % supported.size]
        updateQuality { it.copy(fps = next) }
    }

    fun toggleHorizontalLock() {
        val nextEnabled = !_uiState.value.quality.horizontalLockEnabled
        updateQuality {
            it.copy(
                horizontalLockEnabled = nextEnabled,
                videoStabilizationEnabled = if (nextEnabled) true else it.videoStabilizationEnabled
            )
        }
        _uiState.update {
            it.copy(statusBanner = if (nextEnabled) "Horizontal Lock On" else "Horizontal Lock Off")
        }
    }

    // Timer & Speed
    fun setTimerMode(mode: TimerCountdownMode) {
        _uiState.update { it.copy(timerMode = mode) }
    }

    fun setCustomTimerSeconds(sec: Int) {
        _uiState.update { it.copy(customTimerSeconds = sec.coerceIn(1, 30), timerMode = TimerCountdownMode.CUSTOM) }
    }

    fun setTimerAudioTick(enabled: Boolean) {
        _uiState.update { it.copy(timerAudioTickEnabled = enabled) }
    }

    fun setTimerHapticTick(enabled: Boolean) {
        _uiState.update { it.copy(timerHapticTickEnabled = enabled) }
    }

    fun setSpeedMode(mode: CameraSpeedMode) {
        _uiState.update { it.copy(speedMode = mode) }
    }

    // Filters, Retouch, Effects
    fun selectFilter(filterId: String) {
        _uiState.update { it.copy(activeFilterId = filterId) }
    }

    fun setFilterIntensity(intensity: Float) {
        _uiState.update { it.copy(filterIntensity = intensity.coerceIn(0f, 1f)) }
    }

    fun toggleFavoriteFilter(filterId: String) {
        val next = _uiState.value.favoriteFilterIds.toMutableSet().apply {
            if (!add(filterId)) remove(filterId)
        }
        _uiState.update { it.copy(favoriteFilterIds = next) }
        viewModelScope.launch { repository.saveFavoriteFilters(next) }
    }

    fun updatePhotographicStyle(
        tone: Float = _uiState.value.photographicStyle.tone,
        color: Float = _uiState.value.photographicStyle.color,
        skinProtection: Float = _uiState.value.photographicStyle.skinProtection
    ) {
        _uiState.update {
            it.copy(
                photographicStyle = com.kimo.feature.camera.domain.model.PhotographicStylePadConfig(
                    tone = tone.coerceIn(-1f, 1f),
                    color = color.coerceIn(-1f, 1f),
                    skinProtection = skinProtection.coerceIn(0f, 1f)
                )
            )
        }
    }

    fun resetPhotographicStyle() {
        _uiState.update {
            it.copy(photographicStyle = com.kimo.feature.camera.domain.model.PhotographicStylePadConfig())
        }
    }

    fun resetFilter() {
        _activeNothingLutSlot.value = 0
        _nothingLutIntensity.value = 1f
        cameraController.liveGlProcessor.setActiveLutAtlasSlot(0, 1f)
        cameraController.liveGlProcessor.updateStylePalette(1f)
        _uiState.update {
            it.copy(
                activeFilterId = CameraFilterCatalog.NONE.id,
                filterIntensity = 0.85f,
                photographicStyle = com.kimo.feature.camera.domain.model.PhotographicStylePadConfig()
            )
        }
    }

    fun selectNothingLutSlot(slot: Int) {
        val clamped = slot.coerceIn(0, cameraController.liveGlProcessor.cubeLutAtlas.maxSlots - 1)
        _activeNothingLutSlot.value = clamped
        cameraController.liveGlProcessor.setActiveLutAtlasSlot(clamped, _nothingLutIntensity.value)
    }

    fun setNothingLutIntensity(intensity: Float) {
        val clamped = intensity.coerceIn(0f, 1f)
        _nothingLutIntensity.value = clamped
        cameraController.liveGlProcessor.setActiveLutAtlasSlot(_activeNothingLutSlot.value, clamped)
    }

    fun importCubeLutUri(uri: Uri) {
        viewModelScope.launch {
            val parsed = withContext(Dispatchers.IO) {
                runCatching {
                    cameraController.liveGlProcessor.cubeLutAtlas.parseCubeUri(appContext, uri)
                }.getOrNull()
            }
            if (parsed == null) {
                _uiState.update { it.copy(errorBanner = "Could not parse .cube 3D LUT file.") }
                return@launch
            }
            val currentList = _nothingLutPresets.value
            val maxSlots = cameraController.liveGlProcessor.cubeLutAtlas.maxSlots
            val usedSlots = currentList.map { it.atlasSlot }.toSet()
            val targetSlot = (8 until maxSlots).firstOrNull { it !in usedSlots } ?: (maxSlots - 1)
            cameraController.liveGlProcessor.uploadLutAtlasSlot(targetSlot, parsed.rgbaSlice)
            val cleanTitle = parsed.title?.trim().orEmpty().ifBlank { "Custom LUT ${targetSlot - 7}" }.take(18)
            val newPreset = com.kimo.feature.camera.effects.NothingFilterPreset(
                id = "custom_cube_$targetSlot",
                name = cleanTitle,
                atlasSlot = targetSlot,
                isCustomCube = true
            )
            _nothingLutPresets.value = currentList.filterNot { it.atlasSlot == targetSlot } + newPreset
            _activeNothingLutSlot.value = targetSlot
            cameraController.liveGlProcessor.setActiveLutAtlasSlot(targetSlot, _nothingLutIntensity.value)
            _uiState.update { it.copy(statusBanner = "Imported .cube LUT: $cleanTitle") }
        }
    }

    fun updateRetouch(transform: (RetouchConfig) -> RetouchConfig) {
        _uiState.update { it.copy(retouch = transform(it.retouch)) }
    }

    fun resetRetouch() {
        _uiState.update { it.copy(retouch = RetouchConfig()) }
    }

    fun selectEffect(kind: CameraEffectKind) {
        _uiState.update {
            it.copy(
                activeEffect = CameraEffectSpec(
                    id = kind.name.lowercase(),
                    kind = kind,
                    enabled = kind != CameraEffectKind.NONE,
                    intensity = if (it.activeEffect.kind == kind) it.activeEffect.intensity else 0.55f
                )
            )
        }
    }

    fun selectOpener(openerId: String?) {
        _uiState.update {
            val toggled = if (it.activeOpenerId == openerId) null else openerId
            val card = com.kimo.feature.camera.domain.model.BuiltInTitleCards.cards.firstOrNull { c -> c.id == toggled }
            it.copy(
                activeOpenerId = toggled,
                customOpenerTitle = card?.title.orEmpty(),
                customOpenerSubtitle = card?.subtitle.orEmpty(),
                customOpenerDurationSec = card?.durationSec,
                customOpenerTextColorHex = null,
                customOpenerAccentHex = null,
                customOpenerScale = 1.0f,
                showOpenerEditDrawer = false,
                statusBanner = if (toggled != null) "Tap opener text on screen to edit" else it.statusBanner
            )
        }
    }

    fun openOpenerEditDrawer(focusSubtitle: Boolean = false) {
        if (_uiState.value.activeOpener == null) return
        _uiState.update {
            it.copy(
                showOpenerEditDrawer = true,
                openerEditFocusSubtitle = focusSubtitle,
                activeTool = null,
                showSettingsSheet = false
            )
        }
    }

    fun dismissOpenerEditDrawer() {
        _uiState.update { it.copy(showOpenerEditDrawer = false) }
    }

    fun updateOpenerCustomization(title: String, subtitle: String, durationSec: Int) {
        _uiState.update {
            it.copy(
                customOpenerTitle = title,
                customOpenerSubtitle = subtitle,
                customOpenerDurationSec = durationSec.coerceIn(2, 6)
            )
        }
    }

    fun updateCustomOpenerStyle(
        textColorHex: Long? = null,
        accentHex: Long? = null,
        scale: Float? = null,
        clearOverrides: Boolean = false
    ) {
        _uiState.update { cur ->
            if (clearOverrides) {
                cur.copy(
                    customOpenerTextColorHex = null,
                    customOpenerAccentHex = null,
                    customOpenerScale = 1.0f
                )
            } else {
                cur.copy(
                    customOpenerTextColorHex = textColorHex ?: cur.customOpenerTextColorHex,
                    customOpenerAccentHex = accentHex ?: cur.customOpenerAccentHex,
                    customOpenerScale = scale?.coerceIn(0.75f, 1.45f) ?: cur.customOpenerScale
                )
            }
        }
    }

    fun setEffectIntensity(intensity: Float) {
        _uiState.update { it.copy(activeEffect = it.activeEffect.copy(intensity = intensity.coerceIn(0f, 1f))) }
    }

    fun resetEffect() {
        _uiState.update {
            it.copy(
                activeEffect = CameraEffectSpec(),
                activeOpenerId = null,
                customOpenerTitle = "",
                customOpenerSubtitle = "",
                customOpenerDurationSec = null,
                customOpenerTextColorHex = null,
                customOpenerAccentHex = null,
                customOpenerScale = 1.0f,
                showOpenerEditDrawer = false
            )
        }
    }

    // Green Screen
    fun updateGreenScreen(transform: (GreenScreenConfig) -> GreenScreenConfig) {
        _uiState.update { it.copy(greenScreen = transform(it.greenScreen)) }
    }

    fun updateGreenScreenSubjectTransform(scale: Float, offsetX: Float, offsetY: Float) {
        val clampedScale = scale.coerceIn(
            com.kimo.feature.camera.effects.GreenScreenTransformState.MIN_SCALE,
            com.kimo.feature.camera.effects.GreenScreenTransformState.MAX_SCALE
        )
        val clampedX = offsetX.coerceIn(
            -com.kimo.feature.camera.effects.GreenScreenTransformState.MAX_OFFSET,
            com.kimo.feature.camera.effects.GreenScreenTransformState.MAX_OFFSET
        )
        val clampedY = offsetY.coerceIn(
            -com.kimo.feature.camera.effects.GreenScreenTransformState.MAX_OFFSET,
            com.kimo.feature.camera.effects.GreenScreenTransformState.MAX_OFFSET
        )
        cameraController.liveGlProcessor.updateGreenScreenSubjectTransform(clampedScale, clampedX, clampedY)
        _uiState.update {
            it.copy(
                greenScreen = it.greenScreen.copy(
                    subjectScale = clampedScale,
                    subjectOffsetX = clampedX,
                    subjectOffsetY = clampedY
                )
            )
        }
    }

    fun resetGreenScreenSubjectTransform() {
        updateGreenScreenSubjectTransform(1f, 0f, 0f)
    }

    fun setGreenScreenColor(color: GreenScreenKeyColor) {
        _uiState.update {
            it.copy(greenScreen = it.greenScreen.copy(keyColor = color, customKeyColorHex = null, enabled = true))
        }
    }

    fun setGreenScreenCustomKeyColor(argbHex: Long) {
        val matchedPreset = GreenScreenKeyColor.entries.firstOrNull {
            (it.swatchHex and 0x00FFFFFFL) == (argbHex and 0x00FFFFFFL)
        }
        _uiState.update {
            it.copy(
                greenScreen = it.greenScreen.copy(
                    keyColor = matchedPreset ?: it.greenScreen.keyColor,
                    customKeyColorHex = if (matchedPreset != null) null else (argbHex or 0xFF000000L),
                    useOfflinePersonSegmentation = false,
                    enabled = true
                )
            )
        }
    }

    fun setGreenScreenSolidBackdropColor(argbHex: Long?) {
        _uiState.update {
            it.copy(
                greenScreen = it.greenScreen.copy(
                    enabled = true,
                    customBackdropColorHex = argbHex?.let { hex -> hex or 0xFF000000L },
                    backgroundUri = null,
                    backgroundLocalPath = null,
                    backgroundIsVideo = false,
                    backgroundLabel = if (argbHex != null) "Solid Color" else "Studio Backdrop"
                )
            )
        }
    }

    fun selectGreenScreenBackdrop(backdropId: String, label: String) {
        _uiState.update {
            it.copy(
                greenScreen = it.greenScreen.copy(
                    enabled = true,
                    backdropPresetId = backdropId,
                    customBackdropColorHex = null,
                    backgroundUri = null,
                    backgroundLocalPath = null,
                    backgroundIsVideo = false,
                    backgroundLabel = label
                )
            )
        }
    }

    fun attachGreenScreenBackgroundUri(uri: Uri, isVideo: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val ext = if (isVideo) "mp4" else "jpg"
            val target = File(recordingProcessor.recordingsDirectory(), "gs_bg_${System.currentTimeMillis()}.$ext")
            val ok = runCatching {
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(target).use { out -> input.copyTo(out) }
                }
                target.exists() && target.length() > 0L
            }.getOrDefault(false)
            if (ok) {
                _uiState.update {
                    it.copy(
                        greenScreen = it.greenScreen.copy(
                            enabled = true,
                            customBackdropColorHex = null,
                            backgroundUri = uri.toString(),
                            backgroundLocalPath = target.absolutePath,
                            backgroundIsVideo = isVideo,
                            backgroundLabel = if (isVideo) "Custom Video BG" else "Custom Image BG"
                        )
                    )
                }
            }
        }
    }

    // Music (Openverse + Internet Archive + Offline CC0)
    fun refreshOpenSourceMusic(
        query: String = _uiState.value.musicSearchQuery,
        mood: MusicMoodFilter = _uiState.value.musicMood,
        source: MusicSourceFilter = _uiState.value.musicSource
    ) {
        _musicMoodFilter.value = mood
        _musicSourceFilter.value = source
        _isLoadingMusicCatalog.value = true
        _uiState.update {
            it.copy(
                musicSearchQuery = query,
                musicMood = mood,
                musicSource = source,
                isLoadingMusicCatalog = true
            )
        }
        musicSearchJob?.cancel()
        musicSearchJob = viewModelScope.launch {
            val tracks = runCatching {
                openSourceMusicRepository.searchCatalog(query = query, mood = mood, source = source)
            }.getOrDefault(emptyList())
            _musicCatalogTracks.value = tracks
            _isLoadingMusicCatalog.value = false
            _uiState.update {
                it.copy(
                    musicCatalogTracks = tracks,
                    isLoadingMusicCatalog = false
                )
            }
        }
    }

    fun selectOpenSourceMusicTrack(track: StudioMusicTrack) {
        viewModelScope.launch {
            _downloadingMusicTrackId.value = track.id
            _uiState.update { it.copy(downloadingMusicTrackId = track.id) }
            val file = openSourceMusicRepository.ensureLocalFile(track)
            _downloadingMusicTrackId.value = null
            if (file != null && file.exists()) {
                val durMs = track.durationMs.coerceAtLeast(1_000L)
                _uiState.update {
                    it.copy(
                        downloadingMusicTrackId = null,
                        music = it.music.copy(
                            enabled = true,
                            trackId = track.id,
                            title = track.title,
                            localPath = file.absolutePath,
                            durationMs = durMs,
                            trimStartMs = 0L,
                            trimEndMs = durMs
                        ),
                        statusBanner = "Track ready: ${track.title.take(24)}"
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        downloadingMusicTrackId = null,
                        errorBanner = "Could not load track"
                    )
                }
            }
        }
    }

    fun selectLocalSoundLibraryItem(item: SoundLibraryItem) {
        viewModelScope.launch(Dispatchers.IO) {
            val ready = SoundLibraryCatalog.ensureSoundFileReady(appContext, item)
            val durMs = ready.durationMs.coerceAtLeast(1_000L)
            _uiState.update {
                it.copy(
                    music = it.music.copy(
                        enabled = true,
                        trackId = ready.id,
                        title = ready.name,
                        localPath = ready.localPath,
                        durationMs = durMs,
                        trimStartMs = 0L,
                        trimEndMs = durMs
                    )
                )
            }
        }
    }

    fun importMusicUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val target = File(recordingProcessor.recordingsDirectory(), "cam_music_${System.currentTimeMillis()}.m4a")
            val ok = runCatching {
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(target).use { out -> input.copyTo(out) }
                }
                target.exists() && target.length() > 0L
            }.getOrDefault(false)
            if (ok) {
                val label = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "Imported Audio"
                _uiState.update {
                    it.copy(
                        music = it.music.copy(
                            enabled = true,
                            trackId = "imp_${System.currentTimeMillis()}",
                            title = label,
                            localPath = target.absolutePath,
                            sourceUri = uri.toString(),
                            durationMs = 30_000L,
                            trimStartMs = 0L,
                            trimEndMs = 30_000L
                        )
                    )
                }
            }
        }
    }

    fun updateMusic(transform: (CameraMusicConfig) -> CameraMusicConfig) {
        _uiState.update { it.copy(music = transform(it.music)) }
    }

    fun toggleMusicPreview() {
        val m = _uiState.value.music
        if (isPreviewingMusicOnly) {
            stopMusicPlayback()
            return
        }
        val path = m.localPath ?: return
        if (!File(path).exists()) return
        isPreviewingMusicOnly = true
        _uiState.update { it.copy(isMusicPreviewPlaying = true) }
        startMusicPlayback(path, m)
    }

    fun previewCatalogTrack(track: StudioMusicTrack) {
        val currentMusic = _uiState.value.music
        if (currentMusic.trackId == track.id && isPreviewingMusicOnly) {
            stopMusicPlayback()
            return
        }
        viewModelScope.launch {
            _downloadingMusicTrackId.value = track.id
            _uiState.update { it.copy(downloadingMusicTrackId = track.id) }
            val file = openSourceMusicRepository.ensureLocalFile(track)
            _downloadingMusicTrackId.value = null
            if (file != null && file.exists()) {
                val durMs = track.durationMs.coerceAtLeast(1_000L)
                val updatedMusic = _uiState.value.music.copy(
                    enabled = true,
                    trackId = track.id,
                    title = track.title,
                    localPath = file.absolutePath,
                    durationMs = durMs,
                    trimStartMs = 0L,
                    trimEndMs = durMs
                )
                isPreviewingMusicOnly = true
                _uiState.update {
                    it.copy(
                        downloadingMusicTrackId = null,
                        music = updatedMusic,
                        isMusicPreviewPlaying = true
                    )
                }
                startMusicPlayback(file.absolutePath, updatedMusic)
            } else {
                _uiState.update { it.copy(downloadingMusicTrackId = null, errorBanner = "Could not preview track") }
            }
        }
    }

    private fun startMusicPlayback(path: String, config: CameraMusicConfig) {
        val wasPreviewing = isPreviewingMusicOnly
        stopMusicPlayback()
        isPreviewingMusicOnly = wasPreviewing
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(path)
                isLooping = config.loop
                val v = config.volume.coerceIn(0f, 1f)
                setVolume(v, v)
                setOnPreparedListener { player ->
                    if (config.trimStartMs > 0L) {
                        runCatching { player.seekTo(config.trimStartMs.toInt()) }
                    }
                    player.start()
                    _uiState.update { it.copy(isMusicPreviewPlaying = true) }
                }
                setOnCompletionListener {
                    if (!config.loop) {
                        isPreviewingMusicOnly = false
                        _uiState.update { it.copy(isMusicPreviewPlaying = false) }
                    }
                }
                setOnErrorListener { _, _, _ ->
                    isPreviewingMusicOnly = false
                    _uiState.update { it.copy(isMusicPreviewPlaying = false) }
                    true
                }
                prepareAsync()
            }
            musicPlayer = mp
        }
    }

    private fun pauseMusicPlayback() {
        runCatching { if (musicPlayer?.isPlaying == true) musicPlayer?.pause() }
    }

    private fun resumeMusicPlayback() {
        runCatching { musicPlayer?.start() }
    }

    fun stopMusicPlayback() {
        isPreviewingMusicOnly = false
        _uiState.update { it.copy(isMusicPreviewPlaying = false) }
        runCatching {
            musicPlayer?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        musicPlayer = null
    }

    // Teleprompter Studio
    fun updateTeleprompterPreview(transform: (TeleprompterConfig) -> TeleprompterConfig) {
        _uiState.update { it.copy(teleprompter = transform(it.teleprompter)) }
    }

    fun updateTeleprompter(transform: (TeleprompterConfig) -> TeleprompterConfig) {
        val updated = transform(_uiState.value.teleprompter)
        _uiState.update { it.copy(teleprompter = updated) }
        viewModelScope.launch { repository.saveTeleprompter(updated) }
    }

    fun setTeleprompterScrolling(scrolling: Boolean) {
        _uiState.update { it.copy(teleprompterScrolling = scrolling) }
    }

    fun resetTeleprompterScroll() {
        _uiState.update {
            it.copy(
                teleprompterScrolling = false,
                teleprompterScrollResetNonce = it.teleprompterScrollResetNonce + 1
            )
        }
    }

    fun selectScript(scriptId: String) {
        _uiState.update { it.copy(activeScriptId = scriptId) }
        viewModelScope.launch { repository.saveLastActiveScriptId(scriptId) }
    }

    fun saveScript(title: String, body: String, category: String, scriptId: String? = null) {
        viewModelScope.launch {
            val saved = repository.upsertScript(
                TeleprompterScript(
                    id = scriptId.orEmpty(),
                    title = title,
                    body = body,
                    category = category
                )
            )
            _uiState.update { it.copy(activeScriptId = saved.id, statusBanner = "Script saved") }
            repository.saveLastActiveScriptId(saved.id)
        }
    }

    fun deleteScript(scriptId: String) {
        viewModelScope.launch { repository.deleteScript(scriptId) }
    }

    fun importScriptFromUri(uri: Uri) {
        viewModelScope.launch {
            val imported = repository.importScriptFromTextUri(uri)
            if (imported != null) {
                _uiState.update {
                    it.copy(
                        activeScriptId = imported.id,
                        teleprompter = it.teleprompter.copy(visible = true),
                        statusBanner = "Imported \"${imported.title}\""
                    )
                }
            } else {
                _uiState.update { it.copy(errorBanner = "Could not read text file.") }
            }
        }
    }

    fun setVoiceFollowingListening(listening: Boolean) {
        _uiState.update { it.copy(voiceFollowingListening = listening) }
    }

    // Recording Lifecycle (with Timer Countdown, Storage Check, Teleprompter Sync, Music Sync)
    fun onRecordButtonTapped(onTickHaptic: () -> Unit) {
        val state = _uiState.value
        when (state.recordingPhase) {
            RecordingPhase.COUNTDOWN -> cancelCountdown()
            RecordingPhase.RECORDING, RecordingPhase.PAUSED -> stopRecording()
            RecordingPhase.PROCESSING -> Unit
            RecordingPhase.IDLE -> {
                if (!state.cameraPermissionGranted) {
                    _uiState.update { it.copy(errorBanner = "Camera permission is required to record.") }
                    return
                }
                refreshPermissionsAndHardware()
                if (!CameraPermissionManager.hasEnoughStorageForRecording(
                        recordingProcessor.recordingsDirectory(),
                        state.estimatedRecordingMb
                    )
                ) {
                    _uiState.update {
                        it.copy(
                            isLowStorage = true,
                            errorBanner = "Low storage (${state.availableStorageMb} MB free). Free space before recording."
                        )
                    }
                    return
                }
                val timerSec = state.effectiveTimerSeconds
                val isStillMode = state.captureMode.isStillCaptureMode
                if (timerSec > 0) {
                    startCountdownThenCapture(timerSec, onTickHaptic)
                } else if (isStillMode) {
                    capturePhoto()
                } else {
                    beginHardwareRecording()
                }
            }
        }
    }

    private fun startCountdownThenCapture(seconds: Int, onTickHaptic: () -> Unit) {
        countdownJob?.cancel()
        _uiState.update { it.copy(recordingPhase = RecordingPhase.COUNTDOWN, countdownRemainingSec = seconds) }
        countdownJob = viewModelScope.launch {
            for (rem in seconds downTo 1) {
                _uiState.update { it.copy(countdownRemainingSec = rem) }
                if (_uiState.value.timerHapticTickEnabled) onTickHaptic()
                if (_uiState.value.timerAudioTickEnabled) playCountdownBeep(isFinal = rem == 1)
                delay(1_000L)
            }
            _uiState.update { it.copy(countdownRemainingSec = 0, recordingPhase = RecordingPhase.IDLE) }
            val mode = _uiState.value.captureMode
            if (mode.isStillCaptureMode) {
                capturePhoto()
            } else {
                beginHardwareRecording()
            }
        }
    }

    fun cancelCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        _uiState.update { it.copy(recordingPhase = RecordingPhase.IDLE, countdownRemainingSec = 0) }
    }

    private fun playCountdownBeep(isFinal: Boolean) {
        soundEngine.playCountdownBeep(isFinal)
    }

    private fun capturePhoto() {
        val state = _uiState.value
        soundEngine.playShutterClick()
        val useFrontScreenFlash = state.lensFacing == CameraLensFacing.FRONT &&
            (state.flashMode == CameraFlashMode.ON || state.flashMode == CameraFlashMode.TORCH)
        _uiState.update {
            it.copy(
                screenFlashActive = if (useFrontScreenFlash) true else it.screenFlashActive,
                shutterFlashNonce = it.shutterFlashNonce + 1
            )
        }
        val photoFile = File(
            recordingProcessor.recordingsDirectory(),
            "photo_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg"
        )
        cameraController.capturePhoto(photoFile) { savedFile, err ->
            if (useFrontScreenFlash) {
                _uiState.update { it.copy(screenFlashActive = false) }
            }
            if (savedFile != null) {
                viewModelScope.launch(Dispatchers.IO) {
                    recordingProcessor.applyCameraLookToPhotoFile(
                        photoFile = savedFile,
                        captureMode = state.captureMode,
                        studioMode = state.studioPortraitMode,
                        studioBlurIntensity = state.studioBlurIntensity,
                        studioCutoutBackdropHex = state.studioCutoutBackdropHex,
                        studioStageWhiteBackdrop = state.studioStageWhiteBackdrop,
                        filter = state.activeFilter,
                        filterIntensity = state.filterIntensity,
                        retouch = state.retouch,
                        photographicStyle = state.photographicStyle,
                        liveGlProcessor = cameraController.liveGlProcessor
                    )
                    _uiState.update {
                        it.copy(
                            lastSavedThumbnailPath = savedFile.absolutePath,
                            lastSavedGalleryIsVideo = false,
                            statusBanner = if (state.quality.saveToGalleryCopy) "Saving photo to Gallery…" else "Photo saved"
                        )
                    }
                    if (state.quality.saveToGalleryCopy) {
                        val savedUri = recordingProcessor.savePhotoToNativeGallery(savedFile)
                        _uiState.update {
                            it.copy(
                                lastSavedGalleryUri = savedUri ?: it.lastSavedGalleryUri,
                                lastSavedGalleryIsVideo = false,
                                statusBanner = if (savedUri != null) "Photo saved to Gallery" else "Photo saved to Studio"
                            )
                        }
                    }
                }
            } else {
                _uiState.update { it.copy(errorBanner = err ?: "Photo capture failed.") }
            }
        }
    }

    private fun beginHardwareRecording() {
        val state = _uiState.value
        val outputFile = recordingProcessor.createNewRawRecordingFile()
        val enableAudio = state.quality.recordAudio &&
            state.audioPermissionGranted &&
            state.micAvailable &&
            !(state.music.enabled && state.music.mixMode == CameraAudioMixMode.MUSIC_ONLY)

        val useFrontScreenFlash = state.lensFacing == CameraLensFacing.FRONT &&
            (state.flashMode == CameraFlashMode.ON || state.flashMode == CameraFlashMode.TORCH)

        val maxMs = if (state.quality.maxDurationSeconds <= 0) 0L else state.quality.maxDurationSeconds * 1000L

        activeHorizonRollTrack.clear()
        if (state.quality.horizontalLockEnabled) {
            activeHorizonRollTrack.recordSample(0L, latestRollDegrees)
        }

        cameraController.startRecording(
            outputFile = outputFile,
            withAudio = enableAudio,
            maxDurationMs = maxMs,
            onStarted = {
                soundEngine.playRecordStart()
                _recordingStartedNonce.update { it + 1 }
                if (_uiState.value.quality.horizontalLockEnabled) {
                    activeHorizonRollTrack.recordSample(0L, latestRollDegrees)
                }
                _uiState.update {
                    it.copy(
                        recordingPhase = RecordingPhase.RECORDING,
                        recordingDurationMs = 0L,
                        screenFlashActive = useFrontScreenFlash,
                        activeTool = null,
                        errorBanner = null,
                        teleprompterScrolling = if (it.teleprompter.visible && it.teleprompter.autoScrollDuringRecording) {
                            true
                        } else it.teleprompterScrolling
                    )
                }
                val music = _uiState.value.music
                if (music.enabled && !music.localPath.isNullOrBlank()) {
                    startMusicPlayback(music.localPath, music)
                }
            },
            onDurationTick = { ms ->
                if (_uiState.value.quality.horizontalLockEnabled) {
                    activeHorizonRollTrack.recordSample(ms, latestRollDegrees)
                }
                val now = android.os.SystemClock.uptimeMillis()
                if (now - lastThermalStorageSampleMs >= 2000L) {
                    lastThermalStorageSampleMs = now
                    val storage = CameraPermissionManager.queryStorageStatus(recordingProcessor.recordingsDirectory())
                    val thermalBanner = readThermalWarningBanner()
                    _uiState.update {
                        it.copy(
                            recordingDurationMs = ms,
                            availableStorageMb = storage.availableMb,
                            isLowStorage = storage.isLowStorage,
                            thermalWarningBanner = thermalBanner
                        )
                    }
                } else {
                    _uiState.update { it.copy(recordingDurationMs = ms) }
                }
            },
            onPaused = {
                _uiState.update {
                    it.copy(
                        recordingPhase = RecordingPhase.PAUSED,
                        teleprompterScrolling = false
                    )
                }
                pauseMusicPlayback()
            },
            onResumed = {
                _uiState.update {
                    it.copy(
                        recordingPhase = RecordingPhase.RECORDING,
                        teleprompterScrolling = if (it.teleprompter.visible && it.teleprompter.autoScrollDuringRecording) {
                            true
                        } else it.teleprompterScrolling
                    )
                }
                resumeMusicPlayback()
            },
            onFinalized = { file, err ->
                stopMusicPlayback()
                _uiState.update {
                    it.copy(
                        screenFlashActive = false,
                        teleprompterScrolling = false
                    )
                }
                if (file == null) {
                    _uiState.update {
                        it.copy(
                            recordingPhase = RecordingPhase.IDLE,
                            recordingDurationMs = 0L,
                            errorBanner = err ?: "Recording failed."
                        )
                    }
                    return@startRecording
                }
                finalizeRecordedFile(file)
            }
        )
    }

    fun togglePauseResumeRecording() {
        when (_uiState.value.recordingPhase) {
            RecordingPhase.RECORDING -> cameraController.pauseRecording()
            RecordingPhase.PAUSED -> cameraController.resumeRecording()
            else -> Unit
        }
    }

    fun stopRecording() {
        soundEngine.playRecordStop()
        cameraController.stopRecording()
    }

    private fun finalizeRecordedFile(rawFile: File) {
        val snapshot = _uiState.value
        val capturedHorizonTrack = if (snapshot.quality.horizontalLockEnabled) {
            activeHorizonRollTrack.snapshot()
        } else null
        _uiState.update { it.copy(recordingPhase = RecordingPhase.PROCESSING) }
        val effectiveBakeSpeed = when (snapshot.captureMode) {
            CameraCaptureMode.SLOW_MO -> if (snapshot.slowMoTargetFps >= 120) CameraSpeedMode.SLOW_0_25X else CameraSpeedMode.SLOW_0_5X
            CameraCaptureMode.VIDEO -> snapshot.speedMode
            CameraCaptureMode.ACTION, CameraCaptureMode.PHOTO, CameraCaptureMode.PORTRAIT -> CameraSpeedMode.NORMAL_1X
        }
        viewModelScope.launch {
            val take = runCatching {
                recordingProcessor.finalizeRecordingTake(
                    rawFile = rawFile,
                    lensFacing = snapshot.lensFacing,
                    quality = snapshot.quality,
                    speedMode = effectiveBakeSpeed,
                    filter = snapshot.activeFilter,
                    filterIntensity = snapshot.filterIntensity,
                    retouch = snapshot.retouch,
                    effect = snapshot.activeEffect,
                    greenScreen = snapshot.greenScreen,
                    music = snapshot.music,
                    horizonRollTrack = capturedHorizonTrack,
                    alreadyGpuBaked = cameraController.isVideoCaptureGlEffectActive
                )
            }.getOrNull()

            if (take != null) {
                repository.saveRecording(take)
                _uiState.update { cur ->
                    val gallerySuffix = if (take.galleryUri != null) " • Saved to Gallery" else ""
                    cur.copy(
                        recordingPhase = RecordingPhase.IDLE,
                        recordingDurationMs = 0L,
                        sessionTakes = cur.sessionTakes + take,
                        lastSavedGalleryUri = take.galleryUri ?: cur.lastSavedGalleryUri,
                        lastSavedGalleryIsVideo = true,
                        lastSavedThumbnailPath = take.thumbnailPath ?: cur.lastSavedThumbnailPath,
                        statusBanner = "Clip ${cur.sessionTakes.size + 1} saved (${take.durationMs / 1000}s)$gallerySuffix"
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        recordingPhase = RecordingPhase.IDLE,
                        recordingDurationMs = 0L,
                        errorBanner = "Could not finalize recorded clip."
                    )
                }
            }
            refreshPermissionsAndHardware()
        }
    }

    // Multi-take Review, Delete, Reorder, Retake, Bridge to Full Editor
    fun deleteSessionTake(takeId: String) {
        val take = _uiState.value.sessionTakes.firstOrNull { it.id == takeId } ?: return
        _uiState.update { cur -> cur.copy(sessionTakes = cur.sessionTakes.filterNot { it.id == takeId }) }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { File(take.filePath).delete() }
            take.thumbnailPath?.let { runCatching { File(it).delete() } }
            repository.deleteRecording(takeId)
        }
    }

    fun retakeLastClip() {
        val last = _uiState.value.sessionTakes.lastOrNull() ?: return
        deleteSessionTake(last.id)
        _uiState.update { it.copy(showClipReviewSheet = false, statusBanner = "Last take discarded. Ready to retake.") }
    }

    fun reorderSessionTake(fromIndex: Int, toIndex: Int) {
        _uiState.update { cur ->
            if (fromIndex !in cur.sessionTakes.indices || toIndex !in cur.sessionTakes.indices) return@update cur
            val mutable = cur.sessionTakes.toMutableList()
            val moved = mutable.removeAt(fromIndex)
            mutable.add(toIndex, moved)
            cur.copy(sessionTakes = mutable)
        }
    }

    fun trimSessionTake(takeId: String, trimStartMs: Long, trimEndMs: Long) {
        _uiState.update { cur ->
            cur.copy(
                sessionTakes = cur.sessionTakes.map { take ->
                    if (take.id != takeId) {
                        take
                    } else {
                        val maxDur = take.durationMs.coerceAtLeast(250L)
                        val clampedStart = trimStartMs.coerceIn(0L, (maxDur - 250L).coerceAtLeast(0L))
                        val clampedEnd = trimEndMs.coerceIn((clampedStart + 250L).coerceAtMost(maxDur), maxDur)
                        take.copy(trimStartMs = clampedStart, trimEndMs = clampedEnd)
                    }
                }
            )
        }
    }

    fun openTakesInFullEditor(onProjectReady: (EditorProject) -> Unit) {
        val takes = _uiState.value.sessionTakes
        if (takes.isEmpty()) return
        val state = _uiState.value
        _uiState.update { it.copy(recordingPhase = RecordingPhase.PROCESSING, showClipReviewSheet = false) }
        viewModelScope.launch {
            val project = recordingProcessor.buildEditorProjectFromTakes(
                projectName = state.activeScript?.title?.takeIf { it.isNotBlank() } ?: "Studio Recording",
                takes = takes,
                aspectRatio = state.quality.aspectRatio,
                resolution = state.quality.resolution,
                fps = state.quality.fps,
                notes = state.activeScript?.body.orEmpty(),
                activeOpener = state.activeOpener
            )
            _uiState.update { it.copy(recordingPhase = RecordingPhase.IDLE) }
            withContext(Dispatchers.Main) {
                onProjectReady(project)
            }
        }
    }

    // Storyboard
    fun addStoryboardScene(title: String, notes: String, scriptText: String, instructions: String, durationSec: Int) {
        viewModelScope.launch {
            val idx = _uiState.value.storyboardScenes.size
            repository.upsertStoryboardScene(
                StoryboardScene(
                    id = "sb_${UUID.randomUUID().toString().take(8)}",
                    orderIndex = idx,
                    title = title,
                    notes = notes,
                    scriptText = scriptText,
                    recordingInstructions = instructions,
                    targetDurationSec = durationSec
                )
            )
        }
    }

    fun toggleStoryboardSceneComplete(scene: StoryboardScene) {
        viewModelScope.launch {
            repository.upsertStoryboardScene(scene.copy(isCompleted = !scene.isCompleted))
        }
    }

    fun moveStoryboardScene(fromIndex: Int, toIndex: Int) {
        val list = _uiState.value.storyboardScenes.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices) return
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        viewModelScope.launch { repository.reorderStoryboardScenes(list) }
    }

    fun deleteStoryboardScene(id: String) {
        viewModelScope.launch { repository.deleteStoryboardScene(id) }
    }

    fun loadSceneIntoTeleprompter(scene: StoryboardScene) {
        viewModelScope.launch {
            val saved = repository.upsertScript(
                TeleprompterScript(
                    id = "scr_sb_${scene.id}",
                    title = scene.title,
                    body = scene.scriptText.ifBlank { scene.notes.ifBlank { scene.recordingInstructions } },
                    category = "Storyboard"
                )
            )
            _uiState.update {
                it.copy(
                    activeScriptId = saved.id,
                    teleprompter = it.teleprompter.copy(visible = true, isExpanded = true),
                    showStoryboardSheet = false
                )
            }
        }
    }

    fun openScriptInTeleprompter(scriptId: String) {
        _uiState.update {
            it.copy(
                activeScriptId = scriptId,
                teleprompter = it.teleprompter.copy(visible = true, isExpanded = true)
            )
        }
        viewModelScope.launch { repository.saveLastActiveScriptId(scriptId) }
    }

    fun applyRecordingPreset(
        resolution: CameraResolution,
        fps: Int,
        speed: CameraSpeedMode,
        filterId: String,
        label: String
    ) {
        val state = _uiState.value
        val nextQuality = state.quality.copy(
            resolution = if (resolution in state.capabilities.supportedResolutions) resolution else state.quality.resolution,
            fps = if (fps in state.capabilities.supportedFps) fps else 30
        )
        _uiState.update {
            it.copy(
                quality = nextQuality,
                speedMode = speed,
                activeFilterId = filterId,
                statusBanner = "Preset applied: $label"
            )
        }
        viewModelScope.launch { repository.saveQuality(nextQuality) }
    }

    fun loadStoryboardTemplate(templateTitle: String, sceneSpecs: List<Triple<String, String, Int>>) {
        viewModelScope.launch {
            val baseOrder = _uiState.value.storyboardScenes.size
            val created = sceneSpecs.mapIndexed { idx, (title, script, durationSec) ->
                repository.upsertStoryboardScene(
                    StoryboardScene(
                        id = "sb_${UUID.randomUUID().toString().take(8)}",
                        orderIndex = baseOrder + idx,
                        title = title,
                        notes = templateTitle,
                        scriptText = script,
                        recordingInstructions = "Hold steady & speak clearly",
                        targetDurationSec = durationSec
                    )
                )
            }
            created.firstOrNull()?.let { firstScene ->
                loadSceneIntoTeleprompter(firstScene)
            }
            _uiState.update {
                it.copy(statusBanner = "Storyboard \"$templateTitle\" loaded (${created.size} scenes)")
            }
        }
    }

    fun openSavedTakeInEditor(take: RecordedTake, onProjectReady: (EditorProject) -> Unit) {
        viewModelScope.launch {
            val project = recordingProcessor.buildEditorProjectFromTakes(
                projectName = "Take ${take.id.takeLast(4)}",
                takes = listOf(take),
                aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
                resolution = if (take.height >= 2160) CameraResolution.UHD_4K else CameraResolution.FHD_1080P,
                fps = take.fps,
                notes = ""
            )
            withContext(Dispatchers.Main) {
                onProjectReady(project)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        countdownJob?.cancel()
        zoomAnimJob?.cancel()
        musicSearchJob?.cancel()
        stopMusicPlayback()
        soundEngine.release()
        cameraController.shutdown()
    }

    companion object {
        fun factory(container: KimoContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return CameraViewModel(
                        appContext = container.appContext,
                        repository = container.cameraStudioRepository,
                        recordingProcessor = container.cameraRecordingProcessor,
                        openSourceMusicRepository = container.openSourceMusicRepository,
                        isSegmentationModelInstalled = {
                            container.mediaPipeNeuralVisionRuntime.hasAnyInstalledVisionModel()
                        }
                    ) as T
                }
            }
    }
}
