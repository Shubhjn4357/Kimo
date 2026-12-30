package com.kimo.features

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kimo.application.KimoContainer
import com.kimo.core.ai.AiAnalysisMode
import com.kimo.core.ai.AiAnalysisUiState
import com.kimo.core.ai.MediaAnalysisResult
import com.kimo.core.ai.ModelDownloadProgress
import com.kimo.core.ai.SmartClipSuggestion
import com.kimo.core.asr.AsrEngineMode
import com.kimo.core.asr.AsrLanguage
import com.kimo.core.asr.AsrUiState
import com.kimo.core.asr.SubtitleFormatter
import com.kimo.core.audio.AudioExtractionManager
import com.kimo.core.audio.AudioExtractionOutcome
import com.kimo.core.audio.OfflineTtsVoiceoverEngine
import com.kimo.core.audio.VoiceoverLanguage
import com.kimo.core.audio.VoiceoverUiState
import com.kimo.core.database.AccentPalette
import com.kimo.core.database.AppSettings
import com.kimo.core.database.ModelRegistryEntity
import com.kimo.core.database.ProjectEntity
import com.kimo.core.database.ThemeMode
import com.kimo.core.export.DeviceCodecProfile
import com.kimo.core.export.ExportRenderProfile
import com.kimo.core.export.ExportState
import com.kimo.core.media.AutoClipPipelineEngine
import com.kimo.core.media.GrantedStorageFolder
import com.kimo.core.media.MediaImportEngine
import com.kimo.core.media.StagedMediaItem
import com.kimo.core.media.UploadActionMode
import com.kimo.core.media.UploadProcessingState
import com.kimo.core.color.ColorGradingEngine
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.BrandKitSpec
import com.kimo.core.model.ChromaKeySpec
import com.kimo.core.model.ClipBlendMode
import com.kimo.core.model.ClipCutoutSpec
import com.kimo.core.model.ClipTransitionSpec
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.VideoMaskSpec
import com.kimo.core.model.CreationMode
import com.kimo.core.model.CustomColorPreset
import com.kimo.core.model.EasingSpec
import com.kimo.core.model.EasingType
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.ImageMaskShape
import com.kimo.core.model.KenBurnsPreset
import com.kimo.core.model.Keyframe
import com.kimo.core.model.KeyframeButtonState
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.LocalModelSpec
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.ModelCategory
import com.kimo.core.model.ModelInstallStatus
import com.kimo.core.model.MotionTemplatePreset
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.ProjectLinkSpec
import com.kimo.core.model.ScreenDemoSpec
import com.kimo.core.model.ScreenDemoTapEvent
import com.kimo.core.model.ScreenDemoWallpaperPreset
import com.kimo.core.model.ScreenDemoZoomRegion
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.SubtitleStyleSpec
import com.kimo.core.model.TextOverlayMotion
import com.kimo.core.model.TextOverlayStyleSpec
import com.kimo.core.model.TrackType
import com.kimo.core.model.TransformSpec
import com.kimo.core.model.VoiceCharacterPreset
import com.kimo.core.screendemo.ScreenDemoEngine
import com.kimo.core.motion.MotionCurveEvaluator
import com.kimo.core.motion.MotionPresetEngine
import com.kimo.core.motion.MotionPresetId
import com.kimo.core.motion.MotionRecipeCatalog
import com.kimo.core.motion.MotionRecipeEngine
import com.kimo.core.motion.VisualEffectPresetId
import com.kimo.core.storage.ProjectRecoveryDraft
import com.kimo.core.subtitles.SubtitleStyleEngine
import com.kimo.core.subtitles.SubtitleTemplatePreset
import com.kimo.core.timeline.EditHistoryEntry
import com.kimo.core.timeline.TimelineCommandStack
import com.kimo.core.timeline.TimelineEngine
import com.kimo.core.translation.SubtitleDisplayMode
import com.kimo.core.translation.TranslationEngineMode
import com.kimo.core.translation.TranslationLanguage
import com.kimo.core.translation.TranslationUiState
import com.kimo.design.components.StudioNotificationType
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch


/**
 * Extracted Phase 5 & Copilot ops (compound/nested clips, slip/slide trimming, screen demo zooms/taps, AI Copilot & Barsol editorial pipeline) from [MainViewModel].
 */

