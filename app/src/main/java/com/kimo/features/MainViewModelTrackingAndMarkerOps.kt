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
 * Extracted Phase 2 & tracking ops (reverse clip, markers, volume envelopes, auto-ducking, canvas background, attributes, tracking, auto-reframe, privacy blur) from [MainViewModel].
 */

internal fun MainViewModel.toggleReverseSelectedClipImpl() {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val trackId = _selectedTrackId.value
    val clipId = _selectedClipId.value
    val resolved = if (trackId != null && clipId != null) {
        trackId to clipId
    } else {
        resolveTargetVisualClip(current) ?: run {
            showStudioNotification("Select a video or audio clip to reverse.", StudioNotificationType.WARNING)
            return
        }
    }
    val (targetTrackId, targetClipId) = resolved
    val targetTrack = current.tracks.firstOrNull { it.id == targetTrackId } ?: return
    val clip = targetTrack.clips.firstOrNull { it.id == targetClipId } ?: return
    val asset = current.assets.firstOrNull { it.id == clip.assetId }
    if (asset == null || asset.mediaType == MediaType.IMAGE || clip.isFreezeFrame) {
        showStudioNotification("Only video or audio clips can be reversed.", StudioNotificationType.WARNING)
        return
    }

    // If a background reverse job is already encoding this clip, tapping again cancels it cleanly.
    val activeJob = reverseJobs[clip.id]
    if (activeJob != null && activeJob.isActive) {
        activeJob.cancel()
        reverseJobs.remove(clip.id)
        _reversingProgressByClipId.value = _reversingProgressByClipId.value - clip.id
        showStudioNotification("Reverse cancelled.", StudioNotificationType.INFO)
        return
    }

    // Fast non-destructive toggle back to forward playback
    if (clip.isReversed) {
        val updated = TimelineEngine.updateClipReverseState(
            project = current,
            trackId = targetTrackId,
            clipId = clip.id,
            isReversed = false,
            reversedAssetPath = clip.reversedAssetPath
        )
        if (updated != current) {
            commandStack.pushBeforeEdit(current, "Restore Forward Clip")
            syncUndoRedoFlags()
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            scheduleDebouncedProjectSave(updated, actionLabel = "Restore Forward Clip")
            showStudioNotification("Clip restored to forward playback.", StudioNotificationType.INFO)
        }
        return
    }

    // Instant zero-wait re-enable if cached reversed file already exists on disk
    val cachedPath = clip.reversedAssetPath
    if (!cachedPath.isNullOrBlank() && File(cachedPath).let { it.exists() && it.length() > 1024L }) {
        val updated = TimelineEngine.updateClipReverseState(
            project = current,
            trackId = targetTrackId,
            clipId = clip.id,
            isReversed = true,
            reversedAssetPath = cachedPath
        )
        if (updated != current) {
            commandStack.pushBeforeEdit(current, "Reverse Clip")
            syncUndoRedoFlags()
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            scheduleDebouncedProjectSave(updated, actionLabel = "Reverse Clip")
            showStudioNotification("Clip reversed.", StudioNotificationType.SUCCESS)
        }
        return
    }

    // Run background hardware H.264 + reversed PCM AAC render with inline progress ring
    _reversingProgressByClipId.value = _reversingProgressByClipId.value + (clip.id to 0.02f)
    val job = viewModelScope.launch {
        try {
            val targetFps = (current.frameRateNumerator / current.frameRateDenominator.coerceAtLeast(1))
                .coerceIn(24, 30)
            val result = com.kimo.core.media.ClipReverseEngine.buildReversedClipFile(
                context = container.appContext,
                clip = clip,
                asset = asset,
                targetFps = targetFps,
                onProgress = { pct ->
                    _reversingProgressByClipId.value =
                        _reversingProgressByClipId.value + (clip.id to pct.coerceIn(0.02f, 0.99f))
                }
            )
            result.onSuccess { outFile ->
                val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return@onSuccess
                val updated = TimelineEngine.updateClipReverseState(
                    project = latest,
                    trackId = targetTrackId,
                    clipId = clip.id,
                    isReversed = true,
                    reversedAssetPath = outFile.absolutePath
                )
                if (updated != latest) {
                    commandStack.pushBeforeEdit(latest, "Reverse Clip")
                    syncUndoRedoFlags()
                    _activeProjectState.value = ProjectLoadState.Ready(updated)
                    scheduleDebouncedProjectSave(updated, actionLabel = "Reverse Clip")
                    showStudioNotification("Clip reversed — ready for live preview & export!", StudioNotificationType.SUCCESS)
                }
            }.onFailure { err ->
                showStudioNotification(
                    "Reverse failed: ${err.message ?: "codec error"}",
                    StudioNotificationType.WARNING
                )
            }
        } finally {
            reverseJobs.remove(clip.id)
            _reversingProgressByClipId.value = _reversingProgressByClipId.value - clip.id
        }
    }
    reverseJobs[clip.id] = job
}

