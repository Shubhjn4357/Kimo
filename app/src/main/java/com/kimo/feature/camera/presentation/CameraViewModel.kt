package com.kimo.feature.camera.presentation

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaPlayer
import android.net.Uri
import android.os.BatteryManager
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
import com.kimo.feature.camera.data.audio.LiveAudioLevelMonitor
import com.kimo.feature.camera.data.camera.CameraXController
import com.kimo.feature.camera.data.recording.CameraRecordingProcessor
import com.kimo.feature.camera.data.repository.CameraStudioRepository
import com.kimo.feature.camera.domain.model.AnamorphicDeSqueeze
import com.kimo.feature.camera.domain.model.CameraAudioMixMode
import com.kimo.feature.camera.domain.model.CameraCapabilities
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraColorMode
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraEffectSpec
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CameraFlashMode
import com.kimo.feature.camera.domain.model.CameraFrameCatalog
import com.kimo.feature.camera.domain.model.CameraFrameCustomization
import com.kimo.feature.camera.domain.model.CameraFrameStyleId
import com.kimo.feature.camera.domain.model.CameraLensFacing
import com.kimo.feature.camera.domain.model.CameraMicSource
import com.kimo.feature.camera.domain.model.CameraMusicConfig
import com.kimo.feature.camera.domain.model.CameraQualityConfig
import com.kimo.feature.camera.domain.model.CameraResolution
import com.kimo.feature.camera.domain.model.CameraSpeedMode
import com.kimo.feature.camera.domain.model.CameraTool
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.CinemaFrameGuide
import com.kimo.feature.camera.domain.model.CineMistStrength
import com.kimo.feature.camera.domain.model.DualCameraMode
import com.kimo.feature.camera.domain.model.FocusTapIndicator
import com.kimo.feature.camera.domain.model.GreenScreenConfig
import com.kimo.feature.camera.domain.model.GreenScreenKeyColor
import com.kimo.feature.camera.domain.model.IntervalometerMode
import com.kimo.feature.camera.domain.model.ManualProConfig
import com.kimo.feature.camera.domain.model.MicGainPreset
import com.kimo.feature.camera.domain.model.MultiPanelLayoutStyle
import com.kimo.feature.camera.domain.model.PanelSlotTransform
import com.kimo.feature.camera.domain.model.PhotographicStylePadConfig
import com.kimo.feature.camera.domain.model.ProControlParameter
import com.kimo.feature.camera.domain.model.ProPresetSlot
import com.kimo.feature.camera.domain.model.RackFocusSpeed
import com.kimo.feature.camera.domain.model.RecordedTake
import com.kimo.feature.camera.domain.model.RecordingPhase
import com.kimo.feature.camera.domain.model.RetouchConfig
import com.kimo.feature.camera.domain.model.SavedFramePreset
import com.kimo.feature.camera.domain.model.SavedProPreset
import com.kimo.feature.camera.domain.model.StoryboardScene
import com.kimo.feature.camera.domain.model.StudioPortraitMode
import com.kimo.feature.camera.domain.model.TeleprompterConfig
import com.kimo.feature.camera.domain.model.TeleprompterScript
import com.kimo.feature.camera.domain.model.TimerCountdownMode
import com.kimo.feature.camera.domain.model.CameraGuardrailSuggestion
import com.kimo.feature.camera.domain.model.evaluateThermalBatteryGuardrail
import com.kimo.feature.camera.permissions.CameraPermissionManager
import com.kimo.feature.camera.sensors.HorizonRollTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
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
    private val soundEngine by lazy { CameraSoundEngine() }
    private val audioLevelMonitor by lazy { LiveAudioLevelMonitor(appContext) }
    private val locationProvider by lazy { com.kimo.feature.camera.sensors.CameraLocationProvider(appContext) }
    private var stampClockJob: Job? = null
    private var audioMonitorCollectorStarted = false
    private var locationCollectorStarted = false

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private val _frozenPanelBitmaps = MutableStateFlow<Map<Int, android.graphics.Bitmap>>(emptyMap())
    val frozenPanelBitmaps: StateFlow<Map<Int, android.graphics.Bitmap>> = _frozenPanelBitmaps.asStateFlow()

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

    data class LiveAudioTelemetry(
        val levelDb: Float = -60f,
        val peakHoldDb: Float = -60f,
        val isClipping: Boolean = false
    )

    private val _deviceTiltDegrees = MutableStateFlow(0f)
    val deviceTiltDegrees: StateFlow<Float> = _deviceTiltDegrees.asStateFlow()

    private val _liveAudioTelemetry = MutableStateFlow(LiveAudioTelemetry())
    val liveAudioTelemetry: StateFlow<LiveAudioTelemetry> = _liveAudioTelemetry.asStateFlow()

    private val _liveHistogramBins = MutableStateFlow<List<Float>>(emptyList())
    val liveHistogramBins: StateFlow<List<Float>> = _liveHistogramBins.asStateFlow()

    private val captureSettingsController = com.kimo.feature.camera.presentation.controller.CameraCaptureSettingsController()
    private val lookController = com.kimo.feature.camera.presentation.controller.CameraLookController(
        uiState = _uiState,
        glProcessorProvider = { cameraController.liveGlProcessor }
    )

    val nothingLutPresets: StateFlow<List<com.kimo.feature.camera.effects.NothingFilterPreset>>
        get() = lookController.nothingLutPresets

    val activeNothingLutSlot: StateFlow<Int>
        get() = lookController.activeNothingLutSlot

    val nothingLutIntensity: StateFlow<Float>
        get() = lookController.nothingLutIntensity

    private var countdownJob: Job? = null
    private var musicSearchJob: Job? = null
    private var zoomAnimJob: Job? = null
    private var rackFocusJob: Job? = null
    private var intervalometerJob: Job? = null
    private var musicPlayer: MediaPlayer? = null
    private var isPreviewingMusicOnly = false
    private var lastZoomTickStep = -1
    private var lastUserZoomDispatchMs = 0L
    private var lastThermalStorageSampleMs = 0L
    private val activeHorizonRollTrack = HorizonRollTrack(maxAbsRollDegreesLimit = 180f)
    @Volatile
    private var latestRollDegrees: Float = 0f
    @Volatile
    private var latestShakeOffsetX: Float = 0f
    @Volatile
    private var latestShakeOffsetY: Float = 0f
    @Volatile
    private var recordingStartElapsedMs: Long = 0L

    private var musicCatalogInitialized = false

    init {
        observePersistedData()
        viewModelScope.launch {
            cameraController.trackedFaces.collect { boxes ->
                _uiState.update { cur ->
                    if (cur.trackedTargets == boxes) cur else cur.copy(trackedTargets = boxes)
                }
            }
        }
    }

    private fun ensureLocationStampObserverStarted() {
        if (locationCollectorStarted) return
        locationCollectorStarted = true
        viewModelScope.launch {
            locationProvider.stampData.collect { data ->
                _uiState.update { cur ->
                    cur.copy(
                        locationPermissionGranted = data.locationPermissionGranted,
                        liveStampData = data
                    )
                }
            }
        }
    }

    fun syncLiveStampTelemetry(activeOnScreen: Boolean) {
        val state = _uiState.value
        val needsLiveTick = activeOnScreen &&
            (state.activeFrame.isActive || state.activeTool == CameraTool.FRAMES)
        if (needsLiveTick) {
            ensureLocationStampObserverStarted()
            locationProvider.startEnvironmentalSensors()
            if (stampClockJob?.isActive != true) {
                stampClockJob = viewModelScope.launch {
                    while (isActive) {
                        locationProvider.tickClockAndBattery()
                        delay(1000L)
                    }
                }
            }
            if (CameraPermissionManager.hasLocationPermission(appContext)) {
                locationProvider.startLocationUpdatesIfPermitted()
            }
        } else {
            stampClockJob?.cancel()
            stampClockJob = null
            if (locationCollectorStarted) {
                locationProvider.stopLocationUpdates()
                locationProvider.stopEnvironmentalSensors()
            }
        }
    }

    private fun ensureAudioMonitorObserverStarted() {
        if (audioMonitorCollectorStarted) return
        audioMonitorCollectorStarted = true
        viewModelScope.launch {
            audioLevelMonitor.reading.collect { reading ->
                val cur = _liveAudioTelemetry.value
                if (cur.levelDb != reading.levelDb ||
                    cur.peakHoldDb != reading.peakHoldDb ||
                    cur.isClipping != reading.isClipping
                ) {
                    _liveAudioTelemetry.value = LiveAudioTelemetry(
                        levelDb = reading.levelDb,
                        peakHoldDb = reading.peakHoldDb,
                        isClipping = reading.isClipping
                    )
                }
            }
        }
    }

    fun syncLiveAudioMeterLifecycle(activeOnScreen: Boolean) {
        val state = _uiState.value
        val shouldSampleIdleMic = activeOnScreen &&
            state.quality.audioMeterEnabled &&
            state.quality.recordAudio &&
            state.audioPermissionGranted &&
            state.micAvailable &&
            !state.isEffectiveStillCaptureMode &&
            state.recordingPhase == RecordingPhase.IDLE
        if (shouldSampleIdleMic) {
            ensureAudioMonitorObserverStarted()
            val useIsolation = state.quality.voiceIsolationEnabled || state.quality.micSource == CameraMicSource.VOICE_ISOLATION
            audioLevelMonitor.start(voiceIsolationEnabled = useIsolation)
        } else if (state.recordingPhase == RecordingPhase.IDLE && audioMonitorCollectorStarted) {
            audioLevelMonitor.stop()
        }
    }

    // ---- Dedicated PRO Mode Manual Controls, Histogram, Cinema Guides & Dual-Camera ----

    fun setProSubModeVideo(video: Boolean) {
        if (_uiState.value.recordingPhase != RecordingPhase.IDLE) return
        _uiState.update {
            it.copy(
                manualPro = it.manualPro.copy(proSubModeVideo = video),
                statusBanner = if (video) "Pro Video • Manual" else "Pro Photo • Manual"
            )
        }
    }

    fun selectProParameter(param: ProControlParameter) {
        _uiState.update { it.copy(manualPro = it.manualPro.copy(selectedParameter = param)) }
    }

    fun setManualIso(iso: Int?) {
        _uiState.update { it.copy(manualPro = it.manualPro.copy(iso = iso, activePresetSlot = null)) }
    }

    fun setManualShutterNs(shutterNs: Long?) {
        _uiState.update {
            it.copy(
                manualPro = it.manualPro.copy(
                    shutterSpeedNs = shutterNs,
                    shutterAngle180Locked = false,
                    activePresetSlot = null
                )
            )
        }
    }

    fun setManualFocusDiopters(diopters: Float?) {
        rackFocusJob?.cancel()
        _uiState.update {
            it.copy(
                manualPro = it.manualPro.copy(
                    focusDistanceDiopters = diopters,
                    rackFocusPulling = false,
                    activePresetSlot = null
                )
            )
        }
    }

    fun setManualWhiteBalanceKelvin(kelvin: Int?) {
        _uiState.update {
            it.copy(manualPro = it.manualPro.copy(whiteBalanceKelvin = kelvin, activePresetSlot = null))
        }
        cameraController.liveGlProcessor.updateManualWbKelvin(kelvin)
    }

    fun resetSelectedProParameterToAuto() {
        _uiState.update { cur ->
            val m = cur.manualPro
            val next = when (m.selectedParameter) {
                ProControlParameter.ISO -> m.copy(iso = null, activePresetSlot = null)
                ProControlParameter.SHUTTER -> m.copy(
                    shutterSpeedNs = null,
                    shutterAngle180Locked = false,
                    activePresetSlot = null
                )
                ProControlParameter.FOCUS -> {
                    rackFocusJob?.cancel()
                    m.copy(focusDistanceDiopters = null, rackFocusPulling = false, activePresetSlot = null)
                }
                ProControlParameter.WHITE_BALANCE -> {
                    cameraController.liveGlProcessor.updateManualWbKelvin(null)
                    m.copy(whiteBalanceKelvin = null, activePresetSlot = null)
                }
            }
            cur.copy(manualPro = next, statusBanner = "${m.selectedParameter.shortLabel} • Auto")
        }
    }

    fun toggleFocusPeaking() {
        _uiState.update { cur ->
            val next = !cur.manualPro.focusPeakingEnabled
            cur.copy(
                manualPro = cur.manualPro.copy(focusPeakingEnabled = next),
                statusBanner = if (next) "Focus Peaking • On" else "Focus Peaking • Off"
            )
        }
    }

    fun toggleZebraStripes() {
        _uiState.update { cur ->
            val next = !cur.manualPro.zebraStripesEnabled
            cur.copy(
                manualPro = cur.manualPro.copy(zebraStripesEnabled = next),
                statusBanner = if (next) "Highlight Zebras (>94%) • On" else "Highlight Zebras • Off"
            )
        }
    }

    fun toggleFalseColor() {
        _uiState.update { cur ->
            val next = !cur.manualPro.falseColorEnabled
            cur.copy(
                manualPro = cur.manualPro.copy(falseColorEnabled = next),
                statusBanner = if (next) "False Color IRE Map • On" else "False Color • Off"
            )
        }
    }

    fun cycleCineMist() {
        _uiState.update { cur ->
            val entries = CineMistStrength.entries
            val next = entries[(entries.indexOf(cur.manualPro.cineMistStrength) + 1) % entries.size]
            cur.copy(
                manualPro = cur.manualPro.copy(cineMistStrength = next, activePresetSlot = null),
                statusBanner = if (next == CineMistStrength.OFF) "Cine Mist • Off" else "Cine Mist ${next.label} Bloom"
            )
        }
    }

    fun toggleShutterAngle180Lock() {
        _uiState.update { cur ->
            val nextLocked = !cur.manualPro.shutterAngle180Locked
            val fps = cur.quality.fps.coerceAtLeast(24)
            val targetNs = ManualProConfig.computeShutterAngle180Ns(fps)
                .coerceIn(cur.capabilities.shutterRangeMinNs, cur.capabilities.shutterRangeMaxNs)
            val denom = (1_000_000_000.0 / targetNs.coerceAtLeast(1L)).toInt().coerceAtLeast(1)
            cur.copy(
                manualPro = cur.manualPro.copy(
                    shutterAngle180Locked = nextLocked,
                    shutterSpeedNs = if (nextLocked) targetNs else null,
                    activePresetSlot = null
                ),
                statusBanner = if (nextLocked) "180° Shutter Lock • 1/${denom}s (${fps}fps)" else "180° Shutter Lock • Off"
            )
        }
    }

    // ---- Custom Pro Preset Slots (C1 / C2 / C3) ----

    fun onProPresetTapped(slot: ProPresetSlot) {
        val existing = _uiState.value.savedProPresets[slot]
        if (existing != null) {
            recallProPreset(slot)
        } else {
            saveProPreset(slot)
        }
    }

    fun saveProPreset(slot: ProPresetSlot) {
        val s = _uiState.value
        val preset = SavedProPreset(
            slot = slot,
            label = slot.label,
            proSubModeVideo = s.manualPro.proSubModeVideo,
            iso = s.manualPro.iso,
            shutterSpeedNs = s.manualPro.shutterSpeedNs,
            shutterAngle180Locked = s.manualPro.shutterAngle180Locked,
            focusDistanceDiopters = s.manualPro.focusDistanceDiopters,
            whiteBalanceKelvin = s.manualPro.whiteBalanceKelvin,
            cineMistStrength = s.manualPro.cineMistStrength,
            anamorphicDeSqueeze = s.quality.anamorphicDeSqueeze,
            cinemaFrameGuide = s.quality.cinemaFrameGuide,
            activeFilterId = s.activeFilterId,
            filterIntensity = s.filterIntensity,
            styleTone = s.photographicStyle.tone,
            styleColor = s.photographicStyle.color,
            styleSkinProtect = s.photographicStyle.skinProtection
        )
        val updatedMap = s.savedProPresets + (slot to preset)
        _uiState.update {
            it.copy(
                savedProPresets = updatedMap,
                manualPro = it.manualPro.copy(activePresetSlot = slot),
                statusBanner = "Saved Pro Setup → ${slot.label}"
            )
        }
        viewModelScope.launch { repository.saveProPresets(updatedMap) }
    }

    fun recallProPreset(slot: ProPresetSlot) {
        val preset = _uiState.value.savedProPresets[slot] ?: return
        rackFocusJob?.cancel()
        val targetShutter = if (preset.shutterAngle180Locked) {
            val fps = _uiState.value.quality.fps.coerceAtLeast(24)
            ManualProConfig.computeShutterAngle180Ns(fps)
                .coerceIn(_uiState.value.capabilities.shutterRangeMinNs, _uiState.value.capabilities.shutterRangeMaxNs)
        } else {
            preset.shutterSpeedNs
        }
        val nextStyle = PhotographicStylePadConfig(
            tone = preset.styleTone,
            color = preset.styleColor,
            skinProtection = preset.styleSkinProtect
        )
        updateQuality {
            it.copy(
                anamorphicDeSqueeze = preset.anamorphicDeSqueeze,
                cinemaFrameGuide = preset.cinemaFrameGuide
            )
        }
        _uiState.update { cur ->
            cur.copy(
                activeFilterId = preset.activeFilterId,
                filterIntensity = preset.filterIntensity,
                photographicStyle = nextStyle,
                manualPro = cur.manualPro.copy(
                    proSubModeVideo = if (cur.recordingPhase == RecordingPhase.IDLE) preset.proSubModeVideo else cur.manualPro.proSubModeVideo,
                    iso = preset.iso,
                    shutterSpeedNs = targetShutter,
                    shutterAngle180Locked = preset.shutterAngle180Locked,
                    focusDistanceDiopters = preset.focusDistanceDiopters,
                    whiteBalanceKelvin = preset.whiteBalanceKelvin,
                    cineMistStrength = preset.cineMistStrength,
                    rackFocusPulling = false,
                    activePresetSlot = slot
                ),
                statusBanner = "Loaded Pro Preset ${slot.label}"
            )
        }
        cameraController.liveGlProcessor.updateStyleUniforms(nextStyle.tone, nextStyle.color, nextStyle.skinProtection)
        cameraController.liveGlProcessor.updateStylePalette(preset.filterIntensity)
        cameraController.liveGlProcessor.updateManualWbKelvin(preset.whiteBalanceKelvin)
    }

    // ---- Rack Focus Pull (A -> B Smooth Focus Transition) ----

    fun setRackFocusPointA() {
        val s = _uiState.value
        val maxD = s.capabilities.minFocusDistanceDiopters.coerceAtLeast(1f)
        val curD = (s.manualPro.focusDistanceDiopters ?: 0f).coerceIn(0f, maxD)
        _uiState.update {
            it.copy(
                manualPro = it.manualPro.copy(
                    focusDistanceDiopters = curD,
                    rackFocusPointA = curD,
                    rackFocusAtB = false
                ),
                statusBanner = "Rack Focus Point A • ${if (curD <= 0.1f) "∞" else String.format(java.util.Locale.US, "%.1fD", curD)}"
            )
        }
    }

    fun setRackFocusPointB() {
        val s = _uiState.value
        val maxD = s.capabilities.minFocusDistanceDiopters.coerceAtLeast(1f)
        val curD = (s.manualPro.focusDistanceDiopters ?: (maxD * 0.45f)).coerceIn(0f, maxD)
        _uiState.update {
            it.copy(
                manualPro = it.manualPro.copy(
                    focusDistanceDiopters = curD,
                    rackFocusPointB = curD,
                    rackFocusAtB = true
                ),
                statusBanner = "Rack Focus Point B • ${if (curD <= 0.1f) "∞" else String.format(java.util.Locale.US, "%.1fD", curD)}"
            )
        }
    }

    fun cycleRackFocusSpeed() {
        _uiState.update { cur ->
            val entries = RackFocusSpeed.entries
            val next = entries[(entries.indexOf(cur.manualPro.rackFocusSpeed) + 1) % entries.size]
            cur.copy(
                manualPro = cur.manualPro.copy(rackFocusSpeed = next),
                statusBanner = "Rack Focus Speed • ${next.label}"
            )
        }
    }

    fun triggerRackFocusPull() {
        val m = _uiState.value.manualPro
        val pointA = m.rackFocusPointA
        val pointB = m.rackFocusPointB
        if (pointA == null || pointB == null) {
            _uiState.update { it.copy(statusBanner = "Set Focus Point A and B first") }
            return
        }
        val pullToB = !m.rackFocusAtB
        val startD = m.focusDistanceDiopters ?: if (pullToB) pointA else pointB
        val endD = if (pullToB) pointB else pointA
        val durationMs = m.rackFocusSpeed.durationMs.coerceAtLeast(300L)

        rackFocusJob?.cancel()
        rackFocusJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    manualPro = it.manualPro.copy(rackFocusPulling = true),
                    statusBanner = if (pullToB) "Rack Focus A → B (${m.rackFocusSpeed.label})" else "Rack Focus B → A (${m.rackFocusSpeed.label})"
                )
            }
            val startTime = android.os.SystemClock.uptimeMillis()
            while (true) {
                val elapsed = android.os.SystemClock.uptimeMillis() - startTime
                val progress = (elapsed.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                val interpD = ManualProConfig.interpolateRackFocus(startD, endD, progress)
                _uiState.update {
                    it.copy(manualPro = it.manualPro.copy(focusDistanceDiopters = interpD))
                }
                if (progress >= 1f) break
                delay(16L)
            }
            _uiState.update {
                it.copy(
                    manualPro = it.manualPro.copy(
                        focusDistanceDiopters = endD,
                        rackFocusAtB = pullToB,
                        rackFocusPulling = false
                    )
                )
            }
        }
    }

    fun toggleExposureHistogram() {
        var enabledNow = false
        _uiState.update { cur ->
            val next = !cur.manualPro.histogramEnabled
            enabledNow = next
            cur.copy(
                manualPro = cur.manualPro.copy(histogramEnabled = next)
            )
        }
        if (!enabledNow) {
            _liveHistogramBins.value = emptyList()
        }
    }

    fun onHistogramUpdated(bins: List<Float>) {
        _liveHistogramBins.value = bins
    }

    fun cycleAnamorphicDeSqueeze() {
        val entries = AnamorphicDeSqueeze.entries
        val cur = _uiState.value.quality.anamorphicDeSqueeze
        val next = entries[(entries.indexOf(cur) + 1) % entries.size]
        updateQuality { it.copy(anamorphicDeSqueeze = next) }
        _uiState.update { it.copy(statusBanner = if (next == AnamorphicDeSqueeze.OFF) "Anamorphic • Off" else "Anamorphic ${next.label} De-Squeeze") }
    }

    fun cycleCinemaFrameGuide() {
        val entries = CinemaFrameGuide.entries
        val cur = _uiState.value.quality.cinemaFrameGuide
        val next = entries[(entries.indexOf(cur) + 1) % entries.size]
        updateQuality { it.copy(cinemaFrameGuide = next) }
        _uiState.update { it.copy(statusBanner = if (next == CinemaFrameGuide.OFF) "Frame Guide • Off" else "Guide • ${next.label}") }
    }

    fun cycleDualCameraMode() {
        val state = _uiState.value
        if (state.recordingPhase != RecordingPhase.IDLE) return
        val entries = DualCameraMode.entries
        val next = entries[(entries.indexOf(state.dualCameraMode) + 1) % entries.size]
        setDualCameraMode(next)
    }

    fun setDualCameraMode(mode: DualCameraMode) {
        if (_uiState.value.recordingPhase != RecordingPhase.IDLE) return
        if (mode != DualCameraMode.OFF && _uiState.value.captureMode != CameraCaptureMode.DUAL) {
            setCaptureMode(CameraCaptureMode.DUAL)
        }
        _uiState.update { cur ->
            val mappedLayout = when (mode) {
                DualCameraMode.PIP -> MultiPanelLayoutStyle.TWO_PIP_FLOAT
                DualCameraMode.SPLIT -> MultiPanelLayoutStyle.TWO_TOP_BOTTOM
                DualCameraMode.OFF -> cur.multiPanel.layout
            }
            cur.copy(
                dualCameraMode = mode,
                multiPanel = cur.multiPanel.copy(layout = mappedLayout),
                statusBanner = if (mode == DualCameraMode.OFF) "Single Camera" else "Dual Panel • ${mappedLayout.label}"
            )
        }
    }

    fun setDualHardwareConcurrentActive(active: Boolean, fallbackBanner: String? = null) {
        _uiState.update { cur ->
            cur.copy(
                isDualHardwareConcurrentActive = active,
                statusBanner = fallbackBanner ?: cur.statusBanner
            )
        }
    }

    fun swapDualCamera() {
        val cur = _uiState.value
        if (cur.isDualHardwareConcurrentActive) {
            _uiState.update {
                val nextSwapped = !it.dualCameraSwapped
                it.copy(
                    dualCameraSwapped = nextSwapped,
                    statusBanner = if (nextSwapped) "Dual • Front + Rear" else "Dual • Rear + Front"
                )
            }
        } else {
            toggleLensFacing()
        }
    }

    // ---- Multi-Panel Split (2 / 3 / 4 Frames) & Per-Panel Gestures ----

    fun selectMultiPanelLayout(layout: MultiPanelLayoutStyle) {
        _uiState.update { cur ->
            val (r1, r2, r3) = when (layout) {
                MultiPanelLayoutStyle.THREE_TOP_DOWN,
                MultiPanelLayoutStyle.THREE_LEFT_RIGHT -> Triple(0.333f, 0.667f, 0.75f)
                MultiPanelLayoutStyle.FOUR_TOP_DOWN,
                MultiPanelLayoutStyle.FOUR_LEFT_RIGHT -> Triple(0.25f, 0.50f, 0.75f)
                else -> Triple(0.50f, 0.50f, 0.75f)
            }
            cur.copy(
                multiPanel = cur.multiPanel.copy(
                    layout = layout,
                    activeSlotIndex = cur.multiPanel.activeSlotIndex.coerceIn(0, layout.panelCount - 1),
                    primarySplitRatio = r1,
                    secondarySplitRatio = r2,
                    tertiarySplitRatio = r3
                ),
                statusBanner = "Split • ${layout.label}"
            )
        }
    }

    fun selectMultiPanelSlot(slotIndex: Int) {
        _uiState.update { cur ->
            val clamped = slotIndex.coerceIn(0, cur.multiPanel.layout.panelCount - 1)
            cur.copy(multiPanel = cur.multiPanel.copy(activeSlotIndex = clamped))
        }
    }

    fun updateMultiPanelSplitRatios(primary: Float?, secondary: Float?, tertiary: Float?) {
        _uiState.update { cur ->
            cur.copy(
                multiPanel = cur.multiPanel.copy(
                    primarySplitRatio = primary ?: cur.multiPanel.primarySplitRatio,
                    secondarySplitRatio = secondary ?: cur.multiPanel.secondarySplitRatio,
                    tertiarySplitRatio = tertiary ?: cur.multiPanel.tertiarySplitRatio
                )
            )
        }
    }

    fun updateMultiPanelPipTransform(
        offsetXNorm: Float,
        offsetYNorm: Float,
        widthFraction: Float,
        rotationDeg: Float
    ) {
        _uiState.update { cur ->
            cur.copy(
                multiPanel = cur.multiPanel.copy(
                    pipOffsetXNorm = offsetXNorm.coerceIn(0.02f, 0.78f),
                    pipOffsetYNorm = offsetYNorm.coerceIn(0.05f, 0.76f),
                    pipWidthFraction = widthFraction.coerceIn(0.20f, 0.60f),
                    pipRotationDeg = snapAngleNearCardinals(rotationDeg)
                )
            )
        }
    }

    fun updateMultiPanelSlotTransform(
        slotIndex: Int,
        scaleDelta: Float,
        rotationDelta: Float,
        panXNorm: Float,
        panYNorm: Float
    ) {
        _uiState.update { cur ->
            val prev = cur.multiPanel.transformFor(slotIndex)
            val nextScale = (prev.scale * scaleDelta).coerceIn(0.60f, 3.50f)
            val rawRot = ((prev.rotationDeg + rotationDelta + 180f) % 360f + 360f) % 360f - 180f
            val nextRot = snapAngleNearCardinals(rawRot)
            val nextX = (prev.offsetXNorm + panXNorm).coerceIn(-0.75f, 0.75f)
            val nextY = (prev.offsetYNorm + panYNorm).coerceIn(-0.75f, 0.75f)
            val updated = cur.multiPanel.slotTransforms + (
                slotIndex to prev.copy(
                    scale = nextScale,
                    rotationDeg = nextRot,
                    offsetXNorm = nextX,
                    offsetYNorm = nextY
                )
            )
            cur.copy(
                multiPanel = cur.multiPanel.copy(
                    activeSlotIndex = slotIndex,
                    slotTransforms = updated
                )
            )
        }
    }

    fun resetMultiPanelSlotTransform(slotIndex: Int) {
        _uiState.update { cur ->
            val prev = cur.multiPanel.transformFor(slotIndex)
            val updated = cur.multiPanel.slotTransforms + (
                slotIndex to PanelSlotTransform(useSecondaryLens = prev.useSecondaryLens)
            )
            cur.copy(
                multiPanel = cur.multiPanel.copy(
                    pipRotationDeg = if (slotIndex == 1 && cur.multiPanel.layout == MultiPanelLayoutStyle.TWO_PIP_FLOAT) 0f else cur.multiPanel.pipRotationDeg,
                    slotTransforms = updated
                )
            )
        }
    }

    fun toggleMultiPanelSlotMirror(slotIndex: Int) {
        _uiState.update { cur ->
            val prev = cur.multiPanel.transformFor(slotIndex)
            val updated = cur.multiPanel.slotTransforms + (
                slotIndex to prev.copy(mirrored = !prev.mirrored)
            )
            cur.copy(multiPanel = cur.multiPanel.copy(slotTransforms = updated))
        }
    }

    fun cycleMultiPanelGutter() {
        _uiState.update { cur ->
            val next = when {
                cur.multiPanel.gutterWidthDp < 1f -> 3f
                cur.multiPanel.gutterWidthDp < 6f -> 8f
                cur.multiPanel.gutterWidthDp < 12f -> 14f
                else -> 0f
            }
            cur.copy(multiPanel = cur.multiPanel.copy(gutterWidthDp = next))
        }
    }

    fun resetMultiPanelSplits() {
        val layout = _uiState.value.multiPanel.layout
        selectMultiPanelLayout(layout)
    }

    fun toggleSequentialMultiPanelCapture() {
        _uiState.update { cur ->
            val nextEnabled = !cur.multiPanel.sequentialCaptureEnabled
            cur.copy(
                multiPanel = cur.multiPanel.copy(
                    sequentialCaptureEnabled = nextEnabled,
                    sequentialNextSlotIndex = 0,
                    activeSlotIndex = 0
                ),
                statusBanner = if (nextEnabled) "Sequential Photobooth • Tap shutter per panel" else "Instant Multi-Panel Capture"
            )
        }
        if (!_uiState.value.multiPanel.sequentialCaptureEnabled) {
            clearFrozenPanelBitmaps()
        }
    }

    fun setDualAudioMixBalance(balance: Float) {
        val clamped = balance.coerceIn(0f, 1f)
        _uiState.update { cur ->
            val label = when {
                clamped < 0.30f -> "Mic • Main"
                clamped > 0.70f -> "Mic • Voice+"
                else -> "Mic • Dual 50/50"
            }
            cur.copy(
                multiPanel = cur.multiPanel.copy(audioMixBalance = clamped),
                statusBanner = label
            )
        }
    }

    fun toggleFreezePanelSlot(slotIndex: Int, snapshot: android.graphics.Bitmap?) {
        val current = _frozenPanelBitmaps.value
        if (current.containsKey(slotIndex)) {
            _frozenPanelBitmaps.value = current - slotIndex
        } else if (snapshot != null && !snapshot.isRecycled) {
            val copy = snapshot.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
            if (copy != null) {
                _frozenPanelBitmaps.value = current + (slotIndex to copy)
            }
        }
    }

    /**
     * Freezes the current camera frame into [slotIndex] and immediately flips to the opposite lens
     * so single-ISP phones can capture true Front + Back dual layouts in one effortless tap.
     */
    fun freezeSlotAndFlipCamera(slotIndex: Int, snapshot: android.graphics.Bitmap?) {
        if (snapshot != null && !snapshot.isRecycled) {
            val copy = snapshot.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
            if (copy != null) {
                _frozenPanelBitmaps.value = _frozenPanelBitmaps.value + (slotIndex to copy)
            }
        }
        val state = _uiState.value
        val nextSlot = (slotIndex + 1) % state.multiPanel.layout.panelCount.coerceAtLeast(1)
        _uiState.update { cur ->
            cur.copy(multiPanel = cur.multiPanel.copy(activeSlotIndex = nextSlot))
        }
        if (state.isDualHardwareConcurrentActive) {
            swapDualCamera()
        } else {
            toggleLensFacing()
        }
    }


    private val multiPanelVideoPositionsMs = java.util.concurrent.ConcurrentHashMap<Int, Long>()

    fun onMultiPanelVideoSlotPositionChanged(slotIndex: Int, positionMs: Long) {
        multiPanelVideoPositionsMs[slotIndex] = positionMs.coerceAtLeast(0L)
    }

    fun attachMultiPanelSlotMedia(slotIndex: Int, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val resolver = appContext.contentResolver
                val mime = resolver.getType(uri)?.lowercase().orEmpty()
                val isVideo = mime.startsWith("video/")
                val ext = when {
                    isVideo -> "mp4"
                    mime.contains("png") -> "png"
                    mime.contains("webp") -> "webp"
                    else -> "jpg"
                }
                val dir = File(appContext.filesDir, "camera_panel_media").apply { mkdirs() }
                val dest = File(dir, "slot_${slotIndex}_${System.currentTimeMillis()}.$ext")
                resolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                } ?: error("Unable to read selected file")

                // Decode preview/composite frame for instant display + still/video capture fallback
                val decodedBitmap: Bitmap? = if (isVideo) {
                    val retriever = android.media.MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(dest.absolutePath)
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
                            retriever.getScaledFrameAtTime(0L, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 1440, 1440)
                        } else {
                            retriever.getFrameAtTime(0L, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        }
                    } finally {
                        runCatching { retriever.release() }
                    }
                } else {
                    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    android.graphics.BitmapFactory.decodeFile(dest.absolutePath, bounds)
                    var sample = 1
                    while ((bounds.outWidth / sample) > 1920 || (bounds.outHeight / sample) > 1920) {
                        sample *= 2
                    }
                    val raw = android.graphics.BitmapFactory.decodeFile(
                        dest.absolutePath,
                        android.graphics.BitmapFactory.Options().apply {
                            inSampleSize = sample
                            inPreferredConfig = Bitmap.Config.ARGB_8888
                        }
                    )
                    if (raw != null) {
                        val orient = runCatching {
                            androidx.exifinterface.media.ExifInterface(dest.absolutePath).getAttributeInt(
                                androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,
                                androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL
                            )
                        }.getOrDefault(androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL)
                        val m = android.graphics.Matrix()
                        when (orient) {
                            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
                            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
                            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
                            androidx.exifinterface.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
                        }
                        if (!m.isIdentity) {
                            val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
                            if (rotated !== raw) raw.recycle()
                            rotated
                        } else {
                            raw
                        }
                    } else null
                }

                // Clean up previous file in this slot if present
                _uiState.value.multiPanel.slotCustomMedia[slotIndex]?.localPath?.let { oldPath ->
                    if (oldPath != dest.absolutePath) runCatching { File(oldPath).delete() }
                }

                if (decodedBitmap != null && !decodedBitmap.isRecycled) {
                    val scaled = scaleBitmapMaxEdge(decodedBitmap, 1600)
                    if (scaled !== decodedBitmap) decodedBitmap.recycle()
                    _frozenPanelBitmaps.value = _frozenPanelBitmaps.value + (slotIndex to scaled)
                }
                multiPanelVideoPositionsMs[slotIndex] = 0L

                val slotMedia = com.kimo.feature.camera.domain.model.MultiPanelSlotMedia(
                    localPath = dest.absolutePath,
                    isVideo = isVideo
                )
                _uiState.update { cur ->
                    cur.copy(
                        multiPanel = cur.multiPanel.copy(
                            activeSlotIndex = slotIndex,
                            slotCustomMedia = cur.multiPanel.slotCustomMedia + (slotIndex to slotMedia)
                        )
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(errorBanner = err.message ?: "Could not load selected media.") }
            }
        }
    }

    fun clearMultiPanelSlotMedia(slotIndex: Int) {
        val oldPath = _uiState.value.multiPanel.slotCustomMedia[slotIndex]?.localPath
        _frozenPanelBitmaps.value = _frozenPanelBitmaps.value - slotIndex
        multiPanelVideoPositionsMs.remove(slotIndex)
        _uiState.update { cur ->
            cur.copy(
                multiPanel = cur.multiPanel.copy(
                    slotCustomMedia = cur.multiPanel.slotCustomMedia - slotIndex
                )
            )
        }
        if (!oldPath.isNullOrBlank()) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { File(oldPath).delete() }
            }
        }
    }

    fun clearFrozenPanelBitmaps() {
        val oldPaths = _uiState.value.multiPanel.slotCustomMedia.values.map { it.localPath }
        _frozenPanelBitmaps.value = emptyMap()
        multiPanelVideoPositionsMs.clear()
        _uiState.update { cur ->
            cur.copy(
                multiPanel = cur.multiPanel.copy(
                    sequentialNextSlotIndex = 0,
                    slotCustomMedia = emptyMap()
                )
            )
        }
        if (oldPaths.isNotEmpty()) {
            viewModelScope.launch(Dispatchers.IO) {
                oldPaths.forEach { runCatching { File(it).delete() } }
            }
        }
    }

    private fun scaleBitmapMaxEdge(src: Bitmap, maxEdge: Int): Bitmap {
        val maxDim = maxOf(src.width, src.height)
        if (maxDim <= maxEdge || maxDim <= 0) return src
        val ratio = maxEdge.toFloat() / maxDim.toFloat()
        val dstW = (src.width * ratio).toInt().coerceAtLeast(1)
        val dstH = (src.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, dstW, dstH, true)
    }

    // ---- 33-Frame Live Studio, Telemetry & Saved Presets ----

    fun selectCameraFrame(frameId: CameraFrameStyleId) {
        _uiState.update { cur ->
            val spec = CameraFrameCatalog.byId(frameId)
            cur.copy(
                activeFrame = cur.activeFrame.copy(
                    frameId = frameId,
                    borderColorHex = null,
                    accentColorHex = null
                ),
                statusBanner = if (frameId == CameraFrameStyleId.NONE) "Frame • Off" else "Frame • ${spec.name}"
            )
        }
        syncLiveStampTelemetry(activeOnScreen = true)
    }

    fun setFrameBorderColor(hex: Long?) {
        _uiState.update { cur ->
            cur.copy(activeFrame = cur.activeFrame.copy(borderColorHex = hex))
        }
    }

    fun setFrameThickness(scale: Float) {
        _uiState.update { cur ->
            cur.copy(activeFrame = cur.activeFrame.copy(borderThicknessScale = scale.coerceIn(0.55f, 1.65f)))
        }
    }

    fun setFrameCornerRadius(dp: Float) {
        _uiState.update { cur ->
            cur.copy(activeFrame = cur.activeFrame.copy(cornerRadiusDp = dp.coerceIn(0f, 36f)))
        }
    }

    fun toggleFrameClock() {
        _uiState.update { cur ->
            cur.copy(activeFrame = cur.activeFrame.copy(showClockStamp = !cur.activeFrame.showClockStamp))
        }
    }

    fun toggleFrameDate() {
        _uiState.update { cur ->
            cur.copy(activeFrame = cur.activeFrame.copy(showDateStamp = !cur.activeFrame.showDateStamp))
        }
    }

    fun toggleFrameLocation() {
        _uiState.update { cur ->
            cur.copy(activeFrame = cur.activeFrame.copy(showLocationStamp = !cur.activeFrame.showLocationStamp))
        }
        if (_uiState.value.activeFrame.showLocationStamp && CameraPermissionManager.hasLocationPermission(appContext)) {
            locationProvider.startLocationUpdatesIfPermitted()
        }
    }

    fun toggleFrame24Hour() {
        _uiState.update { cur ->
            cur.copy(activeFrame = cur.activeFrame.copy(use24HourClock = !cur.activeFrame.use24HourClock))
        }
    }

    fun toggleFrameExif() {
        _uiState.update { cur ->
            cur.copy(activeFrame = cur.activeFrame.copy(showExifStamp = !cur.activeFrame.showExifStamp))
        }
    }

    fun toggleFrameCompass() {
        _uiState.update { cur ->
            cur.copy(activeFrame = cur.activeFrame.copy(showCompassStamp = !cur.activeFrame.showCompassStamp))
        }
    }

    fun toggleFrameAltitude() {
        _uiState.update { cur ->
            cur.copy(activeFrame = cur.activeFrame.copy(showAltitudeStamp = !cur.activeFrame.showAltitudeStamp))
        }
    }

    fun toggleFrameWeather() {
        _uiState.update { cur ->
            cur.copy(activeFrame = cur.activeFrame.copy(showWeatherStamp = !cur.activeFrame.showWeatherStamp))
        }
    }

    fun setFrameCaption(caption: String) {
        _uiState.update { cur ->
            cur.copy(activeFrame = cur.activeFrame.copy(customCaption = caption.take(40)))
        }
    }

    private fun enforceMaxTwoPinnedRecipes(
        list: List<SavedFramePreset>,
        keepNewestIds: List<String> = emptyList()
    ): List<SavedFramePreset> {
        val pinnedIds = list.filter { it.isPinnedQuickRecipe }.map { it.id }
        if (pinnedIds.size <= 2) return list
        val kept = (keepNewestIds + pinnedIds).distinct().take(2).toSet()
        return list.map { if (it.id in kept) it else it.copy(isPinnedQuickRecipe = false) }
    }

    fun saveCurrentFrameAsPreset(rawName: String = "") {
        saveCurrentFrameRecipe(
            rawName = rawName,
            includeMultiPanel = _uiState.value.isDualOrMultiPanelActive,
            pinToQuickBar = _uiState.value.isDualOrMultiPanelActive
        )
    }

    fun saveCurrentFrameRecipe(
        rawName: String = "",
        includeMultiPanel: Boolean = _uiState.value.isDualOrMultiPanelActive,
        pinToQuickBar: Boolean = includeMultiPanel
    ) {
        val state = _uiState.value
        if (!state.activeFrame.isActive && !includeMultiPanel) return
        val defaultTitle = if (includeMultiPanel) {
            if (state.activeFrame.isActive) {
                "${state.multiPanel.layout.shortLabel} · ${state.activeFrame.spec.name}"
            } else {
                "Dual ${state.multiPanel.layout.label}"
            }
        } else {
            state.activeFrame.effectiveCaption.ifBlank { state.activeFrame.spec.name }
        }
        val cleanName = rawName.trim().ifBlank { defaultTitle }.take(24)
        val preset = SavedFramePreset(
            id = "fpre_${UUID.randomUUID().toString().take(8)}",
            name = cleanName,
            customization = state.activeFrame,
            multiPanel = if (includeMultiPanel) state.multiPanel else null,
            isPinnedQuickRecipe = pinToQuickBar
        )
        val merged = (listOf(preset) + state.savedFramePresets).take(24)
        val updated = if (pinToQuickBar) enforceMaxTwoPinnedRecipes(merged, listOf(preset.id)) else merged
        _uiState.update { cur ->
            cur.copy(
                savedFramePresets = updated,
                statusBanner = if (pinToQuickBar) "Pinned recipe • $cleanName" else "Saved frame preset • $cleanName"
            )
        }
        viewModelScope.launch { repository.saveFramePresets(updated) }
    }

    fun togglePinSavedFramePreset(presetId: String) {
        val currentList = _uiState.value.savedFramePresets
        val target = currentList.firstOrNull { it.id == presetId } ?: return
        val nextPinned = !target.isPinnedQuickRecipe
        val mapped = currentList.map {
            if (it.id == presetId) it.copy(isPinnedQuickRecipe = nextPinned) else it
        }
        val updated = if (nextPinned) enforceMaxTwoPinnedRecipes(mapped, listOf(presetId)) else mapped
        _uiState.update { cur ->
            cur.copy(
                savedFramePresets = updated,
                statusBanner = if (nextPinned) "Pinned beside C1–C3 • ${target.name}" else "Unpinned • ${target.name}"
            )
        }
        viewModelScope.launch { repository.saveFramePresets(updated) }
    }

    fun applySavedFramePreset(preset: SavedFramePreset) {
        val targetMulti = preset.multiPanel
        if (targetMulti != null) {
            val prev = _uiState.value
            val transitioned = if (prev.captureMode != CameraCaptureMode.DUAL) {
                captureSettingsController.transitionCaptureMode(prev, CameraCaptureMode.DUAL).let { res ->
                    res.hardwareZoomToApply?.let { cameraController.setZoomRatio(it) }
                    res.nextState
                }
            } else {
                prev
            }
            val targetDualMode = if (targetMulti.layout == MultiPanelLayoutStyle.TWO_PIP_FLOAT) {
                DualCameraMode.PIP
            } else {
                DualCameraMode.SPLIT
            }
            val nextState = transitioned.copy(
                captureMode = CameraCaptureMode.DUAL,
                dualCameraMode = targetDualMode,
                multiPanel = targetMulti,
                activeFrame = preset.customization,
                statusBanner = "Recipe • ${preset.name}"
            )
            _liveHistogramBins.value = emptyList()
            _uiState.value = nextState
            clearFrozenPanelBitmaps()
            trimUnusedGlPipelinesForState(nextState)
        } else {
            _uiState.update { cur ->
                cur.copy(
                    activeFrame = preset.customization,
                    statusBanner = "Preset • ${preset.name}"
                )
            }
        }
        syncLiveStampTelemetry(activeOnScreen = true)
    }

    fun deleteSavedFramePreset(presetId: String) {
        val updated = _uiState.value.savedFramePresets.filterNot { it.id == presetId }
        _uiState.update { cur -> cur.copy(savedFramePresets = updated) }
        viewModelScope.launch { repository.saveFramePresets(updated) }
    }

    fun updateFrameFeedTransform(scaleDelta: Float, rotationDelta: Float, panXNorm: Float, panYNorm: Float) {
        _uiState.update { cur ->
            val f = cur.activeFrame
            cur.copy(
                activeFrame = f.copy(
                    feedScale = (f.feedScale * scaleDelta).coerceIn(0.75f, 3.0f),
                    feedRotationDeg = snapAngleNearCardinals(f.feedRotationDeg + rotationDelta),
                    feedOffsetXNorm = (f.feedOffsetXNorm + panXNorm).coerceIn(-0.45f, 0.45f),
                    feedOffsetYNorm = (f.feedOffsetYNorm + panYNorm).coerceIn(-0.45f, 0.45f)
                )
            )
        }
    }

    fun resetCameraFrame() {
        _uiState.update { cur ->
            cur.copy(
                activeFrame = CameraFrameCustomization(),
                statusBanner = "Frame • Reset"
            )
        }
    }

    private fun snapAngleNearCardinals(deg: Float): Float {
        val norm = ((deg + 180f) % 360f + 360f) % 360f - 180f
        return when {
            kotlin.math.abs(norm) < 2.2f -> 0f
            kotlin.math.abs(norm - 90f) < 2.2f -> 90f
            kotlin.math.abs(norm + 90f) < 2.2f -> -90f
            else -> norm
        }
    }

    fun toggleVoiceIsolation() {
        val next = !_uiState.value.quality.voiceIsolationEnabled
        updateQuality {
            it.copy(
                voiceIsolationEnabled = next,
                micSource = if (next) CameraMicSource.VOICE_ISOLATION else CameraMicSource.UNPROCESSED
            )
        }
        _uiState.update { it.copy(statusBanner = if (next) "Voice Isolation • Noise Suppressor On" else "Voice Isolation • Off") }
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
                        activeScriptId = cur.activeScriptId ?: prefs.lastActiveScriptId,
                        savedProPresets = prefs.savedProPresets,
                        savedFramePresets = prefs.savedFramePresets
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
        val hasCamPerm = CameraPermissionManager.hasCameraPermission(appContext)
        val hasAudPerm = CameraPermissionManager.hasAudioPermission(appContext)
        val hasLocPerm = CameraPermissionManager.hasLocationPermission(appContext)
        val hasCamHw = CameraPermissionManager.hasAnyCameraHardware(appContext)
        val hasMicHw = CameraPermissionManager.hasMicrophoneHardware(appContext)
        _uiState.update {
            it.copy(
                cameraPermissionGranted = hasCamPerm,
                cameraPermissionPermanentlyDenied = if (hasCamPerm) false else it.cameraPermissionPermanentlyDenied,
                audioPermissionGranted = hasAudPerm,
                locationPermissionGranted = hasLocPerm,
                cameraAvailable = hasCamHw,
                micAvailable = hasMicHw
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val storage = CameraPermissionManager.queryStorageStatus(recordingProcessor.recordingsDirectory())
            val speechOffline = runCatching { SpeechRecognizer.isRecognitionAvailable(appContext) }.getOrDefault(false)
            val (thermalBanner, guardrail) = sampleThermalAndGuardrail(_uiState.value)
            _uiState.update {
                it.copy(
                    availableStorageMb = storage.availableMb,
                    isLowStorage = storage.isLowStorage,
                    thermalWarningBanner = thermalBanner,
                    guardrailSuggestion = if (it.guardrailDismissed) null else guardrail,
                    segmentationModelInstalled = it.selectedVisionModelId != null && runCatching { isSegmentationModelInstalled() }.getOrDefault(false),
                    voiceFollowingAvailableOffline = speechOffline
                )
            }
        }
        if (hasLocPerm && (_uiState.value.activeFrame.isActive || _uiState.value.activeTool == CameraTool.FRAMES)) {
            locationProvider.startLocationUpdatesIfPermitted()
        }
    }

    private fun readThermalStatusSafe(): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return 0
        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return 0
        return runCatching { pm.currentThermalStatus }.getOrDefault(PowerManager.THERMAL_STATUS_NONE)
    }

    private fun readBatterySnapshotSafe(): Pair<Int?, Boolean> {
        val bm = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager ?: return null to false
        val pct = runCatching { bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) }
            .getOrNull()
            ?.takeIf { it in 1..100 }
        val charging = runCatching { bm.isCharging }.getOrDefault(false)
        return pct to charging
    }

    private fun readThermalWarningBanner(thermalStatus: Int = readThermalStatusSafe()): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return when {
            thermalStatus >= PowerManager.THERMAL_STATUS_CRITICAL ->
                "High device temperature — stop recording to cool down"
            thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE ->
                "Device warming up — consider lowering FPS/resolution"
            else -> null
        }
    }

    private fun sampleThermalAndGuardrail(state: CameraUiState): Pair<String?, CameraGuardrailSuggestion?> {
        val thermalStatus = readThermalStatusSafe()
        val (batteryPct, isCharging) = readBatterySnapshotSafe()
        val thermalBanner = readThermalWarningBanner(thermalStatus)
        val suggestion = evaluateThermalBatteryGuardrail(
            thermalStatus = thermalStatus,
            batteryPct = batteryPct,
            isCharging = isCharging,
            resolution = state.quality.resolution,
            fps = state.quality.fps,
            isDualOrMultiPanel = state.isDualOrMultiPanelActive,
            horizontalLockEnabled = state.quality.horizontalLockEnabled,
            nightBoostEnabled = state.nightBoostEnabled
        )
        return thermalBanner to suggestion
    }

    fun applyGuardrailPowerSaver() {
        val prev = _uiState.value
        val isIdle = prev.recordingPhase == RecordingPhase.IDLE
        val nextRes = if (prev.quality.resolution.shortHeight >= CameraResolution.UHD_4K.shortHeight) {
            CameraResolution.FHD_1080P
        } else {
            prev.quality.resolution
        }
        val nextFps = prev.quality.fps.coerceAtMost(30)
        val updatedQuality = prev.quality.copy(
            resolution = nextRes,
            fps = nextFps
        )
        val exitDualNow = isIdle && prev.isDualOrMultiPanelActive
        _uiState.update { cur ->
            val syncedPro = if (cur.manualPro.shutterAngle180Locked) {
                val targetNs = ManualProConfig.computeShutterAngle180Ns(nextFps)
                    .coerceIn(cur.capabilities.shutterRangeMinNs, cur.capabilities.shutterRangeMaxNs)
                cur.manualPro.copy(shutterSpeedNs = targetNs)
            } else {
                cur.manualPro
            }
            cur.copy(
                quality = updatedQuality,
                manualPro = syncedPro,
                nightBoostEnabled = false,
                captureMode = if (exitDualNow) CameraCaptureMode.VIDEO else cur.captureMode,
                dualCameraMode = if (exitDualNow) DualCameraMode.OFF else cur.dualCameraMode,
                guardrailSuggestion = null,
                guardrailDismissed = true,
                statusBanner = if (isIdle) {
                    "Power Saver active • 1080p 30fps"
                } else {
                    "Power Saver queued for next take • 1080p 30fps"
                }
            )
        }
        if (exitDualNow) {
            clearFrozenPanelBitmaps()
        }
        cameraController.setNightBoostExposure(false, _uiState.value.exposureIndex)
        trimUnusedGlPipelinesForState(_uiState.value)
        viewModelScope.launch { repository.saveQuality(updatedQuality) }
    }

    fun dismissGuardrailSuggestion() {
        _uiState.update {
            it.copy(
                guardrailSuggestion = null,
                guardrailDismissed = true
            )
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

    fun onLocationPermissionResult(granted: Boolean) {
        _uiState.update {
            it.copy(
                locationPermissionGranted = granted,
                statusBanner = if (granted) "Location Stamp • GPS Live" else "Location Stamp • Permission Needed"
            )
        }
        if (granted) {
            locationProvider.startLocationUpdatesIfPermitted()
        } else {
            locationProvider.stopLocationUpdates()
        }
    }

    fun onCapabilitiesReady(capabilities: CameraCapabilities) {
        _uiState.update { cur ->
            captureSettingsController.applyCapabilities(cur, capabilities)
        }
    }

    fun onCameraReady() {
        _uiState.update { it.copy(isCameraReady = true, errorBanner = null) }
        val state = _uiState.value
        if (state.nightBoostEnabled) {
            cameraController.setNightBoostExposure(true, state.exposureIndex)
        }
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
        cameraController.liveGlProcessor.clearAiPersonMask()
        cameraController.resetZoomForLensSwitch()
        _uiState.update {
            it.copy(
                lensFacing = next,
                zoomRatio = 1.0f,
                isWideAngleMode = false,
                preWideAngleZoomSnapshot = null,
                exposureIndex = 0
            )
        }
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

    fun toggleHdrMode() {
        val cur = _uiState.value
        val nextColor = if (cur.quality.colorMode == CameraColorMode.HDR) {
            CameraColorMode.SDR
        } else if (cur.capabilities.supportsHdr) {
            CameraColorMode.HDR
        } else {
            _uiState.update { it.copy(statusBanner = "10-bit HDR unavailable on this sensor") }
            return
        }
        updateQuality { it.copy(colorMode = nextColor) }
        _uiState.update {
            it.copy(statusBanner = if (nextColor == CameraColorMode.HDR) "HDR Capture ON" else "HDR OFF (SDR)")
        }
    }

    fun cycleTopBarQuality() {
        val cur = _uiState.value
        if (cur.captureMode == CameraCaptureMode.SLOW_MO) {
            cycleFps()
            return
        }
        val nextRes = captureSettingsController.nextCycledResolution(cur)
        if (nextRes != null && nextRes != cur.quality.resolution) {
            updateQuality { it.copy(resolution = nextRes) }
            _uiState.update { it.copy(statusBanner = "Quality • ${nextRes.label} ${cur.quality.fps}fps") }
        } else {
            cycleFps()
        }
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

    fun toggleFaceTracking() {
        _uiState.update { cur ->
            val next = !cur.faceTrackingEnabled
            cur.copy(
                faceTrackingEnabled = next,
                statusBanner = if (next) "Face Tracking On" else "Face Tracking Off"
            )
        }
    }

    fun toggleWideAngleMode() {
        val state = _uiState.value
        val caps = state.capabilities
        val turningOn = !state.isWideAngleMode
        if (turningOn) {
            val wideTarget = if (caps.minZoomRatio < 0.92f) {
                minOf(caps.minZoomRatio, 0.5f).coerceAtLeast(caps.minZoomRatio)
            } else {
                caps.minZoomRatio
            }
            val wideLabel = String.format(java.util.Locale.US, "%.1f×", wideTarget)
            _uiState.update { cur ->
                cur.copy(
                    isWideAngleMode = true,
                    preWideAngleZoomSnapshot = cur.zoomRatio,
                    statusBanner = if (caps.hasUltraWideLens || caps.minZoomRatio < 0.92f) {
                        "Wide Angle · $wideLabel"
                    } else {
                        "Wide Angle Mode"
                    }
                )
            }
            animateZoomTo(wideTarget)
        } else {
            val restoreZoom = (state.preWideAngleZoomSnapshot ?: 1.0f)
                .coerceIn(caps.minZoomRatio.coerceAtLeast(1.0f), caps.maxZoomRatio)
            _uiState.update { cur ->
                cur.copy(
                    isWideAngleMode = false,
                    preWideAngleZoomSnapshot = null,
                    statusBanner = "Wide Angle Off"
                )
            }
            animateZoomTo(restoreZoom)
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
        _uiState.update { cur ->
            val wideSynced = (caps.hasUltraWideLens || caps.minZoomRatio < 0.92f) && clamped < 0.92f
            val crossedOpticalBoundary = (caps.hasUltraWideLens || caps.minZoomRatio < 0.92f) &&
                ((cur.zoomRatio < 0.92f && clamped >= 0.96f) || (cur.zoomRatio >= 0.96f && clamped < 0.92f))
            if (crossedOpticalBoundary) {
                cameraController.unlockFocusAndExposure()
                cameraController.liveGlProcessor.clearUserFocusOverride()
            }
            if (kotlin.math.abs(cur.zoomRatio - clamped) > 0.003f || cur.isWideAngleMode != wideSynced || crossedOpticalBoundary) {
                cur.copy(
                    zoomRatio = clamped,
                    isWideAngleMode = wideSynced,
                    focusIndicator = if (crossedOpticalBoundary) null else cur.focusIndicator
                )
            } else {
                cur
            }
        }
    }

    fun onPhysicalLensSwitched(enteringUltrawide: Boolean = false) {
        _uiState.update { cur ->
            cur.copy(
                focusIndicator = null,
                isWideAngleMode = enteringUltrawide || (cur.zoomRatio < 0.92f)
            )
        }
    }

    fun onZoomObserved(ratio: Float) {
        // Ignore echo callbacks during user-driven gestures/animations to prevent redundant recompositions & double ticks
        val now = android.os.SystemClock.uptimeMillis()
        if (zoomAnimJob?.isActive == true || (now - lastUserZoomDispatchMs) < 160L) return
        val caps = _uiState.value.capabilities
        if (kotlin.math.abs(_uiState.value.zoomRatio - ratio) > 0.008f) {
            lastZoomTickStep = (ratio * 10f).roundToInt()
            _uiState.update { cur ->
                val wideSynced = (caps.hasUltraWideLens || caps.minZoomRatio < 0.92f) && ratio < 0.92f
                cur.copy(
                    zoomRatio = ratio,
                    isWideAngleMode = wideSynced
                )
            }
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

    fun onHorizonRollUpdated(
        rollDegrees: Float,
        shakeOffsetX: Float = 0f,
        shakeOffsetY: Float = 0f
    ) {
        val cur = _uiState.value
        val signedRoll = if (cur.lensFacing == CameraLensFacing.FRONT) -rollDegrees else rollDegrees
        latestRollDegrees = signedRoll
        latestShakeOffsetX = shakeOffsetX
        latestShakeOffsetY = shakeOffsetY
        if (cur.recordingPhase == RecordingPhase.RECORDING && cur.quality.horizontalLockEnabled) {
            val elapsedMs = if (recordingStartElapsedMs > 0L) {
                (android.os.SystemClock.elapsedRealtime() - recordingStartElapsedMs).coerceAtLeast(0L)
            } else {
                cur.recordingDurationMs
            }
            activeHorizonRollTrack.recordSample(
                timestampMs = elapsedMs,
                rollDegrees = signedRoll,
                shakeOffsetX = shakeOffsetX,
                shakeOffsetY = shakeOffsetY
            )
        }
    }

    fun toggleSplitScreen() {
        _uiState.update { cur ->
            val next = !cur.manualPro.splitScreenEnabled
            cur.copy(
                manualPro = cur.manualPro.copy(
                    splitScreenEnabled = next,
                    splitScreenPosition = if (next) 0.5f else cur.manualPro.splitScreenPosition
                ),
                statusBanner = if (next) "Before / After Split-Screen ON" else "Split-Screen OFF"
            )
        }
    }

    fun setSplitScreenPosition(position: Float) {
        val clamped = position.coerceIn(0.08f, 0.92f)
        _uiState.update { cur ->
            cur.copy(manualPro = cur.manualPro.copy(splitScreenPosition = clamped))
        }
    }

    fun toggleLightTrails() {
        _uiState.update { cur ->
            val next = !cur.manualPro.lightTrailsEnabled
            cur.copy(
                manualPro = cur.manualPro.copy(lightTrailsEnabled = next),
                statusBanner = if (next) "Light Trails persistence ON" else "Light Trails OFF"
            )
        }
    }

    fun cycleIntervalometerMode() {
        val entries = IntervalometerMode.entries
        val curMode = _uiState.value.manualPro.intervalometerMode
        val next = entries[(entries.indexOf(curMode) + 1) % entries.size]
        if (next == IntervalometerMode.OFF) {
            stopIntervalometer()
        }
        _uiState.update { cur ->
            cur.copy(
                manualPro = cur.manualPro.copy(intervalometerMode = next),
                statusBanner = if (next == IntervalometerMode.OFF) "Intervalometer OFF" else "Intervalometer • every ${next.label}"
            )
        }
    }

    fun toggleIntervalometerCapture() {
        val cur = _uiState.value.manualPro
        if (cur.intervalRunning) {
            stopIntervalometer()
            return
        }
        val mode = if (cur.intervalometerMode == IntervalometerMode.OFF) IntervalometerMode.SEC_2 else cur.intervalometerMode
        intervalometerJob?.cancel()
        _uiState.update {
            it.copy(
                manualPro = it.manualPro.copy(
                    intervalometerMode = mode,
                    intervalRunning = true,
                    intervalShotsCaptured = 0
                ),
                statusBanner = "Intervalometer running (${mode.label})"
            )
        }
        intervalometerJob = viewModelScope.launch {
            while (true) {
                capturePhoto()
                _uiState.update { s ->
                    s.copy(
                        manualPro = s.manualPro.copy(
                            intervalShotsCaptured = s.manualPro.intervalShotsCaptured + 1
                        )
                    )
                }
                delay(mode.intervalSec * 1000L)
            }
        }
    }

    fun stopIntervalometer() {
        intervalometerJob?.cancel()
        intervalometerJob = null
        val shots = _uiState.value.manualPro.intervalShotsCaptured
        _uiState.update { cur ->
            cur.copy(
                manualPro = cur.manualPro.copy(intervalRunning = false),
                statusBanner = if (shots > 0) "Intervalometer stopped ($shots shots)" else cur.statusBanner
            )
        }
    }

    fun cycleMicGainPreset() {
        val entries = MicGainPreset.entries
        val cur = _uiState.value.manualPro.micGainPreset
        val next = entries[(entries.indexOf(cur) + 1) % entries.size]
        _uiState.update {
            it.copy(
                manualPro = it.manualPro.copy(micGainPreset = next),
                statusBanner = "Mic Gain ${next.label}"
            )
        }
    }

    fun toggleHeadphoneMonitor() {
        _uiState.update { cur ->
            val next = !cur.manualPro.headphoneMonitorEnabled
            cur.copy(
                manualPro = cur.manualPro.copy(headphoneMonitorEnabled = next),
                statusBanner = if (next) "Headphone Audio Monitor ON" else "Headphone Monitor OFF"
            )
        }
    }

    fun markGoodTakeShot() {
        val cur = _uiState.value
        if (cur.recordingPhase != RecordingPhase.RECORDING && cur.recordingPhase != RecordingPhase.PAUSED) return
        val markMs = if (recordingStartElapsedMs > 0L) {
            (android.os.SystemClock.elapsedRealtime() - recordingStartElapsedMs).coerceAtLeast(0L)
        } else {
            cur.recordingDurationMs
        }
        val nextMarkers = cur.activeRecordingMarkersMs + markMs
        _uiState.update {
            it.copy(
                activeRecordingMarkersMs = nextMarkers,
                statusBanner = "Good Take marked @ ${markMs / 1000}s (#${nextMarkers.size})"
            )
        }
    }

    fun importShotListNoteToStoryboard(title: String, lines: List<String>) {
        val cleaned = lines.map {
            it.replace(Regex("^\\s*[-*]?\\s*\\[[ xX]?]\\s*"), "").trim()
        }.filter { it.isNotBlank() }
        if (cleaned.isEmpty()) return
        val specs = cleaned.mapIndexed { idx, line ->
            Triple("Shot ${idx + 1}: ${line.take(28)}", line, 8)
        }
        loadStoryboardTemplate(title.ifBlank { "Shot List" }, specs)
    }

    fun openMultipleTakesInEditor(
        takes: List<RecordedTake>,
        projectName: String,
        onProjectReady: (EditorProject) -> Unit
    ) {
        if (takes.isEmpty()) return
        viewModelScope.launch {
            val first = takes.first()
            val project = recordingProcessor.buildEditorProjectFromTakes(
                projectName = projectName.ifBlank { "Camera Takes (${takes.size})" },
                takes = takes,
                aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
                resolution = if (first.height >= 2160) CameraResolution.UHD_4K else CameraResolution.FHD_1080P,
                fps = first.fps,
                notes = takes.flatMapIndexed { i, t ->
                    t.markersMs.map { m -> "Take ${i + 1} ★ @ ${m / 1000}s" }
                }.joinToString(" • ")
            )
            withContext(Dispatchers.Main) {
                onProjectReady(project)
            }
        }
    }

    fun setCaptureMode(mode: CameraCaptureMode) {
        val prev = _uiState.value
        val result = captureSettingsController.transitionCaptureMode(prev, mode)
        result.hardwareZoomToApply?.let { cameraController.setZoomRatio(it) }
        val next = result.nextState
        if (prev.captureMode == CameraCaptureMode.PRO && mode != CameraCaptureMode.PRO) {
            _liveHistogramBins.value = emptyList()
        }
        _uiState.value = next
        if (prev.captureMode == CameraCaptureMode.DUAL && mode != CameraCaptureMode.DUAL) {
            clearFrozenPanelBitmaps()
        }
        if (prev.activeTool == CameraTool.MUSIC && next.activeTool != CameraTool.MUSIC) {
            musicSearchJob?.cancel()
            stopMusicPlayback()
        }
        trimUnusedGlPipelinesForState(next)
    }

    /**
     * Selects sensor FPS (`30`, `60`, `120`, `240`) inside Slow-Mo mode without
     * ever mutating the Video mode speed multiplier (`speedMode`).
     */
    fun selectSlowMoFps(targetFps: Int) {
        _uiState.update { cur ->
            captureSettingsController.selectSlowMoFps(cur, targetFps)
        }
    }

    fun selectStudioPortraitMode(mode: StudioPortraitMode) {
        _uiState.update {
            it.copy(
                studioPortraitMode = mode,
                statusBanner = "Studio • ${mode.label}"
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

    /**
     * Toggles the live optical Depth Map visualization (preview-only false-color depth heatmap
     * with crisp white focus-plane contour) inside Studio mode.
     */
    fun toggleDepthMapOverlay() {
        _uiState.update { cur ->
            if (!cur.captureMode.isStudioMode) return@update cur
            val next = !cur.showDepthMapOverlay
            cur.copy(
                showDepthMapOverlay = next,
                statusBanner = if (next) "Depth Map • Live" else "Depth Map • Off"
            )
        }
        trimUnusedGlPipelinesForState(_uiState.value)
    }

    fun updateDeviceTilt(degrees: Float) {
        latestRollDegrees = degrees
        _deviceTiltDegrees.value = degrees
    }

    // Tool Rail selection
    fun selectTool(tool: CameraTool?) {
        val prevTool = _uiState.value.activeTool
        var openingMusic = false
        var toggledFrames = false
        _uiState.update { cur ->
            if (tool == CameraTool.FRAMES) {
                toggledFrames = true
                val openingDeck = cur.activeTool != CameraTool.FRAMES
                cur.copy(
                    activeTool = if (openingDeck) CameraTool.FRAMES else null,
                    showSettingsSheet = false
                )
            } else {
                val next = if (cur.activeTool == tool) null else tool
                val showTeleprompter = if (tool == CameraTool.TELEPROMPTER) {
                    !cur.teleprompter.visible
                } else {
                    cur.teleprompter.visible
                }
                openingMusic = (tool == CameraTool.MUSIC && next == CameraTool.MUSIC)
                val baseNext = cur.copy(
                    activeTool = if (tool == CameraTool.TELEPROMPTER) null else next,
                    teleprompter = cur.teleprompter.copy(visible = showTeleprompter),
                    showSettingsSheet = false
                )
                if (next == CameraTool.GREEN_SCREEN && !baseNext.greenScreen.enabled) {
                    com.kimo.feature.camera.domain.model.CameraConflictGuard.resolveUpdateGreenScreen(
                        baseNext,
                        baseNext.greenScreen.copy(enabled = true)
                    )
                } else {
                    baseNext
                }
            }
        }
        val currentState = _uiState.value
        if (toggledFrames && (currentState.activeFrame.isActive || currentState.activeTool == CameraTool.FRAMES)) {
            syncLiveStampTelemetry(activeOnScreen = true)
        }
        if (prevTool == CameraTool.MUSIC && currentState.activeTool != CameraTool.MUSIC) {
            musicSearchJob?.cancel()
            stopMusicPlayback()
        }
        if (openingMusic) {
            ensureMusicCatalogLoaded()
        }
        trimUnusedGlPipelinesForState(currentState)
    }

    fun ensureMusicCatalogLoaded() {
        if (musicCatalogInitialized && _musicCatalogTracks.value.isNotEmpty()) return
        musicCatalogInitialized = true
        refreshOpenSourceMusic(
            query = _uiState.value.musicSearchQuery,
            mood = _uiState.value.musicMood,
            source = _uiState.value.musicSource
        )
    }

    fun onCameraScreenDisposed() {
        musicSearchJob?.cancel()
        zoomAnimJob?.cancel()
        rackFocusJob?.cancel()
        stopMusicPlayback()
        syncLiveAudioMeterLifecycle(activeOnScreen = false)
        syncLiveStampTelemetry(activeOnScreen = false)
        clearFrozenPanelBitmaps()
        cameraController.liveGlProcessor.trimInactivePipelines(
            keepBokeh = false,
            keepTemporalDenoise = false,
            keepMatte = false,
            keepTileFbo = false
        )
    }

    private fun trimUnusedGlPipelinesForState(state: CameraUiState) {
        val keepMatte = state.captureMode.usesDslrApertureBlur ||
            (state.greenScreen.enabled && state.greenScreen.useOfflinePersonSegmentation) ||
            (state.activeEffect.enabled && state.activeEffect.kind == CameraEffectKind.BG_BLUR)
        val keepBokeh = state.captureMode.usesDslrApertureBlur ||
            (state.activeEffect.enabled && state.activeEffect.kind == CameraEffectKind.BG_BLUR)
        val keepTemporal = state.nightBoostEnabled
        val keepTileFbo = state.activeTool == CameraTool.FILTERS ||
            state.activeTool == CameraTool.EFFECTS ||
            state.activeTool == CameraTool.FRAMES ||
            state.isDualOrMultiPanelActive
        cameraController.liveGlProcessor.trimInactivePipelines(
            keepBokeh = keepBokeh,
            keepTemporalDenoise = keepTemporal,
            keepMatte = keepMatte,
            keepTileFbo = keepTileFbo
        )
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
        _uiState.update { cur ->
            val syncedPro = if (cur.manualPro.shutterAngle180Locked) {
                val targetNs = ManualProConfig.computeShutterAngle180Ns(updated.fps)
                    .coerceIn(cur.capabilities.shutterRangeMinNs, cur.capabilities.shutterRangeMaxNs)
                cur.manualPro.copy(shutterSpeedNs = targetNs)
            } else {
                cur.manualPro
            }
            cur.copy(quality = updated, manualPro = syncedPro)
        }
        viewModelScope.launch { repository.saveQuality(updated) }
    }

    fun cycleResolution() {
        val next = captureSettingsController.nextCycledResolution(_uiState.value) ?: return
        updateQuality { it.copy(resolution = next) }
    }

    fun cycleFps() {
        val cur = _uiState.value
        val next = captureSettingsController.nextCycledFps(cur)
        if (cur.captureMode == CameraCaptureMode.SLOW_MO) {
            selectSlowMoFps(next)
        } else {
            updateQuality { it.copy(fps = next) }
        }
    }

    fun toggleHorizontalLock() {
        val nextQuality = captureSettingsController.toggleHorizontalLockQuality(_uiState.value.quality)
        updateQuality { nextQuality }
        _uiState.update {
            it.copy(statusBanner = if (nextQuality.horizontalLockEnabled) "Horizontal Lock On" else "Horizontal Lock Off")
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

    // Filters, Photographic Styles, 3D LUTs, Retouch, Effects (delegated to CameraLookController)
    fun selectFilter(filterId: String) = lookController.selectFilter(filterId)

    fun setFilterIntensity(intensity: Float) = lookController.setFilterIntensity(intensity)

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
    ) = lookController.updatePhotographicStyle(tone, color, skinProtection)

    fun resetPhotographicStyle() = lookController.resetPhotographicStyle()

    fun resetFilter() = lookController.resetFilter()

    fun selectNothingLutSlot(slot: Int) = lookController.selectNothingLutSlot(slot)

    fun setNothingLutIntensity(intensity: Float) = lookController.setNothingLutIntensity(intensity)

    fun importCubeLutUri(uri: Uri) {
        viewModelScope.launch { lookController.importCubeLutUri(appContext, uri) }
    }

    fun updateRetouch(transform: (RetouchConfig) -> RetouchConfig) = lookController.updateRetouch(transform)

    fun resetRetouch() = lookController.resetRetouch()

    fun selectEffect(kind: CameraEffectKind) {
        lookController.selectEffect(kind)
        trimUnusedGlPipelinesForState(_uiState.value)
    }

    fun toggleNightBoost() {
        val next = !_uiState.value.nightBoostEnabled
        _uiState.update {
            it.copy(
                nightBoostEnabled = next,
                statusBanner = if (next) "Night Boost On" else "Night Boost Off"
            )
        }
        cameraController.setNightBoostExposure(next, _uiState.value.exposureIndex)
        trimUnusedGlPipelinesForState(_uiState.value)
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

    fun setEffectIntensity(intensity: Float) = lookController.setEffectIntensity(intensity)

    fun resetEffect() {
        lookController.resetEffect()
        trimUnusedGlPipelinesForState(_uiState.value)
    }

    // Green Screen
    fun updateGreenScreen(transform: (GreenScreenConfig) -> GreenScreenConfig) {
        _uiState.update { cur ->
            val candidate = transform(cur.greenScreen)
            com.kimo.feature.camera.domain.model.CameraConflictGuard.resolveUpdateGreenScreen(cur, candidate)
        }
        trimUnusedGlPipelinesForState(_uiState.value)
    }

    fun updateGreenScreenSubjectTransform(scale: Float, offsetX: Float, offsetY: Float) =
        lookController.updateGreenScreenSubjectTransform(scale, offsetX, offsetY)

    fun resetGreenScreenSubjectTransform() = lookController.resetGreenScreenSubjectTransform()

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
                val isStillMode = state.isEffectiveStillCaptureMode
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
            if (_uiState.value.isEffectiveStillCaptureMode) {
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

    fun startHoldVideoRecording() {
        val state = _uiState.value
        if (state.recordingPhase != RecordingPhase.IDLE) return
        if (!state.cameraPermissionGranted) {
            _uiState.update { it.copy(errorBanner = "Camera permission is required to record.") }
            return
        }
        if (!cameraController.isVideoCaptureReady) {
            capturePhoto()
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
        _uiState.update { it.copy(isHandsFreeLocked = false) }
        beginHardwareRecording()
    }

    fun stopHoldVideoRecording(lockHandsFree: Boolean) {
        val state = _uiState.value
        if (state.recordingPhase != RecordingPhase.RECORDING && state.recordingPhase != RecordingPhase.PAUSED) return
        if (lockHandsFree) {
            _uiState.update {
                it.copy(
                    isHandsFreeLocked = true,
                    statusBanner = "Hands-free locked"
                )
            }
        } else {
            _uiState.update { it.copy(isHandsFreeLocked = false) }
            stopRecording()
        }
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
        val stamp = "${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        val photoFile = File(recordingProcessor.recordingsDirectory(), "photo_$stamp.jpg")
        val rawDngFile = if (state.quality.rawCaptureEnabled && (state.captureMode == CameraCaptureMode.PHOTO || state.captureMode == CameraCaptureMode.PORTRAIT || state.captureMode == CameraCaptureMode.PRO)) {
            File(recordingProcessor.recordingsDirectory(), "raw_$stamp.dng")
        } else null
        val secondaryDualSnap = if (state.isDualOrMultiPanelActive && state.isDualHardwareConcurrentActive) {
            cameraController.snapshotSecondaryPreviewBitmap()?.let { raw ->
                val copy = raw.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
                if (!raw.isRecycled) raw.recycle()
                copy
            }
        } else null

        val handleSavedStill: (File?, File?, Boolean, Boolean, Boolean, String?) -> Unit =
            { savedJpeg, savedDng, usedFastSnap, usedBurst, isUltraHdr, err ->
                if (useFrontScreenFlash) {
                    _uiState.update { it.copy(screenFlashActive = false) }
                }
                if (savedJpeg != null || savedDng != null) {
                    viewModelScope.launch(Dispatchers.IO) {
                        if (savedJpeg != null && !usedFastSnap) {
                            val focusPt = state.focusIndicator
                            recordingProcessor.applyCameraLookToPhotoFile(
                                photoFile = savedJpeg,
                                captureMode = state.captureMode,
                                studioMode = state.studioPortraitMode,
                                studioBlurIntensity = state.studioBlurIntensity,
                                studioCutoutBackdropHex = state.studioCutoutBackdropHex,
                                studioStageWhiteBackdrop = state.studioStageWhiteBackdrop,
                                filter = state.activeFilter,
                                filterIntensity = state.filterIntensity,
                                retouch = state.retouch,
                                photographicStyle = state.photographicStyle,
                                proLogEnabled = state.quality.colorMode == CameraColorMode.LOG,
                                anamorphicFactor = state.quality.anamorphicDeSqueeze.factor,
                                manualWbKelvin = if (state.captureMode.supportsManualDslrControls) state.manualPro.whiteBalanceKelvin else null,
                                cineMistIntensity = if (state.captureMode == CameraCaptureMode.PRO) state.manualPro.cineMistStrength.intensity else 0f,
                                focusNormX = if (state.lensFacing == CameraLensFacing.FRONT) {
                                    1f - (focusPt?.xFraction ?: 0.5f)
                                } else {
                                    focusPt?.xFraction ?: 0.5f
                                },
                                focusNormY = focusPt?.yFraction ?: 0.46f,
                                liveGlProcessor = cameraController.liveGlProcessor
                            )
                        }
                        // Sequential Multi-Panel Photobooth mode OR Full Collage + Custom Frame JPEG Bake
                        if (savedJpeg != null && (state.isDualOrMultiPanelActive || state.activeFrame.isActive)) {
                            val seqActive = state.isDualOrMultiPanelActive && state.multiPanel.sequentialCaptureEnabled
                            val panelCount = state.multiPanel.layout.panelCount
                            val seqSlot = state.multiPanel.sequentialNextSlotIndex.coerceIn(0, panelCount - 1)
                            val decoded = runCatching { android.graphics.BitmapFactory.decodeFile(savedJpeg.absolutePath) }.getOrNull()
                            if (decoded != null && seqActive && seqSlot < panelCount - 1) {
                                // Store shot for current panel and advance to next panel without exporting yet!
                                val thumbSlot = scaleBitmapMaxEdge(decoded, 1440)
                                _frozenPanelBitmaps.value = _frozenPanelBitmaps.value + (seqSlot to thumbSlot)
                                if (thumbSlot !== decoded) decoded.recycle()
                                runCatching { savedJpeg.delete() }
                                val nextSlot = seqSlot + 1
                                _uiState.update { cur ->
                                    cur.copy(
                                        multiPanel = cur.multiPanel.copy(
                                            sequentialNextSlotIndex = nextSlot,
                                            activeSlotIndex = nextSlot
                                        ),
                                        statusBanner = "Captured ${seqSlot + 1}/$panelCount — frame Panel ${nextSlot + 1}"
                                    )
                                }
                                return@launch
                            } else if (decoded != null) {
                                runCatching {
                                    var composed = decoded
                                    if (state.isDualOrMultiPanelActive) {
                                        val liveVideoFrames = mutableMapOf<Int, Bitmap>()
                                        state.multiPanel.slotCustomMedia.forEach { (slotIdx, media) ->
                                            if (media.isVideo && File(media.localPath).exists()) {
                                                val posMs = multiPanelVideoPositionsMs[slotIdx] ?: 0L
                                                val frame = runCatching {
                                                    val ret = android.media.MediaMetadataRetriever()
                                                    try {
                                                        ret.setDataSource(media.localPath)
                                                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
                                                            ret.getScaledFrameAtTime(posMs * 1_000L, android.media.MediaMetadataRetriever.OPTION_CLOSEST, 1440, 1440)
                                                        } else {
                                                            ret.getFrameAtTime(posMs * 1_000L, android.media.MediaMetadataRetriever.OPTION_CLOSEST)
                                                        }
                                                    } finally {
                                                        runCatching { ret.release() }
                                                    }
                                                }.getOrNull()
                                                if (frame != null && !frame.isRecycled) {
                                                    liveVideoFrames[slotIdx] = frame
                                                }
                                            }
                                        }
                                        val effectiveFrozen = buildMap {
                                            putAll(_frozenPanelBitmaps.value)
                                            putAll(liveVideoFrames)
                                            if (seqActive) put(seqSlot, decoded)
                                        }
                                        val multi = com.kimo.feature.camera.effects.CameraFrameBitmapRenderer.composeMultiPanelBitmap(
                                            primaryBitmap = composed,
                                            secondaryBitmap = secondaryDualSnap?.takeIf { !it.isRecycled },
                                            frozenSlotBitmaps = effectiveFrozen,
                                            panelState = state.multiPanel
                                        )
                                        liveVideoFrames.values.forEach { if (!it.isRecycled) it.recycle() }
                                        if (secondaryDualSnap != null && !secondaryDualSnap.isRecycled) {
                                            secondaryDualSnap.recycle()
                                        }
                                        if (multi !== composed) {
                                            composed.recycle()
                                            composed = multi
                                        }
                                        if (seqActive) {
                                            clearFrozenPanelBitmaps()
                                        }
                                    }
                                    if (state.activeFrame.isActive) {
                                        val tel = cameraController.dslrTelemetry.value
                                        val exif = "24mm · f/1.8 · ISO ${tel.iso} · ${tel.formattedShutterSpeed()}"
                                        val framed = com.kimo.feature.camera.effects.CameraFrameBitmapRenderer.applyFrameOverlay(
                                            source = composed,
                                            customization = state.activeFrame,
                                            stampData = state.liveStampData,
                                            exifSummary = exif
                                        )
                                        if (framed !== composed) {
                                            composed.recycle()
                                            composed = framed
                                        }
                                    }
                                    java.io.FileOutputStream(savedJpeg).use { fos ->
                                        composed.compress(android.graphics.Bitmap.CompressFormat.JPEG, 96, fos)
                                    }
                                    composed.recycle()
                                }
                            }
                        }
                        val formatPrefix = when {
                            savedDng != null && savedJpeg != null -> "RAW + JPEG"
                            savedDng != null -> "RAW (DNG)"
                            isUltraHdr -> "Ultra HDR photo"
                            usedBurst -> "Night Burst photo"
                            state.quality.colorMode == CameraColorMode.LOG -> "Pro Log photo"
                            else -> "Photo"
                        }
                        _uiState.update {
                            it.copy(
                                lastSavedThumbnailPath = savedJpeg?.absolutePath ?: it.lastSavedThumbnailPath,
                                lastSavedGalleryIsVideo = false,
                                statusBanner = if (state.quality.saveToGalleryCopy) "Saving $formatPrefix to Gallery…" else "$formatPrefix saved"
                            )
                        }
                        if (state.quality.saveToGalleryCopy) {
                            val jpegUri = savedJpeg?.let { recordingProcessor.savePhotoToNativeGallery(it) }
                            val dngUri = savedDng?.let { recordingProcessor.saveRawDngToNativeGallery(it) }
                            val primaryUri = jpegUri ?: dngUri
                            _uiState.update {
                                it.copy(
                                    lastSavedGalleryUri = primaryUri ?: it.lastSavedGalleryUri,
                                    lastSavedGalleryIsVideo = false,
                                    statusBanner = if (primaryUri != null) "$formatPrefix saved to Gallery" else "$formatPrefix saved to Studio"
                                )
                            }
                        }
                    }
                } else {
                    _uiState.update { it.copy(errorBanner = err ?: "Photo capture failed.") }
                }
            }

        val preferFullSensorStill = (state.isEffectiveStillCaptureMode && !state.greenScreen.enabled && cameraController.isImageCaptureReady) ||
            state.quality.rawCaptureEnabled ||
            state.quality.ultraHdrEnabled
        val wantNightBurstStack = state.nightBoostEnabled &&
            state.quality.burstLowLightStackEnabled &&
            (state.captureMode == CameraCaptureMode.PHOTO || state.captureMode == CameraCaptureMode.PRO) &&
            !state.quality.rawCaptureEnabled &&
            !state.quality.ultraHdrEnabled
        if (preferFullSensorStill) {
            if (wantNightBurstStack) {
                _uiState.update { it.copy(statusBanner = "Holding steady • Night Burst stacking…") }
            }
            cameraController.capturePhotoWithFormat(
                jpegFile = photoFile,
                rawDngFile = rawDngFile,
                useNightBurstStack = wantNightBurstStack
            ) { savedJpeg, savedDng, usedBurst, isUltraHdr, err ->
                handleSavedStill(savedJpeg, savedDng, false, usedBurst, isUltraHdr, err)
            }
        } else {
            cameraController.capturePhotoFastSnapAware(
                outputFile = photoFile,
                lensFacing = state.lensFacing,
                flashMode = state.flashMode,
                zoomRatio = state.zoomRatio,
                colorMode = state.quality.colorMode
            ) { savedFile, usedFastSnap, err ->
                handleSavedStill(savedFile, null, usedFastSnap, false, false, err)
            }
        }
    }

    private fun beginHardwareRecording() {
        if (!cameraController.isVideoCaptureReady) {
            _uiState.update { it.copy(statusBanner = "Preparing video camera…") }
            cameraController.ensureVideoCaptureReady { ready ->
                if (ready) {
                    startHardwareRecordingInternal()
                } else {
                    _uiState.update {
                        it.copy(
                            recordingPhase = RecordingPhase.IDLE,
                            recordingDurationMs = 0L,
                            statusBanner = null,
                            errorBanner = "Video recording is not available on this camera."
                        )
                    }
                }
            }
            return
        }
        startHardwareRecordingInternal()
    }

    private fun startHardwareRecordingInternal() {
        val state = _uiState.value
        // Yield idle AudioRecord cleanly so CameraX VideoCapture has exclusive hardware mic access
        audioLevelMonitor.stop()
        val outputFile = recordingProcessor.createNewRawRecordingFile()
        val enableAudio = state.quality.recordAudio &&
            state.audioPermissionGranted &&
            state.micAvailable &&
            !(state.music.enabled && state.music.mixMode == CameraAudioMixMode.MUSIC_ONLY)

        val useFrontScreenFlash = state.lensFacing == CameraLensFacing.FRONT &&
            (state.flashMode == CameraFlashMode.ON || state.flashMode == CameraFlashMode.TORCH)

        val maxMs = if (state.quality.maxDurationSeconds <= 0) 0L else state.quality.maxDurationSeconds * 1000L

        activeHorizonRollTrack.clear()
        recordingStartElapsedMs = android.os.SystemClock.elapsedRealtime()
        _uiState.update { it.copy(activeRecordingMarkersMs = emptyList()) }
        if (state.quality.horizontalLockEnabled) {
            activeHorizonRollTrack.recordSample(0L, latestRollDegrees, latestShakeOffsetX, latestShakeOffsetY)
        }

        cameraController.startRecording(
            outputFile = outputFile,
            withAudio = enableAudio,
            maxDurationMs = maxMs,
            onStarted = {
                soundEngine.playRecordStart()
                recordingStartElapsedMs = android.os.SystemClock.elapsedRealtime()
                _recordingStartedNonce.update { it + 1 }
                if (_uiState.value.quality.horizontalLockEnabled) {
                    activeHorizonRollTrack.clear()
                    activeHorizonRollTrack.recordSample(0L, latestRollDegrees, latestShakeOffsetX, latestShakeOffsetY)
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
                    activeHorizonRollTrack.recordSample(ms, latestRollDegrees, latestShakeOffsetX, latestShakeOffsetY)
                }
                val now = android.os.SystemClock.uptimeMillis()
                if (now - lastThermalStorageSampleMs >= 2000L) {
                    lastThermalStorageSampleMs = now
                    val storage = CameraPermissionManager.queryStorageStatus(recordingProcessor.recordingsDirectory())
                    val (thermalBanner, guardrail) = sampleThermalAndGuardrail(_uiState.value)
                    _uiState.update {
                        it.copy(
                            recordingDurationMs = ms,
                            availableStorageMb = storage.availableMb,
                            isLowStorage = storage.isLowStorage,
                            thermalWarningBanner = thermalBanner,
                            guardrailSuggestion = if (it.guardrailDismissed) null else guardrail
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
            },
            onAudioAmplitude = { amp ->
                audioLevelMonitor.updateFromRecordingAmplitude(amp)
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
        val capturedMarkers = snapshot.activeRecordingMarkersMs
        val glBakedVideo = cameraController.isVideoCaptureGlEffectActive &&
            cameraController.liveGlProcessor.didBakeVideoCaptureFrames
        val glBakedHorizon = glBakedVideo &&
            cameraController.liveGlProcessor.didBakeVideoCaptureHorizonLock
        _uiState.update { it.copy(recordingPhase = RecordingPhase.PROCESSING, activeRecordingMarkersMs = emptyList()) }
        val effectiveBakeSpeed = when (snapshot.captureMode) {
            CameraCaptureMode.SLOW_MO -> if (snapshot.slowMoTargetFps >= 120) CameraSpeedMode.SLOW_0_25X else CameraSpeedMode.SLOW_0_5X
            CameraCaptureMode.VIDEO -> snapshot.speedMode
            CameraCaptureMode.ACTION, CameraCaptureMode.PHOTO, CameraCaptureMode.PORTRAIT, CameraCaptureMode.STUDIO, CameraCaptureMode.DUAL, CameraCaptureMode.PRO -> CameraSpeedMode.NORMAL_1X
        }
        viewModelScope.launch {
            val tel = cameraController.dslrTelemetry.value
            val exif = "24mm · f/1.8 · ISO ${tel.iso} · ${tel.formattedShutterSpeed()}"
            val startEpoch = (System.currentTimeMillis() - snapshot.recordingDurationMs.coerceAtLeast(0L))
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
                    alreadyGpuBaked = glBakedVideo,
                    horizonAlreadyGpuBaked = glBakedHorizon,
                    markersMs = capturedMarkers,
                    multiPanelState = if (snapshot.isDualOrMultiPanelActive) snapshot.multiPanel else null,
                    frozenSlotBitmaps = _frozenPanelBitmaps.value,
                    activeFrame = snapshot.activeFrame.takeIf { it.isActive },
                    liveStampData = snapshot.liveStampData,
                    exifSummary = exif,
                    recordingStartEpochMs = startEpoch
                )
            }.getOrNull()

            if (take != null) {
                repository.saveRecording(take)
                _uiState.update { cur ->
                    val gallerySuffix = if (take.galleryUri != null) " • Saved to Gallery" else ""
                    val markerSuffix = if (take.markersMs.isNotEmpty()) " • ${take.markersMs.size}★" else ""
                    cur.copy(
                        recordingPhase = RecordingPhase.IDLE,
                        recordingDurationMs = 0L,
                        sessionTakes = cur.sessionTakes + take,
                        lastSavedGalleryUri = take.galleryUri ?: cur.lastSavedGalleryUri,
                        lastSavedGalleryIsVideo = true,
                        lastSavedThumbnailPath = take.thumbnailPath ?: cur.lastSavedThumbnailPath,
                        statusBanner = "Clip ${cur.sessionTakes.size + 1} saved (${take.durationMs / 1000}s)$markerSuffix$gallerySuffix"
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

    fun launchTeleprompterWithDraftText(draftText: String) {
        val cleaned = draftText.trim()
        if (cleaned.isBlank()) {
            _uiState.update {
                it.copy(teleprompter = it.teleprompter.copy(visible = true, isExpanded = true))
            }
            return
        }
        viewModelScope.launch {
            val saved = repository.upsertScript(
                TeleprompterScript(
                    id = "scr_home_draft",
                    title = "Home Script",
                    body = cleaned,
                    category = "Creator Draft"
                )
            )
            _uiState.update { cur ->
                val targetMode = if (cur.captureMode.isStillCaptureMode) CameraCaptureMode.VIDEO else cur.captureMode
                cur.copy(
                    captureMode = targetMode,
                    activeScriptId = saved.id,
                    teleprompter = cur.teleprompter.copy(visible = true, isExpanded = true),
                    statusBanner = "Script ready in Teleprompter"
                )
            }
        }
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
        stampClockJob?.cancel()
        zoomAnimJob?.cancel()
        rackFocusJob?.cancel()
        intervalometerJob?.cancel()
        musicSearchJob?.cancel()
        stopMusicPlayback()
        audioLevelMonitor.stop()
        locationProvider.release()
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