internal fun MainViewModel.setTimelineTrimModeImpl(mode: com.kimo.core.model.TimelineTrimMode) {
    if (_timelineTrimMode.value == mode) return
    clearSlipPreview()
    clearSlidePreview()
    _timelineTrimMode.value = mode
    val hint = when (mode) {
        com.kimo.core.model.TimelineTrimMode.NORMAL -> "Normal trim & move mode"
        com.kimo.core.model.TimelineTrimMode.SLIP -> "Slip mode — drag clip to shift in/out source frame"
        com.kimo.core.model.TimelineTrimMode.SLIDE -> "Slide mode — drag clip between neighbors"
    }
    showStudioNotification(hint, StudioNotificationType.INFO)
}

internal fun MainViewModel.setCompoundMultiSelectModeImpl(enabled: Boolean) {
    _isCompoundMultiSelectMode.value = enabled
    if (!enabled) {
        _multiSelectedClipIds.value = emptySet()
    } else {
        val currentSel = _selectedClipId.value
        if (currentSel != null) {
            _multiSelectedClipIds.value = setOf(currentSel)
        }
    }
}

internal fun MainViewModel.toggleMultiSelectClipIdImpl(clipId: String) {
    val current = _multiSelectedClipIds.value
    _multiSelectedClipIds.value = if (clipId in current) current - clipId else current + clipId
}

internal fun MainViewModel.createCompoundFromMultiSelectionImpl(name: String?) {
    val rootBefore = currentRootProject() ?: return
    val current = currentScopedProject() ?: return
    val selected = _multiSelectedClipIds.value.ifEmpty {
        listOfNotNull(_selectedClipId.value).toSet()
    }
    if (selected.isEmpty()) {
        showStudioNotification("Select at least 1 clip to create a Compound Clip.", StudioNotificationType.WARNING)
        return
    }
    val result = TimelineEngine.createCompoundClip(
        project = current,
        selectedClipIds = selected,
        name = name
    )
    if (result == null) {
        showStudioNotification("Could not group selected clips into a Compound Clip.", StudioNotificationType.WARNING)
        return
    }
    commitScopedMutation(
        rootBefore = rootBefore,
        updatedScoped = result.project,
        undoLabel = "Create Compound Clip",
        immediateSave = true
    )
    _isCompoundMultiSelectMode.value = false
    _multiSelectedClipIds.value = emptySet()
    _selectedTrackId.value = result.compoundTrackId
    _selectedClipId.value = result.compoundClipId
    val createdName = result.project.compoundClips
        .firstOrNull { it.id == result.compoundSpecId }?.name ?: "Compound Clip"
    showStudioNotification("Created \"$createdName\". Double-tap to edit inside.", StudioNotificationType.SUCCESS)
}

internal fun MainViewModel.enterCompoundClipImpl(trackId: String, clipId: String) {
    val root = currentRootProject() ?: return
    val scoped = currentScopedProject() ?: return
    val clip = scoped.tracks.firstOrNull { it.id == trackId }
        ?.clips?.firstOrNull { it.id == clipId }
        ?: return
    val specId = clip.compoundSpecId ?: return
    val spec = root.compoundClips.firstOrNull { it.id == specId } ?: return
    clearSlipPreview()
    clearSlidePreview()
    _isCompoundMultiSelectMode.value = false
    _multiSelectedClipIds.value = emptySet()
    _selectedTrackId.value = null
    _selectedClipId.value = null
    _compoundEditPath.value = _compoundEditPath.value + specId
    showStudioNotification("Editing inside \"${spec.name}\".", StudioNotificationType.INFO)
}

internal fun MainViewModel.popCompoundEditPathImpl() {
    val path = _compoundEditPath.value
    if (path.isEmpty()) return
    clearSlipPreview()
    clearSlidePreview()
    _isCompoundMultiSelectMode.value = false
    _multiSelectedClipIds.value = emptySet()
    _selectedTrackId.value = null
    _selectedClipId.value = null
    _compoundEditPath.value = path.dropLast(1)
}

internal fun MainViewModel.jumpToCompoundLevelImpl(levelIndex: Int) {
    val path = _compoundEditPath.value
    if (path.isEmpty()) return
    clearSlipPreview()
    clearSlidePreview()
    _isCompoundMultiSelectMode.value = false
    _multiSelectedClipIds.value = emptySet()
    _selectedTrackId.value = null
    _selectedClipId.value = null
    _compoundEditPath.value = if (levelIndex < 0) emptyList() else path.take(levelIndex + 1)
}