internal fun MainViewModel.addTimelineMarkerAtImpl(timeUs: Long) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val nextIndex = current.markers.size + 1
    val (updated, _) = TimelineEngine.addTimelineMarker(
        project = current,
        timeUs = timeUs.coerceAtLeast(0L),
        label = "M$nextIndex"
    )
    commandStack.pushBeforeEdit(current, "Add Marker")
    syncUndoRedoFlags()
    _activeProjectState.value = ProjectLoadState.Ready(updated)
    scheduleDebouncedProjectSave(updated, actionLabel = "Add Marker")
}

internal fun MainViewModel.updateTimelineMarkerImpl(
    markerId: String,
    label: String,
    colorHex: Long,
    type: com.kimo.core.model.TimelineMarkerType
) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val updated = TimelineEngine.updateTimelineMarker(
        project = current,
        markerId = markerId,
        label = label,
        colorHex = colorHex,
        type = type
    )
    if (updated != current) {
        commandStack.pushBeforeEdit(current, "Edit Marker")
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        scheduleDebouncedProjectSave(updated, actionLabel = "Edit Marker")
    }
}

internal fun MainViewModel.deleteTimelineMarkerImpl(markerId: String) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val updated = TimelineEngine.deleteTimelineMarker(current, markerId)
    if (updated != current) {
        commandStack.pushBeforeEdit(current, "Delete Marker")
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        scheduleDebouncedProjectSave(updated, actionLabel = "Delete Marker")
    }
}

internal fun MainViewModel.upsertClipVolumeEnvelopePointImpl(
    trackId: String,
    clipId: String,
    pointId: String?,
    timeOffsetUs: Long,
    gainLinear: Float,
    recordUndo: Boolean
) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val updated = TimelineEngine.upsertVolumeEnvelopePoint(
        project = current,
        trackId = trackId,
        clipId = clipId,
        pointId = pointId,
        timeOffsetUs = timeOffsetUs,
        gainLinear = gainLinear
    )
    if (updated != current) {
        if (recordUndo) {
            pushContinuousHistorySnapshot(current, "Audio Envelope")
        }
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        if (recordUndo) {
            scheduleDebouncedProjectSave(updated, actionLabel = "Audio Envelope")
        }
    }
}

internal fun MainViewModel.deleteClipVolumeEnvelopePointImpl(trackId: String, clipId: String, pointId: String) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val updated = TimelineEngine.deleteVolumeEnvelopePoint(current, trackId, clipId, pointId)
    if (updated != current) {
        commandStack.pushBeforeEdit(current, "Remove Envelope Point")
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        scheduleDebouncedProjectSave(updated, actionLabel = "Remove Envelope Point")
    }
}

internal fun MainViewModel.applyAutoDuckingEnvelopeToSelectedClipImpl(duckDepthDb: Float) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val trackId = _selectedTrackId.value ?: return
    val clipId = _selectedClipId.value ?: return
    val track = current.tracks.firstOrNull { it.id == trackId } ?: return
    val targetClip = track.clips.firstOrNull { it.id == clipId } ?: return
    val speechIntervals = com.kimo.core.audio.AudioDuckingEnvelopeEngine.detectSpeechIntervalsUs(
        project = current,
        targetClipId = targetClip.id,
        waveformsByKey = _waveformsByKey.value
    )
    if (speechIntervals.isEmpty()) {
        showStudioNotification(
            "No voiceover, speech, or subtitle cues found to duck under.",
            StudioNotificationType.WARNING
        )
        return
    }
    val keyframes = com.kimo.core.audio.AudioDuckingEnvelopeEngine.generateDuckingVolumeKeyframes(
        targetClip = targetClip,
        speechIntervals = speechIntervals,
        duckDepthDb = duckDepthDb
    )
    if (keyframes.isEmpty()) {
        showStudioNotification(
            "No speech overlaps this clip's timeline range.",
            StudioNotificationType.INFO
        )
        return
    }
    val withDuckFlag = current.copy(
        tracks = current.tracks.map { t ->
            if (t.id != trackId) t
            else t.copy(
                clips = t.clips.map { c ->
                    if (c.id != clipId) c
                    else c.copy(
                        audioEnhancement = c.audioEnhancement.copy(
                            autoDuckEnabled = true,
                            autoDuckDepthDb = duckDepthDb.coerceIn(-24f, -4f)
                        )
                    )
                }
            )
        }
    )
    val updated = TimelineEngine.replaceVolumeEnvelope(
        project = withDuckFlag,
        trackId = trackId,
        clipId = clipId,
        volumeKeyframes = keyframes
    )
    commandStack.pushBeforeEdit(current, "Speech Auto-Duck")
    syncUndoRedoFlags()
    _activeProjectState.value = ProjectLoadState.Ready(updated)
    scheduleDebouncedProjectSave(updated, actionLabel = "Speech Auto-Duck")
    showStudioNotification(
        "Ducked under ${speechIntervals.size} speech segment(s) (${duckDepthDb.toInt()} dB).",
        StudioNotificationType.SUCCESS
    )
}

