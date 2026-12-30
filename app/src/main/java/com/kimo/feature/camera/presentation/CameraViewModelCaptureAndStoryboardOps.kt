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

/**
 * Extracted teleprompter/script, capture/recording pipeline, session takes, storyboard & preset ops from [CameraViewModel].
 */

internal fun CameraViewModel.updateTeleprompterImpl(transform: (TeleprompterConfig) -> TeleprompterConfig) {
    val updated = transform(_uiState.value.teleprompter)
    _uiState.update { it.copy(teleprompter = updated) }
    viewModelScope.launch { repository.saveTeleprompter(updated) }
}

internal fun CameraViewModel.setTeleprompterScrollingImpl(scrolling: Boolean) {
    _uiState.update { it.copy(teleprompterScrolling = scrolling) }
}

internal fun CameraViewModel.resetTeleprompterScrollImpl() {
    _uiState.update {
        it.copy(
            teleprompterScrolling = false,
            teleprompterScrollResetNonce = it.teleprompterScrollResetNonce + 1
        )
    }
}

internal fun CameraViewModel.selectScriptImpl(scriptId: String) {
    _uiState.update { it.copy(activeScriptId = scriptId) }
    viewModelScope.launch { repository.saveLastActiveScriptId(scriptId) }
}

internal fun CameraViewModel.saveScriptImpl(title: String, body: String, category: String, scriptId: String?) {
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

internal fun CameraViewModel.deleteScriptImpl(scriptId: String) {
    viewModelScope.launch { repository.deleteScript(scriptId) }
}

internal fun CameraViewModel.importScriptFromUriImpl(uri: Uri) {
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

internal fun CameraViewModel.setVoiceFollowingListeningImpl(listening: Boolean) {
    _uiState.update { it.copy(voiceFollowingListening = listening) }
}

internal fun CameraViewModel.onRecordButtonTappedImpl(onTickHaptic: () -> Unit) {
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

internal fun CameraViewModel.startCountdownThenCaptureImpl(seconds: Int, onTickHaptic: () -> Unit) {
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

internal fun CameraViewModel.cancelCountdownImpl() {
    countdownJob?.cancel()
    countdownJob = null
    _uiState.update { it.copy(recordingPhase = RecordingPhase.IDLE, countdownRemainingSec = 0) }
}

internal fun CameraViewModel.playCountdownBeepImpl(isFinal: Boolean) {
    soundEngine.playCountdownBeep(isFinal)
}

internal fun CameraViewModel.startHoldVideoRecordingImpl() {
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

internal fun CameraViewModel.stopHoldVideoRecordingImpl(lockHandsFree: Boolean) {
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

internal fun CameraViewModel.capturePhotoImpl() {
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

internal fun CameraViewModel.beginHardwareRecordingImpl() {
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

internal fun CameraViewModel.startHardwareRecordingInternalImpl() {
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

internal fun CameraViewModel.togglePauseResumeRecordingImpl() {
    when (_uiState.value.recordingPhase) {
        RecordingPhase.RECORDING -> cameraController.pauseRecording()
        RecordingPhase.PAUSED -> cameraController.resumeRecording()
        else -> Unit
    }
}

internal fun CameraViewModel.stopRecordingImpl() {
    soundEngine.playRecordStop()
    cameraController.stopRecording()
}

internal fun CameraViewModel.finalizeRecordedFileImpl(rawFile: File) {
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

internal fun CameraViewModel.deleteSessionTakeImpl(takeId: String) {
    val take = _uiState.value.sessionTakes.firstOrNull { it.id == takeId } ?: return
    _uiState.update { cur -> cur.copy(sessionTakes = cur.sessionTakes.filterNot { it.id == takeId }) }
    viewModelScope.launch(Dispatchers.IO) {
        runCatching { File(take.filePath).delete() }
        take.thumbnailPath?.let { runCatching { File(it).delete() } }
        repository.deleteRecording(takeId)
    }
}

internal fun CameraViewModel.retakeLastClipImpl() {
    val last = _uiState.value.sessionTakes.lastOrNull() ?: return
    deleteSessionTake(last.id)
    _uiState.update { it.copy(showClipReviewSheet = false, statusBanner = "Last take discarded. Ready to retake.") }
}

internal fun CameraViewModel.reorderSessionTakeImpl(fromIndex: Int, toIndex: Int) {
    _uiState.update { cur ->
        if (fromIndex !in cur.sessionTakes.indices || toIndex !in cur.sessionTakes.indices) return@update cur
        val mutable = cur.sessionTakes.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        cur.copy(sessionTakes = mutable)
    }
}

internal fun CameraViewModel.trimSessionTakeImpl(takeId: String, trimStartMs: Long, trimEndMs: Long) {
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

internal fun CameraViewModel.openTakesInFullEditorImpl(onProjectReady: (EditorProject) -> Unit) {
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

internal fun CameraViewModel.addStoryboardSceneImpl(title: String, notes: String, scriptText: String, instructions: String, durationSec: Int) {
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

internal fun CameraViewModel.toggleStoryboardSceneCompleteImpl(scene: StoryboardScene) {
    viewModelScope.launch {
        repository.upsertStoryboardScene(scene.copy(isCompleted = !scene.isCompleted))
    }
}

internal fun CameraViewModel.moveStoryboardSceneImpl(fromIndex: Int, toIndex: Int) {
    val list = _uiState.value.storyboardScenes.toMutableList()
    if (fromIndex !in list.indices || toIndex !in list.indices) return
    val item = list.removeAt(fromIndex)
    list.add(toIndex, item)
    viewModelScope.launch { repository.reorderStoryboardScenes(list) }
}

internal fun CameraViewModel.deleteStoryboardSceneImpl(id: String) {
    viewModelScope.launch { repository.deleteStoryboardScene(id) }
}

internal fun CameraViewModel.loadSceneIntoTeleprompterImpl(scene: StoryboardScene) {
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

internal fun CameraViewModel.openScriptInTeleprompterImpl(scriptId: String) {
    _uiState.update {
        it.copy(
            activeScriptId = scriptId,
            teleprompter = it.teleprompter.copy(visible = true, isExpanded = true)
        )
    }
    viewModelScope.launch { repository.saveLastActiveScriptId(scriptId) }
}

internal fun CameraViewModel.launchTeleprompterWithDraftTextImpl(draftText: String) {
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

internal fun CameraViewModel.applyRecordingPresetImpl(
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

internal fun CameraViewModel.loadStoryboardTemplateImpl(templateTitle: String, sceneSpecs: List<Triple<String, String, Int>>) {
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

internal fun CameraViewModel.openSavedTakeInEditorImpl(take: RecordedTake, onProjectReady: (EditorProject) -> Unit) {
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