internal fun MainViewModel.ungroupCompoundClipImpl(trackId: String, clipId: String) {
    val rootBefore = currentRootProject() ?: return
    val current = currentScopedProject() ?: return
    val track = current.tracks.firstOrNull { it.id == trackId } ?: return
    if (track.locked) {
        showStudioNotification("${track.name} is locked.", StudioNotificationType.WARNING)
        return
    }
    val updated = TimelineEngine.ungroupCompoundClip(current, trackId, clipId)
    if (updated == current) {
        showStudioNotification("Select a Compound Clip to ungroup.", StudioNotificationType.INFO)
        return
    }
    commitScopedMutation(
        rootBefore = rootBefore,
        updatedScoped = updated,
        undoLabel = "Ungroup Compound Clip",
        immediateSave = true
    )
    _selectedTrackId.value = null
    _selectedClipId.value = null
    showStudioNotification("Compound Clip ungrouped back to tracks.", StudioNotificationType.SUCCESS)
}

internal fun MainViewModel.ungroupActiveCompoundScopeImpl() {
    val activeSpecId = _compoundEditPath.value.lastOrNull() ?: return
    popCompoundEditPath()
    val parentScoped = currentScopedProject() ?: return
    var outerTrackId: String? = null
    var outerClipId: String? = null
    for (track in parentScoped.tracks) {
        val match = track.clips.firstOrNull { it.compoundSpecId == activeSpecId }
        if (match != null) {
            outerTrackId = track.id
            outerClipId = match.id
            break
        }
    }
    if (outerTrackId != null && outerClipId != null) {
        ungroupCompoundClip(outerTrackId, outerClipId)
    }
}

internal fun MainViewModel.previewSlipClipWindowImpl(trackId: String, clipId: String, deltaUs: Long) {
    val scoped = currentScopedProject() ?: return
    val preview = TimelineEngine.computeSlipWindowPreview(
        project = scoped,
        trackId = trackId,
        clipId = clipId,
        rawDeltaUs = deltaUs
    )
    _slipPreviewState.value = preview
}

internal fun MainViewModel.commitSlipClipWindowImpl(trackId: String, clipId: String, deltaUs: Long) {
    val preview = _slipPreviewState.value
    _slipPreviewState.value = null
    val rootBefore = currentRootProject() ?: return
    val scoped = currentScopedProject() ?: return
    val track = scoped.tracks.firstOrNull { it.id == trackId } ?: return
    if (track.locked) {
        showStudioNotification("${track.name} is locked.", StudioNotificationType.WARNING)
        return
    }
    val finalDeltaUs = preview?.deltaUs ?: deltaUs
    val updated = TimelineEngine.slipClipSourceWindow(
        project = scoped,
        trackId = trackId,
        clipId = clipId,
        deltaUs = finalDeltaUs
    )
    if (updated != scoped) {
        commitScopedMutation(
            rootBefore = rootBefore,
            updatedScoped = updated,
            undoLabel = "Slip Clip",
            immediateSave = true
        )
    }
}

internal fun MainViewModel.clearSlipPreviewImpl() {
    _slipPreviewState.value = null
}

internal fun MainViewModel.previewSlideClipBetweenNeighborsImpl(trackId: String, clipId: String, deltaUs: Long) {
    val baselineRoot = slideDragBaselineRoot ?: currentRootProject()?.also { slideDragBaselineRoot = it } ?: return
    val baselineScoped = slideDragBaselineScoped ?: currentScopedProject()?.also { slideDragBaselineScoped = it } ?: return
    val track = baselineScoped.tracks.firstOrNull { it.id == trackId } ?: return
    if (track.locked) return
    val (updatedScoped, preview) = TimelineEngine.slideClipBetweenNeighbors(
        project = baselineScoped,
        trackId = trackId,
        clipId = clipId,
        rawDeltaUs = deltaUs
    )
    _slidePreviewState.value = preview
    commitScopedMutation(
        rootBefore = baselineRoot,
        updatedScoped = updatedScoped,
        undoLabel = null,
        persistSave = false
    )
}