internal fun MainViewModel.clearSelectedClipVolumeEnvelopeImpl() {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val trackId = _selectedTrackId.value ?: return
    val clipId = _selectedClipId.value ?: return
    val updated = TimelineEngine.replaceVolumeEnvelope(
        project = current,
        trackId = trackId,
        clipId = clipId,
        volumeKeyframes = emptyList()
    )
    if (updated != current) {
        commandStack.pushBeforeEdit(current, "Clear Volume Envelope")
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        scheduleDebouncedProjectSave(updated, actionLabel = "Clear Volume Envelope")
        showStudioNotification("Volume envelope cleared.", StudioNotificationType.INFO)
    }
}

internal fun MainViewModel.updateProjectCanvasBackgroundImpl(background: com.kimo.core.model.CanvasBackgroundSpec) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val updated = TimelineEngine.updateCanvasBackground(current, background)
    if (updated != current) {
        commandStack.pushBeforeEdit(current, "Canvas Fill")
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        scheduleDebouncedProjectSave(updated, actionLabel = "Canvas Fill")
    }
}

internal fun MainViewModel.matchCanvasBackgroundToDominantFrameColorImpl(playheadUs: Long) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val baseVideoTrack = current.tracks.firstOrNull { it.type == TrackType.VIDEO && it.visible }
    val activeClip = baseVideoTrack?.clips?.firstOrNull { clip ->
        playheadUs in clip.timelineStartUs..(clip.timelineStartUs + TimelineEngine.clipDurationUs(clip))
    } ?: baseVideoTrack?.clips?.firstOrNull()
    val asset = activeClip?.let { clip -> current.assets.firstOrNull { it.id == clip.assetId } }
    if (activeClip == null || asset == null) {
        showStudioNotification("Add a video or photo clip first to match its color.", StudioNotificationType.WARNING)
        return
    }
    viewModelScope.launch {
        val dominantHex = withContext(Dispatchers.IO) {
            val thumbs = _thumbnailsByAssetId.value[activeClip.assetId].orEmpty()
            val bitmap: android.graphics.Bitmap? = when {
                asset.mediaType == MediaType.IMAGE && !asset.localPath.isNullOrBlank() -> {
                    val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }
                    runCatching { android.graphics.BitmapFactory.decodeFile(asset.localPath, opts) }.getOrNull()
                }
                thumbs.isNotEmpty() -> {
                    val dur = TimelineEngine.clipDurationUs(activeClip).coerceAtLeast(1L)
                    val prog = ((playheadUs - activeClip.timelineStartUs).toFloat() / dur.toFloat()).coerceIn(0f, 0.999f)
                    val thumbPath = thumbs[(prog * thumbs.size).toInt().coerceIn(0, thumbs.lastIndex)]
                    runCatching { android.graphics.BitmapFactory.decodeFile(thumbPath) }.getOrNull()
                }
                else -> {
                    runCatching {
                        val retriever = android.media.MediaMetadataRetriever()
                        try {
                            val localFile = asset.localPath?.let { File(it) }?.takeIf { it.exists() }
                            if (localFile != null) {
                                retriever.setDataSource(localFile.absolutePath)
                            } else {
                                retriever.setDataSource(container.appContext, android.net.Uri.parse(asset.uri))
                            }
                            val frameUs = (activeClip.sourceStartUs +
                                ((playheadUs - activeClip.timelineStartUs).coerceAtLeast(0L) * activeClip.speed).toLong())
                                .coerceAtLeast(0L)
                            retriever.getFrameAtTime(frameUs, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        } finally {
                            runCatching { retriever.release() }
                        }
                    }.getOrNull()
                }
            }
            try {
                if (bitmap != null) {
                    com.kimo.core.color.HslSecondaryShaderEngine.extractDominantColorHex(bitmap)
                } else null
            } finally {
                runCatching { bitmap?.recycle() }
            }
        }
        if (dominantHex != null) {
            val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return@launch
            val nextBg = latest.canvasBackground.copy(
                mode = com.kimo.core.model.CanvasBackgroundMode.SOLID,
                primaryColorHex = dominantHex
            )
            updateProjectCanvasBackground(nextBg)
            showStudioNotification("Matched canvas fill to active frame.", StudioNotificationType.SUCCESS)
        } else {
            showStudioNotification("Could not sample frame color.", StudioNotificationType.WARNING)
        }
    }
}