internal fun MainViewModel.commitSlideClipBetweenNeighborsImpl(trackId: String, clipId: String, deltaUs: Long) {
    val baselineRoot = slideDragBaselineRoot ?: currentRootProject() ?: return
    val baselineScoped = slideDragBaselineScoped ?: currentScopedProject() ?: return
    slideDragBaselineRoot = null
    slideDragBaselineScoped = null
    _slidePreviewState.value = null
    val track = baselineScoped.tracks.firstOrNull { it.id == trackId } ?: return
    if (track.locked) {
        _activeProjectState.value = ProjectLoadState.Ready(baselineRoot)
        showStudioNotification("${track.name} is locked.", StudioNotificationType.WARNING)
        return
    }
    val (updatedScoped, _) = TimelineEngine.slideClipBetweenNeighbors(
        project = baselineScoped,
        trackId = trackId,
        clipId = clipId,
        rawDeltaUs = deltaUs
    )
    if (updatedScoped != baselineScoped) {
        commitScopedMutation(
            rootBefore = baselineRoot,
            updatedScoped = updatedScoped,
            undoLabel = "Slide Clip",
            immediateSave = true
        )
    } else {
        _activeProjectState.value = ProjectLoadState.Ready(baselineRoot)
    }
}

internal fun MainViewModel.clearSlidePreviewImpl() {
    val baselineRoot = slideDragBaselineRoot
    slideDragBaselineRoot = null
    slideDragBaselineScoped = null
    _slidePreviewState.value = null
    if (baselineRoot != null) {
        _activeProjectState.value = ProjectLoadState.Ready(baselineRoot)
    }
}

internal fun MainViewModel.resetSelectedClipMotionImpl() {
    val rootBefore = currentRootProject() ?: return
    val current = currentScopedProject() ?: return
    val (trackId, clipId) = resolveTargetVisualClip(current) ?: return
    val updated = current.copy(
        tracks = current.tracks.map { track ->
            if (track.id != trackId) track
            else track.copy(
                clips = track.clips.map { clip ->
                    if (clip.id != clipId) clip
                    else clip.copy(
                        keyframes = emptyList(),
                        motionRecipeId = null,
                        kenBurnsPreset = KenBurnsPreset.NONE,
                        inTransition = ClipTransitionSpec(),
                        outTransition = ClipTransitionSpec()
                    )
                }
            )
        }
    )
    if (updated != current) {
        commitScopedMutation(
            rootBefore = rootBefore,
            updatedScoped = updated,
            undoLabel = "Reset Motion",
            immediateSave = true
        )
        showStudioNotification("Animation & keyframes cleared on layer.", StudioNotificationType.INFO)
    }
}

internal fun MainViewModel.updateProjectScreenDemoImpl(spec: ScreenDemoSpec, commitUndo: Boolean) {
    val rootBefore = currentRootProject() ?: return
    val current = currentScopedProject() ?: return
    val updated = current.copy(screenDemo = spec)
    if (updated != current) {
        commitScopedMutation(
            rootBefore = rootBefore,
            updatedScoped = updated,
            undoLabel = "Screen Demo",
            continuousUndo = !commitUndo,
            immediateSave = commitUndo
        )
    }
}

internal fun MainViewModel.autoGenerateScreenDemoZoomsImpl() {
    val rootBefore = currentRootProject() ?: return
    val current = currentScopedProject() ?: return
    val (regions, taps) = ScreenDemoEngine.generateAutoZoomRegions(
        durationUs = current.durationUs.coerceAtLeast(3_000_000L),
        existingTaps = current.screenDemo.tapEvents
    )
    val nextSpec = current.screenDemo.copy(
        enabled = true,
        wallpaperPreset = if (current.screenDemo.wallpaperPreset == ScreenDemoWallpaperPreset.NONE) {
            ScreenDemoWallpaperPreset.AURORA_MIST
        } else {
            current.screenDemo.wallpaperPreset
        },
        zoomRegions = regions,
        tapEvents = taps
    )
    commitScopedMutation(
        rootBefore = rootBefore,
        updatedScoped = current.copy(screenDemo = nextSpec),
        undoLabel = "Auto-Zooms",
        immediateSave = true
    )
    showStudioNotification("Generated ${regions.size} smooth auto-zoom region(s).", StudioNotificationType.SUCCESS)
}