internal fun MainViewModel.copySelectedClipAttributesImpl() {
    val current = currentScopedProject() ?: return
    val tid = _selectedTrackId.value
    val cid = _selectedClipId.value
    val selected = (if (tid != null && cid != null) {
        current.tracks.firstOrNull { it.id == tid }?.clips?.firstOrNull { it.id == cid }
    } else null)
        ?: current.tracks.firstOrNull { it.type == TrackType.VIDEO }?.clips?.firstOrNull()
    if (selected == null) {
        showStudioNotification("Select a clip to copy its attributes.", StudioNotificationType.WARNING)
        return
    }
    _clipAttributeClipboard.value = TimelineEngine.copyClipAttributes(selected)
    showStudioNotification("Copied FX from \"${selected.label}\".", StudioNotificationType.SUCCESS)
}

internal fun MainViewModel.pasteClipAttributesImpl(
    categories: Set<com.kimo.core.model.ClipAttributeCategory>,
    applyToAllClips: Boolean
) {
    val rootBefore = currentRootProject() ?: return
    val current = currentScopedProject() ?: return
    val clipboard = _clipAttributeClipboard.value ?: return
    if (categories.isEmpty()) return
    val updated = TimelineEngine.pasteClipAttributes(
        project = current,
        clipboard = clipboard,
        categories = categories,
        targetTrackId = _selectedTrackId.value,
        targetClipId = _selectedClipId.value,
        applyToAllClips = applyToAllClips
    )
    if (updated != current) {
        val label = if (applyToAllClips) "Paste FX (All Clips)" else "Paste FX"
        commitScopedMutation(rootBefore, updated, undoLabel = label)
        val catSummary = categories.joinToString(", ") { it.label }
        showStudioNotification(
            if (applyToAllClips) "Applied $catSummary to all clips." else "Pasted $catSummary.",
            StudioNotificationType.SUCCESS
        )
    }
}

internal fun MainViewModel.autoDetectTrackingTargetBoxImpl(
    targetType: com.kimo.core.model.TrackingTargetType,
    playheadUs: Long,
    onDetected: (com.kimo.domain.analysis.NormalizedRect) -> Unit
) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val videoTrack = current.tracks.firstOrNull { it.type == TrackType.VIDEO && it.visible }
        ?: current.tracks.firstOrNull { it.type.isVisualTrack && it.visible && it.clips.isNotEmpty() }
        ?: return
    val videoClip = videoTrack.clips.firstOrNull { v ->
        val end = v.timelineStartUs + TimelineEngine.clipDurationUs(v)
        playheadUs in v.timelineStartUs..end
    } ?: videoTrack.clips.firstOrNull() ?: return
    val asset = current.assets.firstOrNull { it.id == videoClip.assetId } ?: return
    val localUs = (playheadUs - videoClip.timelineStartUs).coerceAtLeast(0L)
    viewModelScope.launch {
        val detected = com.kimo.core.motion.MotionTrackerEngine.autoDetectTrackingTargetAtTime(
            context = container.appContext,
            clip = videoClip,
            asset = asset,
            localUs = localUs,
            targetType = targetType
        ) ?: if (targetType == com.kimo.core.model.TrackingTargetType.FACE) {
            com.kimo.domain.analysis.NormalizedRect(0.34f, 0.24f, 0.66f, 0.60f)
        } else {
            com.kimo.domain.analysis.NormalizedRect(0.32f, 0.28f, 0.68f, 0.72f)
        }
        onDetected(detected)
    }
}

internal fun MainViewModel.trackTargetFromTrackingToolImpl(
    draft: com.kimo.features.studio.TrackingReticleDraft,
    playheadUs: Long
) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val tid = _selectedTrackId.value
    val cid = _selectedClipId.value
    val selectedTrack = tid?.let { id -> current.tracks.firstOrNull { it.id == id } }
    val selectedClip = cid?.let { id -> selectedTrack?.clips?.firstOrNull { it.id == id } }

    if (selectedTrack != null && selectedClip != null &&
        selectedTrack.type != TrackType.VIDEO && selectedTrack.type.isVisualTrack
    ) {
        val effectiveMode = if (draft.targetType == com.kimo.core.model.TrackingTargetType.FACE) {
            com.kimo.core.model.TrackingMode.FACE_LOCK
        } else {
            com.kimo.core.model.TrackingMode.PATCH_2D
        }
        trackOverlayToVideoTarget(draft.copy(mode = effectiveMode))
        return
    }

    val targetPair = if (selectedTrack != null && selectedClip != null && selectedTrack.type == TrackType.VIDEO) {
        selectedTrack.id to selectedClip.id
    } else {
        val videoTrack = current.tracks.firstOrNull { it.type == TrackType.VIDEO && it.visible && it.clips.isNotEmpty() }
            ?: current.tracks.firstOrNull { it.type.isVisualTrack && it.visible && it.clips.isNotEmpty() }
            ?: run {
                showStudioNotification("Add a video clip on the timeline to track a face or subject.", StudioNotificationType.WARNING)
                return
            }
        val clipAtPlayhead = videoTrack.clips.firstOrNull { v ->
            val end = v.timelineStartUs + TimelineEngine.clipDurationUs(v)
            playheadUs in v.timelineStartUs..end
        } ?: videoTrack.clips.firstOrNull() ?: return
        videoTrack.id to clipAtPlayhead.id
    }

    val (targetTrackId, targetClipId) = targetPair
    val targetTrack = current.tracks.firstOrNull { it.id == targetTrackId } ?: return
    if (targetTrack.locked) {
        showStudioNotification("${targetTrack.name} is locked.", StudioNotificationType.WARNING)
        return
    }
    val targetClip = targetTrack.clips.firstOrNull { it.id == targetClipId } ?: return
    val targetAsset = current.assets.firstOrNull { it.id == targetClip.assetId } ?: return

    val effectiveMode = if (draft.targetType == com.kimo.core.model.TrackingTargetType.FACE) {
        com.kimo.core.model.TrackingMode.FACE_LOCK
    } else {
        com.kimo.core.model.TrackingMode.PATCH_2D
    }
    val binding = com.kimo.core.model.MotionTrackBinding(
        sourceVideoClipId = targetClip.id,
        mode = effectiveMode,
        targetBoxLeft = draft.left.coerceIn(0f, 0.94f),
        targetBoxTop = draft.top.coerceIn(0f, 0.94f),
        targetBoxRight = draft.right.coerceIn(0.06f, 1f),
        targetBoxBottom = draft.bottom.coerceIn(0.06f, 1f),
        smoothness = draft.smoothness.coerceIn(0f, 1f),
        pinPosition = draft.pinPosition,
        pinScale = draft.pinScale,
        targetType = draft.targetType,
        selectionMode = draft.selectionMode
    )

    _trackingProgressByClipId.value = _trackingProgressByClipId.value + (targetClip.id to 0.05f)
    viewModelScope.launch {
        try {
            val trackedKfs = com.kimo.core.motion.MotionTrackerEngine.trackVideoSubjectFollowKeyframes(
                context = container.appContext,
                videoClip = targetClip,
                videoAsset = targetAsset,
                binding = binding,
                onProgress = { pct ->
                    _trackingProgressByClipId.value =
                        _trackingProgressByClipId.value + (targetClip.id to pct.coerceIn(0.05f, 0.99f))
                }
            )
            val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return@launch
            if (trackedKfs.isEmpty()) {
                showStudioNotification("Could not lock ${draft.targetType.label.lowercase()} across frames.", StudioNotificationType.WARNING)
                return@launch
            }
            val updated = TimelineEngine.applyMotionTrackedKeyframes(
                project = latest,
                trackId = targetTrackId,
                clipId = targetClipId,
                binding = binding,
                trackedKeyframes = trackedKfs
            )
            val label = "${draft.targetType.label} Track (${draft.selectionMode.label})"
            commandStack.pushBeforeEdit(latest, label)
            syncUndoRedoFlags()
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            scheduleDebouncedProjectSave(updated, actionLabel = label)
            val banner = if (draft.targetType == com.kimo.core.model.TrackingTargetType.FACE) {
                "Face Track locked onto subject."
            } else {
                "Subject Track locked."
            }
            showStudioNotification(banner, StudioNotificationType.SUCCESS)
        } finally {
            _trackingProgressByClipId.value = _trackingProgressByClipId.value - targetClip.id
        }
    }
}