internal fun MainViewModel.addScreenDemoZoomAtPlayheadImpl(
    playheadUs: Long,
    focusX: Float,
    focusY: Float) {
    val rootBefore = currentRootProject() ?: return
    val current = currentScopedProject() ?: return
    val durUs = current.durationUs.coerceAtLeast(2_500_000L)
    val startUs = (playheadUs - 350_000L).coerceIn(0L, (durUs - 1_200_000L).coerceAtLeast(0L))
    val endUs = (startUs + 2_200_000L).coerceAtMost(durUs)
    val newRegion = ScreenDemoZoomRegion(
        id = "zoom_${UUID.randomUUID().toString().take(8)}",
        startUs = startUs,
        endUs = endUs,
        scale = 1.85f,
        focusX = focusX.coerceIn(0.08f, 0.92f),
        focusY = focusY.coerceIn(0.08f, 0.92f),
        label = "Zoom ${current.screenDemo.zoomRegions.size + 1}"
    )
    val nextRegions = (current.screenDemo.zoomRegions + newRegion).sortedBy { it.startUs }
    val nextSpec = current.screenDemo.copy(
        enabled = true,
        wallpaperPreset = if (current.screenDemo.wallpaperPreset == ScreenDemoWallpaperPreset.NONE) {
            ScreenDemoWallpaperPreset.AURORA_MIST
        } else {
            current.screenDemo.wallpaperPreset
        },
        zoomRegions = nextRegions
    )
    commitScopedMutation(
        rootBefore = rootBefore,
        updatedScoped = current.copy(screenDemo = nextSpec),
        undoLabel = "Add Zoom Region",
        immediateSave = true
    )
    showStudioNotification("Zoom region added at playhead.", StudioNotificationType.SUCCESS)
}

internal fun MainViewModel.addScreenDemoTapAtPlayheadImpl(
    playheadUs: Long,
    x: Float,
    y: Float) {
    val rootBefore = currentRootProject() ?: return
    val current = currentScopedProject() ?: return
    val newTap = ScreenDemoTapEvent(
        id = "tap_${UUID.randomUUID().toString().take(8)}",
        timeUs = playheadUs.coerceAtLeast(0L),
        x = x.coerceIn(0.04f, 0.96f),
        y = y.coerceIn(0.04f, 0.96f)
    )
    val nextTaps = (current.screenDemo.tapEvents + newTap).sortedBy { it.timeUs }
    val nextSpec = current.screenDemo.copy(
        enabled = true,
        cursorEnabled = true,
        tapEvents = nextTaps
    )
    commitScopedMutation(
        rootBefore = rootBefore,
        updatedScoped = current.copy(screenDemo = nextSpec),
        undoLabel = "Add Tap Highlight",
        immediateSave = true
    )
    showStudioNotification("Tap highlight placed at playhead.", StudioNotificationType.INFO)
}

internal fun MainViewModel.pickScreenDemoFocusAtPlayheadImpl(
    playheadUs: Long,
    focusX: Float,
    focusY: Float
) {
    val rootBefore = currentRootProject() ?: return
    val current = currentScopedProject() ?: return
    val clampedX = focusX.coerceIn(0.06f, 0.94f)
    val clampedY = focusY.coerceIn(0.06f, 0.94f)
    val existingIdx = current.screenDemo.zoomRegions.indexOfFirst {
        playheadUs in it.startUs..it.endUs
    }
    val nextZooms = if (existingIdx >= 0) {
        current.screenDemo.zoomRegions.mapIndexed { idx, r ->
            if (idx == existingIdx) r.copy(focusX = clampedX, focusY = clampedY) else r
        }
    } else {
        val durUs = current.durationUs.coerceAtLeast(2_500_000L)
        val startUs = (playheadUs - 350_000L).coerceIn(0L, (durUs - 1_200_000L).coerceAtLeast(0L))
        val endUs = (startUs + 2_200_000L).coerceAtMost(durUs)
        (current.screenDemo.zoomRegions + ScreenDemoZoomRegion(
            id = "zoom_${UUID.randomUUID().toString().take(8)}",
            startUs = startUs,
            endUs = endUs,
            scale = 1.9f,
            focusX = clampedX,
            focusY = clampedY,
            label = "Focus ${current.screenDemo.zoomRegions.size + 1}"
        )).sortedBy { it.startUs }
    }
    val tap = ScreenDemoTapEvent(
        id = "tap_${UUID.randomUUID().toString().take(8)}",
        timeUs = playheadUs.coerceAtLeast(0L),
        x = clampedX,
        y = clampedY
    )
    val nextSpec = current.screenDemo.copy(
        enabled = true,
        cursorEnabled = true,
        zoomRegions = nextZooms,
        tapEvents = (current.screenDemo.tapEvents + tap).sortedBy { it.timeUs }
    )
    commitScopedMutation(
        rootBefore = rootBefore,
        updatedScoped = current.copy(screenDemo = nextSpec),
        undoLabel = "Aim Demo Focus",
        immediateSave = true
    )
    showStudioNotification("Zoom focus & tap ripple aimed.", StudioNotificationType.SUCCESS)
}