internal fun MainViewModel.trackOverlayToVideoTargetImpl(draft: com.kimo.features.studio.TrackingReticleDraft) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val tid = _selectedTrackId.value ?: return
    val cid = _selectedClipId.value ?: return
    val overlayTrack = current.tracks.firstOrNull { it.id == tid } ?: return
    val overlayClip = overlayTrack.clips.firstOrNull { it.id == cid } ?: return
    if (overlayTrack.locked) {
        showStudioNotification("${overlayTrack.name} is locked.", StudioNotificationType.WARNING)
        return
    }
    val videoTrack = current.tracks.firstOrNull { it.type == TrackType.VIDEO && it.visible }
    val videoClip = videoTrack?.clips?.firstOrNull { v ->
        val vEnd = v.timelineStartUs + TimelineEngine.clipDurationUs(v)
        overlayClip.timelineStartUs < vEnd &&
            (overlayClip.timelineStartUs + TimelineEngine.clipDurationUs(overlayClip)) > v.timelineStartUs
    } ?: videoTrack?.clips?.firstOrNull()
    val videoAsset = videoClip?.let { v -> current.assets.firstOrNull { it.id == v.assetId } }
    if (videoClip == null || videoAsset == null) {
        showStudioNotification("Add a video clip on the main track first to track a target.", StudioNotificationType.WARNING)
        return
    }

    val binding = com.kimo.core.model.MotionTrackBinding(
        sourceVideoClipId = videoClip.id,
        mode = draft.mode,
        targetBoxLeft = draft.left.coerceIn(0f, 0.94f),
        targetBoxTop = draft.top.coerceIn(0f, 0.94f),
        targetBoxRight = draft.right.coerceIn(0.06f, 1f),
        targetBoxBottom = draft.bottom.coerceIn(0.06f, 1f),
        smoothness = draft.smoothness.coerceIn(0f, 1f),
        pinPosition = draft.pinPosition,
        pinScale = draft.pinScale,
        targetType = draft.targetType,
        selectionMode = draft.selectionMode
    )
    _trackingProgressByClipId.value = _trackingProgressByClipId.value + (overlayClip.id to 0.05f)
    viewModelScope.launch {
        try {
            val trackedKfs = com.kimo.core.motion.MotionTrackerEngine.trackOverlayTargetOnVideoClip(
                context = container.appContext,
                videoClip = videoClip,
                videoAsset = videoAsset,
                overlayClip = overlayClip,
                binding = binding,
                onProgress = { pct ->
                    _trackingProgressByClipId.value =
                        _trackingProgressByClipId.value + (overlayClip.id to pct.coerceIn(0.05f, 0.99f))
                }
            )
            val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return@launch
            if (trackedKfs.isEmpty()) {
                showStudioNotification("Could not lock target across frames.", StudioNotificationType.WARNING)
                return@launch
            }
            val updated = TimelineEngine.applyMotionTrackedKeyframes(
                project = latest,
                trackId = tid,
                clipId = cid,
                binding = binding,
                trackedKeyframes = trackedKfs
            )
            commandStack.pushBeforeEdit(latest, "2D Motion Track")
            syncUndoRedoFlags()
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            scheduleDebouncedProjectSave(updated, actionLabel = "2D Motion Track")
            showStudioNotification("Locked \"${overlayClip.label}\" to tracked subject.", StudioNotificationType.SUCCESS)
        } finally {
            _trackingProgressByClipId.value = _trackingProgressByClipId.value - overlayClip.id
        }
    }
}

internal fun MainViewModel.updateMotionTrackSmoothnessImpl(smoothness: Float) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val tid = _selectedTrackId.value
    val cid = _selectedClipId.value
    val track = if (tid != null && cid != null) {
        current.tracks.firstOrNull { it.id == tid }
    } else {
        current.tracks.firstOrNull { it.type == TrackType.VIDEO && it.clips.any { c -> c.motionTrackBinding != null } }
    } ?: return
    val clip = (if (cid != null) track.clips.firstOrNull { it.id == cid } else null)
        ?: track.clips.firstOrNull { it.motionTrackBinding != null }
        ?: return
    val binding = clip.motionTrackBinding ?: return
    val draft = com.kimo.features.studio.TrackingReticleDraft(
        left = binding.targetBoxLeft,
        top = binding.targetBoxTop,
        right = binding.targetBoxRight,
        bottom = binding.targetBoxBottom,
        mode = binding.mode,
        pinPosition = binding.pinPosition,
        pinScale = binding.pinScale,
        smoothness = smoothness.coerceIn(0f, 1f),
        targetType = binding.targetType,
        selectionMode = binding.selectionMode
    )
    if (track.type == TrackType.VIDEO) {
        trackTargetFromTrackingTool(draft, playheadUs = studioPlayheadUs)
    } else {
        trackOverlayToVideoTarget(draft)
    }
}