internal fun MainViewModel.importRecordedScreenDemoImpl(
    filePath: String,
    width: Int,
    height: Int,
    durationMs: Long,
    applyDemoFraming: Boolean,
    onOpened: (String) -> Unit
) {
    val recordingFile = File(filePath)
    if (!recordingFile.exists() || recordingFile.length() <= 0L) {
        showStudioNotification("Screen recording file could not be loaded.", StudioNotificationType.WARNING)
        return
    }
    viewModelScope.launch {
        _isImportingMedia.value = true
        try {
            val currentSettings = settings.value
            val stagedUri = Uri.fromFile(recordingFile)
            val importedAsset = withContext(container.dispatchers.io) {
                val staged = container.mediaImportEngine.inspectUriForStaging(stagedUri)
                    ?: return@withContext null
                container.mediaImportEngine.materializeAsset(staged)?.copy(
                    displayName = "Screen Demo ${java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date())}"
                )
            }
            if (importedAsset == null) {
                showStudioNotification("Failed to prepare screen recording.", StudioNotificationType.WARNING)
                return@launch
            }
            val aspect = when {
                applyDemoFraming -> AspectRatioPreset.LANDSCAPE_16_9
                width > height -> AspectRatioPreset.LANDSCAPE_16_9
                else -> AspectRatioPreset.PORTRAIT_9_16
            }
            val created = container.projectRepository.createProject(
                name = "Screen Demo",
                notes = "",
                creationMode = CreationMode.VIDEO_EDIT,
                aspectRatio = aspect,
                resolution = ExportResolution.FHD_1080P,
                noiseCleanEnabled = currentSettings.defaultNoiseCleanEnabled,
                noiseCleanPreset = currentSettings.defaultNoiseCleanPreset,
                presetId = null
            )
            val populated = MediaImportEngine.applyImportedAssetsToProject(
                project = created,
                newAssets = listOf(importedAsset),
                autoEditMode = false,
                noiseCleanPreset = currentSettings.defaultNoiseCleanPreset
            )
            val effectiveDurUs = populated.durationUs.coerceAtLeast(durationMs * 1000L).coerceAtLeast(3_000_000L)
            val (autoZooms, autoTaps) = if (applyDemoFraming) {
                ScreenDemoEngine.generateAutoZoomRegions(effectiveDurUs)
            } else {
                emptyList<ScreenDemoZoomRegion>() to emptyList()
            }
            val finalProject = populated.copy(
                screenDemo = if (applyDemoFraming) {
                    ScreenDemoSpec(
                        enabled = true,
                        wallpaperPreset = ScreenDemoWallpaperPreset.AURORA_MIST,
                        paddingFraction = 0.09f,
                        cornerRadiusDp = 22f,
                        shadowElevation = 0.58f,
                        showDeviceBezel = true,
                        motionBlurStrength = 0.65f,
                        cursorEnabled = true,
                        zoomRegions = autoZooms,
                        tapEvents = autoTaps
                    )
                } else {
                    ScreenDemoSpec()
                }
            )
            container.projectRepository.saveProject(finalProject)
            resetEditorSession(finalProject)
            refreshAssetsAndThumbnails(finalProject)
            scheduleAudioExtractionAndWaveforms(finalProject.id)
            enqueueProxyGenerationForProject(finalProject.id)
            onOpened(finalProject.id)
        } catch (err: Throwable) {
            if (err is CancellationException) throw err
            showStudioNotification(err.localizedMessage ?: "Failed to open screen recording.", StudioNotificationType.WARNING)
        } finally {
            _isImportingMedia.value = false
        }
    }
}