internal fun MainViewModel.clearClipMotionTrackImpl() {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val tid = _selectedTrackId.value
    val cid = _selectedClipId.value
    val targetPair = if (tid != null && cid != null) {
        tid to cid
    } else {
        val videoTrack = current.tracks.firstOrNull { it.type == TrackType.VIDEO && it.clips.any { c -> c.motionTrackBinding != null } }
            ?: current.tracks.firstOrNull { it.type.isVisualTrack && it.clips.any { c -> c.motionTrackBinding != null } }
            ?: return
        val clip = videoTrack.clips.firstOrNull { it.motionTrackBinding != null } ?: return
        videoTrack.id to clip.id
    }
    val updated = TimelineEngine.clearMotionTrackBinding(
        current,
        targetPair.first,
        targetPair.second,
        clearTrackedKeyframes = true
    )
    if (updated != current) {
        commandStack.pushBeforeEdit(current, "Clear Motion Track")
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        scheduleDebouncedProjectSave(updated, actionLabel = "Clear Motion Track")
        showStudioNotification("Motion track cleared.", StudioNotificationType.INFO)
    }
}

internal fun MainViewModel.runAutoReframeOnSelectedClipImpl(pacing: com.kimo.core.model.AutoReframePacing) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val targetPair = resolveSelectedOrFirstVisualClip(current, null) ?: run {
        showStudioNotification("Select a video or photo clip to auto-reframe.", StudioNotificationType.WARNING)
        return
    }
    val (trackId, clipId) = targetPair
    val track = current.tracks.firstOrNull { it.id == trackId } ?: return
    if (track.locked) {
        showStudioNotification("${track.name} is locked.", StudioNotificationType.WARNING)
        return
    }
    val clip = track.clips.firstOrNull { it.id == clipId } ?: return
    val asset = current.assets.firstOrNull { it.id == clip.assetId } ?: return

    _autoReframeProgress.value = 0.04f
    viewModelScope.launch {
        try {
            val res = com.kimo.core.motion.MotionTrackerEngine.runAutoReframeOnClip(
                context = container.appContext,
                clip = clip,
                asset = asset,
                targetAspect = current.aspectRatio,
                targetWidth = current.width,
                targetHeight = current.height,
                pacing = pacing,
                autoReframeEngine = container.autoReframeEngine,
                onProgress = { pct ->
                    _autoReframeProgress.value = pct.coerceIn(0.04f, 0.99f)
                }
            )
            val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return@launch
            val updated = TimelineEngine.applyAutoReframeKeyframes(
                project = latest,
                trackId = trackId,
                clipId = clipId,
                baseTransform = res.baseTransform,
                reframeKeyframes = res.keyframes
            )
            commandStack.pushBeforeEdit(latest, "Auto-Reframe (${pacing.label})")
            syncUndoRedoFlags()
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            scheduleDebouncedProjectSave(updated, actionLabel = "Auto-Reframe")
            showStudioNotification(
                if (res.detectedFacesCount > 0) "Auto-reframed onto speaker/face (${pacing.label})."
                else "Auto-reframed clip for ${current.aspectRatio.label}.",
                StudioNotificationType.SUCCESS
            )
        } finally {
            _autoReframeProgress.value = null
        }
    }
}

internal fun MainViewModel.addPrivacyBlurBoxImpl(): String? {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return null
    val targetPair = resolveSelectedOrFirstVisualClip(current, null) ?: run {
        showStudioNotification("Select a video or photo clip first.", StudioNotificationType.WARNING)
        return null
    }
    val (trackId, clipId) = targetPair
    val clip = current.tracks.firstOrNull { it.id == trackId }?.clips?.firstOrNull { it.id == clipId } ?: return null
    val nextNum = clip.privacyBlurRegions.size + 1
    val offset = ((nextNum - 1) % 3) * 0.06f
    val newRegion = com.kimo.core.model.PrivacyBlurRegion(
        id = "blur_${java.util.UUID.randomUUID().toString().take(8)}",
        label = "Blur $nextNum",
        centerX = (0.5f + offset).coerceIn(0.15f, 0.85f),
        centerY = (0.45f + offset).coerceIn(0.15f, 0.85f)
    )
    val updated = TimelineEngine.upsertPrivacyBlurRegion(current, trackId, clipId, newRegion)
    if (updated != current) {
        commandStack.pushBeforeEdit(current, "Add Privacy Blur")
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        scheduleDebouncedProjectSave(updated, actionLabel = "Add Privacy Blur")
    }
    return newRegion.id
}