internal fun MainViewModel.sendCopilotPromptImpl(prompt: String) {
    val cleanPrompt = prompt.trim()
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    if (cleanPrompt.isEmpty()) return

    val userMsg = com.kimo.features.studio.StudioCopilotChatMessage(
        id = "u_${System.currentTimeMillis()}",
        role = com.kimo.features.studio.CopilotMessageRole.USER,
        text = cleanPrompt
    )
    _copilotState.update { cur ->
        cur.copy(
            isWorking = true,
            activeStatusText = "Inspecting frames & planning edits…",
            messages = cur.messages + userMsg,
            livePills = emptyList()
        )
    }

    activeCopilotJob?.cancel()
    activeCopilotJob = viewModelScope.launch {
        try {
            val outcome = withContext(container.dispatchers.default) {
                container.kimoCopilotOrchestrator.runCopilotTurn(
                    userMessage = cleanPrompt,
                    project = current,
                    manifest = _copilotState.value.lastManifest,
                    waveformsByKey = _waveformsByKey.value,
                    onStatus = { status ->
                        _copilotState.update { it.copy(activeStatusText = status) }
                    },
                    onToolPillEmitted = { pill ->
                        _copilotState.update { it.copy(livePills = it.livePills + pill) }
                    }
                )
            }
            if (outcome.updatedProject != current) {
                applySmartProjectEdit(outcome.updatedProject, "Copilot: ${cleanPrompt.take(28)}")
            }
            val replyMsg = com.kimo.features.studio.StudioCopilotChatMessage(
                id = "a_${System.currentTimeMillis()}",
                role = com.kimo.features.studio.CopilotMessageRole.ASSISTANT,
                text = outcome.assistantMessage,
                pills = outcome.executedPills
            )
            _copilotState.update { cur ->
                cur.copy(
                    isWorking = false,
                    activeStatusText = "",
                    messages = cur.messages + replyMsg,
                    lastManifest = outcome.updatedManifest ?: cur.lastManifest,
                    canRevertSnapshot = container.timelineSnapshotManager.canRollback(),
                    livePills = emptyList()
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (err: Throwable) {
            _copilotState.update { cur ->
                cur.copy(
                    isWorking = false,
                    activeStatusText = "",
                    livePills = emptyList(),
                    messages = cur.messages + com.kimo.features.studio.StudioCopilotChatMessage(
                        id = "err_${System.currentTimeMillis()}",
                        role = com.kimo.features.studio.CopilotMessageRole.ASSISTANT,
                        text = "Copilot error: ${err.localizedMessage ?: "unknown failure"}"
                    )
                )
            }
        }
    }
}

internal fun MainViewModel.applyBarsolEditorialTemplateImpl() {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    activeCopilotJob?.cancel()
    _copilotState.update {
        it.copy(
            isWorking = true,
            activeStatusText = "Applying Barsol Media Editorial template…"
        )
    }
    activeCopilotJob = viewModelScope.launch {
        try {
            container.timelineSnapshotManager.createSnapshot(current, "Before Barsol Template")
            val manifest = withContext(container.dispatchers.io) {
                _copilotState.value.lastManifest ?: runCatching {
                    container.videoInspectorEngine.inspectProject(current, _waveformsByKey.value)
                }.getOrNull()
            }
            val styled = withContext(container.dispatchers.default) {
                com.kimo.ai.barsol.BarsolEditorialV1.applyEditorialPass(
                    project = current,
                    manifest = manifest,
                    config = com.kimo.ai.barsol.BarsolEditorialConfig()
                )
            }
            if (styled != current) {
                applySmartProjectEdit(styled, "Applied Barsol Editorial Template")
            }
            val pill = com.kimo.ai.tools.ToolExecutionPill(
                id = "pill_barsol_${System.currentTimeMillis()}",
                toolName = "barsol_editorial_v1",
                label = "Barsol Editorial Pass",
                seekTimeUs = 0L,
                didMutate = true
            )
            val msg = com.kimo.features.studio.StudioCopilotChatMessage(
                id = "a_barsol_${System.currentTimeMillis()}",
                role = com.kimo.features.studio.CopilotMessageRole.ASSISTANT,
                text = "Applied Barsol Media Editorial DNA: dead-air trim, behind-subject headlines, curved captions, 3D fanned cards, and whip/light-leak shaders.",
                pills = listOf(pill)
            )
            _copilotState.update { cur ->
                cur.copy(
                    isWorking = false,
                    activeStatusText = "",
                    messages = cur.messages + msg,
                    lastManifest = manifest ?: cur.lastManifest,
                    canRevertSnapshot = container.timelineSnapshotManager.canRollback()
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (err: Throwable) {
            _copilotState.update { it.copy(isWorking = false, activeStatusText = "") }
            showStudioNotification(err.localizedMessage ?: "Failed to apply Barsol template.", StudioNotificationType.WARNING)
        }
    }
}

internal fun MainViewModel.runCopilotSelfGradeLoopImpl() {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    activeCopilotJob?.cancel()
    _copilotState.update {
        it.copy(
            isWorking = true,
            activeStatusText = "Running 6-Axis Self-Grading Critic…"
        )
    }
    activeCopilotJob = viewModelScope.launch {
        try {
            val loopResult = withContext(container.dispatchers.default) {
                container.selfGradingLoopController.runClosedLoopOptimization(
                    initialProject = current,
                    initialManifest = _copilotState.value.lastManifest,
                    waveformsByKey = _waveformsByKey.value,
                    maxIterations = 3,
                    onProgress = { gradeState ->
                        _copilotState.update { cur ->
                            cur.copy(
                                selfGradingState = gradeState,
                                activeStatusText = gradeState.statusLabel
                            )
                        }
                    }
                )
            }
            if (loopResult.finalProject != current) {
                applySmartProjectEdit(
                    loopResult.finalProject,
                    "Self-Grade Polish (${loopResult.finalReport.scores.totalScore}/100)"
                )
            }
            val summaryMsg = com.kimo.features.studio.StudioCopilotChatMessage(
                id = "a_grade_${System.currentTimeMillis()}",
                role = com.kimo.features.studio.CopilotMessageRole.ASSISTANT,
                text = loopResult.finalReport.summary,
                pills = loopResult.appliedPatches,
                gradeReport = loopResult.finalReport
            )
            _copilotState.update { cur ->
                cur.copy(
                    isWorking = false,
                    activeStatusText = "",
                    messages = cur.messages + summaryMsg,
                    lastManifest = loopResult.finalManifest ?: cur.lastManifest,
                    selfGradingState = com.kimo.ai.critic.SelfGradingUiState(
                        isRunning = false,
                        currentIteration = loopResult.reports.size,
                        maxIterations = 3,
                        iterationScores = loopResult.iterationScores,
                        latestReport = loopResult.finalReport,
                        appliedPatches = loopResult.appliedPatches,
                        rolledBackDueToRegression = loopResult.rolledBackDueToRegression,
                        statusLabel = "Score: ${loopResult.finalReport.scores.totalScore}/100"
                    ),
                    canRevertSnapshot = container.timelineSnapshotManager.canRollback()
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (err: Throwable) {
            _copilotState.update { it.copy(isWorking = false, activeStatusText = "") }
            showStudioNotification(err.localizedMessage ?: "Self-Grade loop failed.", StudioNotificationType.WARNING)
        }
    }
}

internal fun MainViewModel.revertLastCopilotSnapshotImpl() {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val restored = container.timelineSnapshotManager.rollbackLatest()
    if (restored != null) {
        if (restored.project != current) {
            applySmartProjectEdit(restored.project, "Reverted AI Pass (${restored.label})")
        }
        _copilotState.update { cur ->
            cur.copy(
                canRevertSnapshot = container.timelineSnapshotManager.canRollback(),
                messages = cur.messages + com.kimo.features.studio.StudioCopilotChatMessage(
                    id = "a_revert_${System.currentTimeMillis()}",
                    role = com.kimo.features.studio.CopilotMessageRole.ASSISTANT,
                    text = "Reverted timeline to checkpoint: ${restored.label}."
                )
            )
        }
    } else {
        _copilotState.update { it.copy(canRevertSnapshot = false) }
        showStudioNotification("No AI checkpoint left to revert.", StudioNotificationType.INFO)
    }
}