internal fun MainViewModel.updatePrivacyBlurRegionImpl(region: com.kimo.core.model.PrivacyBlurRegion, recordUndo: Boolean) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val targetPair = resolveSelectedOrFirstVisualClip(current, null) ?: return
    val (trackId, clipId) = targetPair
    val updated = TimelineEngine.upsertPrivacyBlurRegion(current, trackId, clipId, region)
    if (updated != current) {
        if (recordUndo) {
            commandStack.pushBeforeEdit(current, "Edit Privacy Blur")
            syncUndoRedoFlags()
            scheduleDebouncedProjectSave(updated, actionLabel = "Edit Privacy Blur")
        }
        _activeProjectState.value = ProjectLoadState.Ready(updated)
    }
}

internal fun MainViewModel.removePrivacyBlurRegionImpl(regionId: String) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val targetPair = resolveSelectedOrFirstVisualClip(current, null) ?: return
    val (trackId, clipId) = targetPair
    val updated = TimelineEngine.removePrivacyBlurRegion(current, trackId, clipId, regionId)
    if (updated != current) {
        commandStack.pushBeforeEdit(current, "Remove Privacy Blur")
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        scheduleDebouncedProjectSave(updated, actionLabel = "Remove Privacy Blur")
    }
}

internal fun MainViewModel.autoDetectAndBlurFacesImpl() {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val targetPair = resolveSelectedOrFirstVisualClip(current, null) ?: run {
        showStudioNotification("Select a video or photo clip first.", StudioNotificationType.WARNING)
        return
    }
    val (trackId, clipId) = targetPair
    val clip = current.tracks.firstOrNull { it.id == trackId }?.clips?.firstOrNull { it.id == clipId } ?: return
    val asset = current.assets.firstOrNull { it.id == clip.assetId } ?: return

    _trackingProgressByClipId.value = _trackingProgressByClipId.value + (clip.id to 0.05f)
    viewModelScope.launch {
        try {
            val detected = com.kimo.core.motion.MotionTrackerEngine.autoDetectAndTrackFacesForBlur(
                context = container.appContext,
                clip = clip,
                asset = asset,
                onProgress = { pct ->
                    _trackingProgressByClipId.value =
                        _trackingProgressByClipId.value + (clip.id to pct.coerceIn(0.05f, 0.99f))
                }
            )
            val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return@launch
            if (detected.isEmpty()) {
                showStudioNotification("No faces detected — tap + Blur Box to place one manually.", StudioNotificationType.INFO)
                return@launch
            }
            val updated = TimelineEngine.replacePrivacyBlurRegions(latest, trackId, clipId, detected)
            commandStack.pushBeforeEdit(latest, "Auto-Blur Faces")
            syncUndoRedoFlags()
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            scheduleDebouncedProjectSave(updated, actionLabel = "Auto-Blur Faces")
            showStudioNotification("Auto-tracked ${detected.size} face blur box(es).", StudioNotificationType.SUCCESS)
        } finally {
            _trackingProgressByClipId.value = _trackingProgressByClipId.value - clip.id
        }
    }
}

internal fun MainViewModel.trackPrivacyBlurRegionImpl(region: com.kimo.core.model.PrivacyBlurRegion) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val targetPair = resolveSelectedOrFirstVisualClip(current, null) ?: return
    val (trackId, clipId) = targetPair
    val clip = current.tracks.firstOrNull { it.id == trackId }?.clips?.firstOrNull { it.id == clipId } ?: return
    val asset = current.assets.firstOrNull { it.id == clip.assetId } ?: return

    _trackingProgressByClipId.value = _trackingProgressByClipId.value + (clip.id to 0.05f)
    viewModelScope.launch {
        try {
            val kfs = com.kimo.core.motion.MotionTrackerEngine.trackPrivacyBlurRegionOnClip(
                context = container.appContext,
                clip = clip,
                asset = asset,
                region = region,
                onProgress = { pct ->
                    _trackingProgressByClipId.value =
                        _trackingProgressByClipId.value + (clip.id to pct.coerceIn(0.05f, 0.99f))
                }
            )
            val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return@launch
            if (kfs.isEmpty()) {
                showStudioNotification("Could not track region across frames.", StudioNotificationType.WARNING)
                return@launch
            }
            val trackedRegion = region.copy(keyframes = kfs)
            val updated = TimelineEngine.upsertPrivacyBlurRegion(latest, trackId, clipId, trackedRegion)
            commandStack.pushBeforeEdit(latest, "Track Privacy Blur")
            syncUndoRedoFlags()
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            scheduleDebouncedProjectSave(updated, actionLabel = "Track Privacy Blur")
            showStudioNotification("Tracked ${region.label} across frames.", StudioNotificationType.SUCCESS)
        } finally {
            _trackingProgressByClipId.value = _trackingProgressByClipId.value - clip.id
        }
    }
}
