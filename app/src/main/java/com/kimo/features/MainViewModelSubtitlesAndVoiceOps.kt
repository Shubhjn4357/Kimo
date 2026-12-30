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
 * Extracted subtitle import/translation, live voiceover recording, filler cleanup & studio asset ops from [MainViewModel].
 */

internal fun MainViewModel.importSubtitleCuesImpl(imported: List<SubtitleCue>) {
    if (imported.isEmpty()) return
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val subtitleTrack = current.tracks.firstOrNull { it.type == TrackType.SUBTITLE }
    if (subtitleTrack?.locked == true) {
        showStudioNotification("Subtitle track is locked.", StudioNotificationType.WARNING)
        return
    }
    val merged = (current.subtitles + imported).sortedBy { it.startUs }
    val updated = SubtitleFormatter.syncSubtitlesToProject(current, merged)
    commandStack.pushBeforeEdit(current)
    syncUndoRedoFlags()
    _activeProjectState.value = ProjectLoadState.Ready(updated)
    viewModelScope.launch { container.projectRepository.saveProject(updated) }
    showStudioNotification("Imported ${imported.size} captions.", StudioNotificationType.SUCCESS)
}

internal fun MainViewModel.updateSubtitleCueImpl(cueId: String, newText: String, startUs: Long, endUs: Long) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val subtitleTrack = current.tracks.firstOrNull { it.type == TrackType.SUBTITLE }
    if (subtitleTrack?.locked == true) {
        showStudioNotification("Subtitle track is locked.", StudioNotificationType.WARNING)
        return
    }
    val updatedCues = current.subtitles.map { cue ->
        if (cue.id == cueId) {
            cue.copy(
                originalText = newText.ifBlank { cue.originalText },
                startUs = startUs.coerceAtLeast(0L),
                endUs = endUs.coerceAtLeast(startUs + 350_000L)
            )
        } else {
            cue
        }
    }
    val updated = SubtitleFormatter.syncSubtitlesToProject(current, updatedCues)
    if (updated != current) {
        commandStack.pushBeforeEdit(current)
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        viewModelScope.launch { container.projectRepository.saveProject(updated) }
        showStudioNotification("Subtitle cue updated.", StudioNotificationType.INFO)
    }
}

internal fun MainViewModel.deleteSubtitleCueImpl(cueId: String) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val subtitleTrack = current.tracks.firstOrNull { it.type == TrackType.SUBTITLE }
    if (subtitleTrack?.locked == true) {
        showStudioNotification("Subtitle track is locked.", StudioNotificationType.WARNING)
        return
    }
    val updatedCues = current.subtitles.filterNot { it.id == cueId }
    val updated = SubtitleFormatter.syncSubtitlesToProject(current, updatedCues)
    if (updated != current) {
        commandStack.pushBeforeEdit(current)
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        viewModelScope.launch { container.projectRepository.saveProject(updated) }
        showStudioNotification("Subtitle cue removed.", StudioNotificationType.INFO)
    }
}

internal fun MainViewModel.autoCutSilenceGapsImpl(gaps: List<com.kimo.core.audio.SilenceGapInterval>) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    if (gaps.isEmpty()) {
        showStudioNotification("No silent pauses detected at this sensitivity.", StudioNotificationType.INFO)
        return
    }
    val trimmed = com.kimo.core.audio.StudioSilenceTrimEngine.removeIntervalsRipple(current, gaps)
    val synced = SubtitleFormatter.syncSubtitlesToProject(trimmed, trimmed.subtitles)
    if (synced != current) {
        commandStack.pushBeforeEdit(current)
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(synced)
        viewModelScope.launch { container.projectRepository.saveProject(synced) }
        val savedSec = gaps.sumOf { it.durationUs } / 1_000_000f
        showStudioNotification(
            String.format(java.util.Locale.US, "Removed %d silent pauses • saved %.1fs", gaps.size, savedSec),
            StudioNotificationType.SUCCESS
        )
    }
}

internal fun MainViewModel.applySmartProjectEditImpl(updated: EditorProject, label: String) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    if (updated == current) return
    commandStack.pushBeforeEdit(current, label)
    syncUndoRedoFlags()
    _activeProjectState.value = ProjectLoadState.Ready(updated)
    viewModelScope.launch { container.projectRepository.saveProject(updated) }
    showStudioNotification(label, StudioNotificationType.SUCCESS)
}

internal fun MainViewModel.replaceClipWithPickedUriImpl(trackId: String?, clipId: String, uri: Uri) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    viewModelScope.launch {
        _isImportingMedia.value = true
        try {
            val imported = withContext(container.dispatchers.io) {
                runCatching {
                    val staged = container.mediaImportEngine.inspectUriForStaging(uri)
                        ?: return@runCatching null
                    container.mediaImportEngine.materializeAsset(staged)
                }.getOrNull()
            }
            if (imported == null) {
                showStudioNotification("Could not load replacement media.", StudioNotificationType.WARNING)
                return@launch
            }
            val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: current
            val updated = com.kimo.core.timeline.EditorSmartActionsEngine.replaceClipMediaAsset(
                project = latest,
                trackId = trackId,
                clipId = clipId,
                newAsset = imported
            )
            commandStack.pushBeforeEdit(latest, "Replaced clip media")
            syncUndoRedoFlags()
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            container.projectRepository.saveProject(updated)
            refreshAssetsAndThumbnails(updated)
            showStudioNotification("Clip replaced — all edits preserved.", StudioNotificationType.SUCCESS)
        } finally {
            _isImportingMedia.value = false
        }
    }
}

internal fun MainViewModel.applyAutoEmojiToSubtitlesImpl(enable: Boolean) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val enrichedCues = com.kimo.core.subtitles.SubtitleEmojiEnricher.applyToCues(current.subtitles, enable)
    val updatedStyle = current.subtitleStyle.copy(autoEmojiEnabled = enable)
    val updated = SubtitleFormatter.syncSubtitlesToProject(
        current.copy(subtitleStyle = updatedStyle),
        enrichedCues
    )
    if (updated != current) {
        commandStack.pushBeforeEdit(current)
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        viewModelScope.launch { container.projectRepository.saveProject(updated) }
        showStudioNotification(
            if (enable) "Auto-emoji applied to ${enrichedCues.size} captions." else "Auto-emojis removed from captions.",
            StudioNotificationType.SUCCESS
        )
    }
}

internal fun MainViewModel.cutVideoSegmentBySubtitleCueImpl(cueId: String) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val cue = current.subtitles.firstOrNull { it.id == cueId } ?: return
    val cutInterval = com.kimo.core.audio.SilenceGapInterval(
        startUs = cue.startUs,
        endUs = cue.endUs
    )
    val trimmed = com.kimo.core.audio.StudioSilenceTrimEngine.removeIntervalsRipple(
        project = current,
        rawIntervals = listOf(cutInterval)
    )
    val remainingCues = trimmed.subtitles.filterNot { it.id == cueId }
    val updated = SubtitleFormatter.syncSubtitlesToProject(trimmed, remainingCues)
    if (updated != current) {
        commandStack.pushBeforeEdit(current)
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        viewModelScope.launch { container.projectRepository.saveProject(updated) }
        val sec = ((cue.endUs - cue.startUs).coerceAtLeast(0L) / 1_000_000f)
        showStudioNotification(
            String.format(java.util.Locale.US, "Cut %.1fs video segment & ripple-closed timeline.", sec),
            StudioNotificationType.SUCCESS
        )
    }
}

internal fun MainViewModel.reorderVideoSegmentBySubtitleCueImpl(cueId: String, moveUp: Boolean) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val sortedCues = current.subtitles.sortedBy { it.startUs }
    val index = sortedCues.indexOfFirst { it.id == cueId }
    if (index < 0) return
    val targetIndex = if (moveUp) index - 1 else index + 1
    if (targetIndex !in sortedCues.indices) return

    val firstIdx = minOf(index, targetIndex)
    val secondIdx = maxOf(index, targetIndex)
    val cueA = sortedCues[firstIdx]
    val cueB = sortedCues[secondIdx]
    val durA = (cueA.endUs - cueA.startUs).coerceAtLeast(150_000L)
    val durB = (cueB.endUs - cueB.startUs).coerceAtLeast(150_000L)
    val gapBetween = (cueB.startUs - cueA.endUs).coerceAtLeast(0L)

    // Swap the underlying video segments on the primary video track if clips overlap both cues
    val updatedTracks = current.tracks.map { track ->
        if (track.type != TrackType.VIDEO || track.clips.isEmpty()) {
            track
        } else {
            val orderedClips = track.clips.sortedBy { it.timelineStartUs }
            val clipIdxA = orderedClips.indexOfFirst { c ->
                val cEnd = c.timelineStartUs + TimelineEngine.clipDurationUs(c)
                cEnd > cueA.startUs && c.timelineStartUs < cueA.endUs
            }
            val clipIdxB = orderedClips.indexOfFirst { c ->
                val cEnd = c.timelineStartUs + TimelineEngine.clipDurationUs(c)
                cEnd > cueB.startUs && c.timelineStartUs < cueB.endUs
            }
            if (clipIdxA >= 0 && clipIdxB >= 0 && clipIdxA != clipIdxB) {
                val mutable = orderedClips.toMutableList()
                val temp = mutable[clipIdxA]
                mutable[clipIdxA] = mutable[clipIdxB]
                mutable[clipIdxB] = temp
                var cursorUs = 0L
                val tightened = mutable.map { c ->
                    val d = TimelineEngine.clipDurationUs(c).coerceAtLeast(80_000L)
                    val shifted = c.copy(timelineStartUs = cursorUs)
                    cursorUs += d
                    shifted
                }
                track.copy(clips = tightened)
            } else if (clipIdxA >= 0 && clipIdxA == clipIdxB) {
                // Both sentences sit inside a single long clip — slice out A & B and swap them!
                val base = orderedClips[clipIdxA]
                val baseEndUs = base.timelineStartUs + TimelineEngine.clipDurationUs(base)
                val speed = base.speed.coerceIn(0.1f, 8.0f)
                val pieces = mutableListOf<EditorClip>()
                fun sliceRange(segStart: Long, segEnd: Long, suffix: String): EditorClip? {
                    val d = segEnd - segStart
                    if (d < 80_000L) return null
                    val srcOff = ((segStart - base.timelineStartUs) * speed).toLong().coerceAtLeast(0L)
                    val srcDur = (d * speed).toLong().coerceAtLeast(80_000L)
                    val tStart = (base.sourceStartUs + srcOff).coerceAtLeast(0L)
                    val tEnd = (tStart + srcDur).coerceAtMost(base.sourceEndUs.coerceAtLeast(tStart + 80_000L))
                    return base.copy(
                        id = "clip_${java.util.UUID.randomUUID().toString().take(8)}_$suffix",
                        sourceStartUs = tStart,
                        sourceEndUs = tEnd
                    )
                }
                sliceRange(base.timelineStartUs, cueA.startUs, "pre")?.let { pieces += it }
                val segA = sliceRange(cueA.startUs, cueA.endUs, "a")
                val segMid = sliceRange(cueA.endUs, cueB.startUs, "mid")
                val segB = sliceRange(cueB.startUs, cueB.endUs, "b")
                val segPost = sliceRange(cueB.endUs, baseEndUs, "post")
                if (segB != null) pieces += segB
                if (segMid != null) pieces += segMid
                if (segA != null) pieces += segA
                if (segPost != null) pieces += segPost

                if (pieces.isNotEmpty()) {
                    val rebuilt = orderedClips.toMutableList()
                    rebuilt.removeAt(clipIdxA)
                    rebuilt.addAll(clipIdxA, pieces)
                    var cursorUs = 0L
                    val tightened = rebuilt.map { c ->
                        val d = TimelineEngine.clipDurationUs(c).coerceAtLeast(80_000L)
                        val shifted = c.copy(timelineStartUs = cursorUs)
                        cursorUs += d
                        shifted
                    }
                    track.copy(clips = tightened)
                } else {
                    track
                }
            } else {
                track
            }
        }
    }

    val newCueB = cueB.copy(
        startUs = cueA.startUs,
        endUs = cueA.startUs + durB
    )
    val newCueA = cueA.copy(
        startUs = newCueB.endUs + gapBetween,
        endUs = newCueB.endUs + gapBetween + durA
    )
    val reorderedCues = sortedCues.toMutableList().apply {
        this[firstIdx] = newCueB
        this[secondIdx] = newCueA
    }

    val updated = SubtitleFormatter.syncSubtitlesToProject(
        current.copy(tracks = updatedTracks),
        reorderedCues
    )
    if (updated != current) {
        commandStack.pushBeforeEdit(current)
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        viewModelScope.launch { container.projectRepository.saveProject(updated) }
        showStudioNotification("Reordered video segment by transcript.", StudioNotificationType.SUCCESS)
    }
}

internal fun MainViewModel.setTranslationModeImpl(mode: TranslationEngineMode) {
    _translationMode.value = mode
}

internal fun MainViewModel.setTargetTranslationLanguageImpl(language: TranslationLanguage) {
    _targetTranslationLanguage.value = language
}

internal fun MainViewModel.setSubtitleDisplayModeImpl(mode: SubtitleDisplayMode) {
    _subtitleDisplayMode.value = mode
}

internal fun MainViewModel.translateProjectSubtitlesImpl(forceRefresh: Boolean) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project
    if (current == null) {
        _translationUiState.value = TranslationUiState.Error("Open a project before translating subtitles.")
        return
    }
    if (current.subtitles.isEmpty()) {
        _translationUiState.value = TranslationUiState.Error("Generate or add at least one subtitle cue first.")
        return
    }
    val subtitleTrack = current.tracks.firstOrNull { it.type == TrackType.SUBTITLE }
    if (subtitleTrack?.locked == true) {
        _translationUiState.value = TranslationUiState.Error("Subtitle track is locked. Unlock it to translate cues.")
        return
    }

    val mode = _translationMode.value
    val targetLanguage = _targetTranslationLanguage.value
    val nmtPackInstalled = hasTranslationModelInstalled() || modelStates.value.any {
        (it.id.contains("opus_mt", ignoreCase = true) ||
            it.id.contains("nllb", ignoreCase = true) ||
            it.id.contains("translate", ignoreCase = true)) &&
            it.installStatus == ModelInstallStatus.INSTALLED.name
    }

    activeCanvasAiJob?.cancel()
    activeCanvasAiJob = viewModelScope.launch {
        _canvasAiOverlayState.value = com.kimo.features.studio.CanvasAiOverlayState(
            isWorking = true,
            title = if (mode == TranslationEngineMode.GEMINI_ASSIST_WITH_LOCAL_FALLBACK) "Gemini Translate" else "Caption Translate",
            statusHint = "Translating ${current.subtitles.size} cues into ${targetLanguage.label}…",
            canCancel = true
        )
        _translationUiState.value = TranslationUiState.Translating(
            if (mode == TranslationEngineMode.GEMINI_ASSIST_WITH_LOCAL_FALLBACK) {
                "Translating ${current.subtitles.size} cues into ${targetLanguage.label} with Gemini Assist (offline fallback ready)…"
            } else {
                "Translating ${current.subtitles.size} cues into ${targetLanguage.label} offline…"
            }
        )
        try {
            val result = container.hybridSubtitleTranslationEngine.translate(
                cues = current.subtitles,
                mode = mode,
                targetLanguage = targetLanguage,
                nmtPackInstalled = nmtPackInstalled,
                forceRefresh = forceRefresh
            )
            val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: current
            val updated = SubtitleFormatter.syncSubtitlesToProject(latest, result.translatedCues)
            commandStack.pushBeforeEdit(latest)
            syncUndoRedoFlags()
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            container.projectRepository.saveProject(updated)
            _translationUiState.value = TranslationUiState.Ready(result)
            showStudioNotification(
                message = "Translated ${result.translatedCues.size} cues to ${targetLanguage.label}.",
                type = StudioNotificationType.SUCCESS
            )
        } catch (e: CancellationException) {
            _translationUiState.value = TranslationUiState.Idle
            throw e
        } catch (e: Exception) {
            _translationUiState.value = TranslationUiState.Error(
                e.localizedMessage ?: "Subtitle translation failed."
            )
        } finally {
            _canvasAiOverlayState.value = com.kimo.features.studio.CanvasAiOverlayState()
        }
    }
}

internal fun MainViewModel.updateSubtitleCueTranslationImpl(cueId: String, translatedText: String?) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val subtitleTrack = current.tracks.firstOrNull { it.type == TrackType.SUBTITLE }
    if (subtitleTrack?.locked == true) {
        showStudioNotification("Subtitle track is locked.", StudioNotificationType.WARNING)
        return
    }
    val cleanTranslated = translatedText?.trim()?.takeIf { it.isNotEmpty() }
    val updatedCues = current.subtitles.map { cue ->
        if (cue.id == cueId) {
            cue.copy(
                translatedText = cleanTranslated,
                targetLanguage = if (cleanTranslated != null) {
                    cue.targetLanguage ?: _targetTranslationLanguage.value.code
                } else {
                    null
                }
            )
        } else {
            cue
        }
    }
    val updated = SubtitleFormatter.syncSubtitlesToProject(current, updatedCues)
    if (updated != current) {
        commandStack.pushBeforeEdit(current)
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        viewModelScope.launch { container.projectRepository.saveProject(updated) }
        showStudioNotification("Subtitle translation updated.", StudioNotificationType.INFO)
    }
}

internal fun MainViewModel.clearSubtitleTranslationsImpl() {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val subtitleTrack = current.tracks.firstOrNull { it.type == TrackType.SUBTITLE }
    if (subtitleTrack?.locked == true) {
        showStudioNotification("Subtitle track is locked.", StudioNotificationType.WARNING)
        return
    }
    val updatedCues = current.subtitles.map { cue ->
        cue.copy(translatedText = null, targetLanguage = null)
    }
    val updated = SubtitleFormatter.syncSubtitlesToProject(current, updatedCues)
    if (updated != current) {
        commandStack.pushBeforeEdit(current)
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        _translationUiState.value = TranslationUiState.Idle
        viewModelScope.launch { container.projectRepository.saveProject(updated) }
        showStudioNotification("Cleared subtitle translations.", StudioNotificationType.INFO)
    }
}

internal fun MainViewModel.updateSubtitleStyleImpl(style: SubtitleStyleSpec) {
    updateActiveProject(recordHistory = true) { project ->
        project.copy(subtitleStyle = style)
    }
}

internal fun MainViewModel.applySubtitlePresetImpl(preset: SubtitleTemplatePreset) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val newStyle = SubtitleStyleEngine.presetSpec(
        preset = preset,
        brandKit = current.brandKit,
        preserveBurnIn = current.subtitleStyle.burnInOnExport
    )
    updateActiveProject(recordHistory = true) { project ->
        project.copy(subtitleStyle = newStyle)
    }
    showStudioNotification("Applied ${preset.label} subtitle style.", StudioNotificationType.SUCCESS)
}

internal fun MainViewModel.updateActiveProjectAudioEnhancementImpl(
    spec: AudioEnhancementSpec,
    applyOnlyToSelectedClip: Boolean) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val targetClipId = _selectedClipId.value
    pushContinuousHistorySnapshot(current, "Audio Mix & Cleanup")
    val updatedTracks = current.tracks.map { track ->
        track.copy(
            clips = track.clips.map { clip ->
                if (applyOnlyToSelectedClip && targetClipId != null && clip.id != targetClipId) {
                    clip
                } else {
                    clip.copy(
                        audioEnhancement = spec.copy(
                            volume = spec.volume.coerceIn(0f, 1.5f),
                            muted = spec.muted,
                            fadeInUs = spec.fadeInUs.coerceAtLeast(0L),
                            fadeOutUs = spec.fadeOutUs.coerceAtLeast(0L),
                            suppressionStrength = spec.suppressionStrength.coerceIn(0f, 1f),
                            voiceIsolationLevel = spec.voiceIsolationLevel.coerceIn(0f, 1f),
                            voiceClarityBoost = spec.voiceClarityBoost.coerceIn(0f, 1f),
                            loudnessTargetLufs = spec.loudnessTargetLufs.coerceIn(-24f, -10f),
                            pitchFactor = spec.pitchFactor.coerceIn(0.65f, 1.45f),
                            humReduction = spec.humReduction.coerceIn(0f, 1f),
                            hissReduction = spec.hissReduction.coerceIn(0f, 1f),
                            windReduction = spec.windReduction.coerceIn(0f, 1f),
                            eqLowDb = spec.eqLowDb.coerceIn(-12f, 12f),
                            eqMidDb = spec.eqMidDb.coerceIn(-12f, 12f),
                            eqHighDb = spec.eqHighDb.coerceIn(-12f, 12f),
                            compressionAmount = spec.compressionAmount.coerceIn(0f, 1f),
                            reverbWetMix = spec.reverbWetMix.coerceIn(0f, 0.75f),
                            pan = spec.pan.coerceIn(-1f, 1f)
                        )
                    )
                }
            }
        )
    }
    val updated = current.copy(tracks = updatedTracks)
    if (updated != current) {
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        scheduleDebouncedProjectSave(project = updated, actionLabel = "Audio Mix & Cleanup")
    }
}

internal fun MainViewModel.startLiveVoiceoverRecordingImpl() {
    container.liveVoiceoverRecorder.startRecording(viewModelScope)
}

internal fun MainViewModel.pauseLiveVoiceoverRecordingImpl() {
    container.liveVoiceoverRecorder.pauseRecording()
}

internal fun MainViewModel.resumeLiveVoiceoverRecordingImpl() {
    container.liveVoiceoverRecorder.resumeRecording()
}

internal fun MainViewModel.stopLiveVoiceoverRecordingImpl() {
    container.liveVoiceoverRecorder.stopRecording()
}

internal fun MainViewModel.toggleLiveVoiceoverPreviewImpl() {
    container.liveVoiceoverRecorder.togglePreviewPlayback()
}

internal fun MainViewModel.discardLiveVoiceoverRecordingImpl() {
    container.liveVoiceoverRecorder.discardTake()
}

internal fun MainViewModel.saveRecordedVoiceoverToTimelineImpl(
    startUs: Long,
    autoDuckBackground: Boolean,
    enhancements: AudioEnhancementSpec
) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val snapshot = container.liveVoiceoverRecorder.state.value
    val filePath = snapshot.recordedFilePath ?: return
    if (snapshot.recordedDurationUs <= 0L) return
    val voiceTrack = current.tracks.firstOrNull { it.type == TrackType.VOICEOVER }
    if (voiceTrack?.locked == true) {
        showStudioNotification("Voiceover track is locked. Unlock it first.", StudioNotificationType.WARNING)
        return
    }
    container.liveVoiceoverRecorder.stopPlayback()
    val updated = com.kimo.core.audio.LiveVoiceoverRecorder.attachRecordedVoiceoverToProject(
        project = current,
        filePath = filePath,
        durationUs = snapshot.recordedDurationUs,
        startUs = startUs,
        autoDuckBackground = autoDuckBackground,
        enhancements = enhancements
    )
    commandStack.pushBeforeEdit(current)
    syncUndoRedoFlags()
    _activeProjectState.value = ProjectLoadState.Ready(updated)
    val newClip = updated.tracks.firstOrNull { it.type == TrackType.VOICEOVER }?.clips?.lastOrNull()
    if (voiceTrack != null && newClip != null) {
        selectClip(voiceTrack.id, newClip.id)
    }
    persistProjectImmediately(updated)
    // Reset recorder state without deleting the attached WAV file
    container.liveVoiceoverRecorder.discardTakeQuietResetOnly()
    showStudioNotification("Saved mic voiceover to Voiceover track.", StudioNotificationType.SUCCESS)
}

internal fun MainViewModel.captureNoiseProfileForActiveAudioImpl() {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val selectedClipId = _selectedClipId.value
    val clip = current.tracks.flatMap { it.clips }.firstOrNull { it.id == selectedClipId }
        ?: current.tracks.flatMap { it.clips }.firstOrNull()
    val asset = clip?.let { c -> current.assets.firstOrNull { it.id == c.assetId } }
    if (asset == null) {
        showStudioNotification("Add or select an audio/video clip first.", StudioNotificationType.WARNING)
        return
    }
    viewModelScope.launch {
        val floor = com.kimo.core.audio.LiveVoiceoverRecorder.captureNoiseFloorFromAsset(
            context = container.appContext,
            asset = asset
        )
        if (floor == null) {
            showStudioNotification("No decoded audio found to sample room noise.", StudioNotificationType.WARNING)
        } else {
            val baseSpec = clip.audioEnhancement
            val calibrated = baseSpec.copy(
                noiseCleanEnabled = true,
                denoiseModeAuto = false,
                capturedNoiseFloorRms = floor,
                suppressionStrength = (0.45f + floor * 3.5f).coerceIn(0.45f, 0.92f)
            )
            updateActiveProjectAudioEnhancement(calibrated)
            showStudioNotification(
                "Captured noise floor profile (${String.format(java.util.Locale.US, "%.4f", floor)} RMS).",
                StudioNotificationType.SUCCESS
            )
        }
    }
}

internal fun MainViewModel.resetAudioDenoiseSpecImpl() {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val selectedClipId = _selectedClipId.value
    val existing = current.tracks.flatMap { it.clips }.firstOrNull { it.id == selectedClipId }?.audioEnhancement
        ?: AudioEnhancementSpec()
    updateActiveProjectAudioEnhancement(
        existing.copy(
            noiseCleanEnabled = false,
            preset = NoiseCleanPreset.STUDIO_SPEECH,
            denoiseModeAuto = true,
            suppressionStrength = 0.0f,
            voiceIsolationLevel = 0.0f,
            voiceClarityBoost = 0.0f,
            humReduction = 0.0f,
            hissReduction = 0.0f,
            windReduction = 0.0f,
            capturedNoiseFloorRms = null
        )
    )
    showStudioNotification("Reset denoise parameters to bypass.", StudioNotificationType.INFO)
}

internal fun MainViewModel.updateTrackVolumeImpl(trackId: String, volume: Float) {
    val clamped = volume.coerceIn(0f, 1.5f)
    updateActiveProject(recordHistory = false) { project ->
        project.copy(
            tracks = project.tracks.map { track ->
                if (track.id == trackId) {
                    track.copy(
                        clips = track.clips.map { clip ->
                            clip.copy(audioEnhancement = clip.audioEnhancement.copy(volume = clamped))
                        }
                    )
                } else {
                    track
                }
            }
        )
    }
}

internal fun MainViewModel.generateOfflineVoiceoverImpl(
    scriptText: String,
    language: VoiceoverLanguage,
    speechRate: Float,
    pitch: Float,
    startUs: Long,
    autoDuckBackground: Boolean,
    voiceProfile: VoiceCharacterPreset) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project
    if (current == null) {
        _voiceoverUiState.value = VoiceoverUiState.Error("Open a project before generating a voiceover.")
        return
    }
    val voiceTrack = current.tracks.firstOrNull { it.type == TrackType.VOICEOVER }
    if (voiceTrack?.locked == true) {
        _voiceoverUiState.value = VoiceoverUiState.Error("Voiceover track is locked. Unlock it first.")
        return
    }
    if (scriptText.isBlank()) {
        _voiceoverUiState.value = VoiceoverUiState.Error("Enter narration script text first.")
        return
    }

    viewModelScope.launch {
        _voiceoverUiState.value = VoiceoverUiState.Generating(
            "Synthesizing ${language.label} voiceover offline on-device…"
        )
        try {
            val result = container.offlineTtsVoiceoverEngine.synthesizeToWav(
                scriptText = scriptText,
                language = language,
                speechRate = speechRate,
                pitch = pitch
            )
            val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: current
            val updated = OfflineTtsVoiceoverEngine.attachVoiceoverToProject(
                project = latest,
                scriptText = scriptText,
                result = result,
                startUs = startUs,
                autoDuckBackground = autoDuckBackground,
                pitchFactor = pitch,
                voiceProfile = voiceProfile
            )
            commandStack.pushBeforeEdit(latest)
            syncUndoRedoFlags()
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            container.projectRepository.saveProject(updated)
            _voiceoverUiState.value = VoiceoverUiState.Ready(result)
            showStudioNotification(
                message = "Added offline voiceover clip to Voiceover track.",
                type = StudioNotificationType.SUCCESS
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _voiceoverUiState.value = VoiceoverUiState.Error(
                e.localizedMessage ?: "Offline voiceover generation failed."
            )
        }
    }
}

internal fun MainViewModel.analyzeFillersForProjectImpl(
    sourceTarget: com.kimo.core.asr.CaptionSourceTarget,
    mode: com.kimo.core.asr.FillerRemovalMode,
    customWordsRaw: String,
    minPauseMs: Long
) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val resolution = com.kimo.core.asr.MultiSourceCaptionEngine.resolveSources(
        project = current,
        selectedTrackId = _selectedTrackId.value,
        selectedClipId = _selectedClipId.value,
        target = sourceTarget
    )
    val sources = when (resolution) {
        is com.kimo.core.asr.CaptionSourceResolution.Empty -> {
            _fillerRemovalUiState.value = _fillerRemovalUiState.value.copy(
                isAnalyzing = false,
                candidates = emptyList(),
                lastNotice = resolution.reason
            )
            return
        }
        is com.kimo.core.asr.CaptionSourceResolution.Resolved -> resolution.sources
    }
    viewModelScope.launch {
        _fillerRemovalUiState.value = _fillerRemovalUiState.value.copy(
            isAnalyzing = true,
            lastNotice = null
        )
        try {
            val summary = com.kimo.core.asr.FillerWordDetector.analyzeProject(
                context = container.appContext,
                project = current,
                sources = sources,
                mode = mode,
                customDictionaryRaw = customWordsRaw,
                minPauseMs = minPauseMs
            )
            val initialCandidates = if (mode == com.kimo.core.asr.FillerRemovalMode.MANUAL_REVIEW_ONLY) {
                summary.candidates.map { it.copy(accepted = false) }
            } else {
                summary.candidates
            }
            _fillerRemovalUiState.value = _fillerRemovalUiState.value.copy(
                isAnalyzing = false,
                candidates = initialCandidates,
                lastNotice = summary.notice
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _fillerRemovalUiState.value = _fillerRemovalUiState.value.copy(
                isAnalyzing = false,
                lastNotice = e.localizedMessage ?: "Filler analysis failed."
            )
        }
    }
}

internal fun MainViewModel.toggleFillerCandidateAcceptedImpl(candidateId: String) {
    val cur = _fillerRemovalUiState.value
    _fillerRemovalUiState.value = cur.copy(
        candidates = cur.candidates.map {
            if (it.id == candidateId) it.copy(accepted = !it.accepted) else it
        }
    )
}

internal fun MainViewModel.setAllFillerCandidatesAcceptedImpl(accepted: Boolean) {
    val cur = _fillerRemovalUiState.value
    _fillerRemovalUiState.value = cur.copy(
        candidates = cur.candidates.map { it.copy(accepted = accepted) }
    )
}

internal fun MainViewModel.setPreserveMusicAndVoiceoverForFillersImpl(preserve: Boolean) {
    _fillerRemovalUiState.value = _fillerRemovalUiState.value.copy(
        preserveMusicAndVoiceover = preserve
    )
}

internal fun MainViewModel.applyAcceptedFillerCutsImpl() {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val ui = _fillerRemovalUiState.value
    val accepted = ui.candidates.filter { it.accepted }
    if (accepted.isEmpty()) {
        showStudioNotification("Select at least one filler or pause to cut.", StudioNotificationType.INFO)
        return
    }
    preFillerCutSnapshot = current
    val next = com.kimo.core.asr.FillerCutEngine.applyAcceptedFillerCuts(
        project = current,
        candidates = accepted,
        preserveIndependentMusicAndVoiceover = ui.preserveMusicAndVoiceover
    )
    commandStack.pushBeforeEdit(current, "Remove Fillers")
    syncUndoRedoFlags()
    _activeProjectState.value = ProjectLoadState.Ready(next)
    pruneStaleTimelineSelection(next)
    persistProjectImmediately(next)
    val savedSec = (current.durationUs - next.durationUs).coerceAtLeast(0L) / 1_000_000f
    _fillerRemovalUiState.value = ui.copy(
        hasAppliedFillerCuts = true,
        candidates = emptyList(),
        lastNotice = "Applied ${accepted.size} clean cuts (saved ${String.format(java.util.Locale.US, "%.1f", savedSec)}s)."
    )
    showStudioNotification(
        "Trimmed ${accepted.size} fillers cleanly without modifying original videos.",
        StudioNotificationType.SUCCESS
    )
}

internal fun MainViewModel.undoAllFillerCutsImpl() {
    val prev = preFillerCutSnapshot ?: return
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    commandStack.pushBeforeEdit(current)
    syncUndoRedoFlags()
    _activeProjectState.value = ProjectLoadState.Ready(prev)
    pruneStaleTimelineSelection(prev)
    persistProjectImmediately(prev)
    preFillerCutSnapshot = null
    _fillerRemovalUiState.value = _fillerRemovalUiState.value.copy(
        hasAppliedFillerCuts = false,
        lastNotice = "Restored timeline before filler cuts."
    )
    showStudioNotification("Restored pre-filler timeline.", StudioNotificationType.INFO)
}

internal fun MainViewModel.addSoundLibraryItemToTimelineImpl(
    item: com.kimo.core.audio.SoundLibraryItem,
    startUs: Long,
    replaceClipId: String?) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    viewModelScope.launch {
        val readyItem = com.kimo.core.audio.SoundLibraryCatalog.ensureSoundFileReady(container.appContext, item)
        val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: current
        val updated = com.kimo.core.audio.SoundLibraryCatalog.attachSoundToProject(
            project = latest,
            item = readyItem,
            startUs = startUs,
            targetClipIdToReplace = replaceClipId
        )
        commandStack.pushBeforeEdit(latest)
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        _waveformsByKey.value = _waveformsByKey.value + ("snd_${readyItem.id}" to readyItem.waveformBars)
        persistProjectImmediately(updated)
        scheduleAudioExtractionAndWaveforms(updated.id)
        showStudioNotification(
            if (replaceClipId != null) "Replaced clip audio with ${readyItem.name}." else "Added ${readyItem.name} to ${readyItem.targetTrackType.displayLabel}.",
            StudioNotificationType.SUCCESS
        )
    }
}

internal fun MainViewModel.updateSelectedClipImageDurationUsImpl(newDurationUs: Long) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val trackId = _selectedTrackId.value ?: return
    val clipId = _selectedClipId.value ?: return
    val clampedDur = newDurationUs.coerceIn(500_000L, 20_000_000L)
    commandStack.pushBeforeEdit(current, "Image Duration")
    syncUndoRedoFlags()
    val updatedTracks = current.tracks.map { track ->
        if (track.id != trackId || track.locked) track
        else track.copy(
            clips = track.clips.map { clip ->
                if (clip.id != clipId) clip
                else {
                    val nextEnd = clip.sourceStartUs + clampedDur
                    val updatedKfs = if (clip.kenBurnsPreset != KenBurnsPreset.NONE) {
                        MotionPresetEngine.generateKeyframesForKenBurns(clip.kenBurnsPreset, clampedDur)
                    } else {
                        clip.keyframes
                    }
                    clip.copy(sourceEndUs = nextEnd, keyframes = updatedKfs)
                }
            }
        )
    }
    val baseNext = current.copy(
        tracks = updatedTracks,
        updatedAt = System.currentTimeMillis()
    )
    val next = baseNext.copy(durationUs = TimelineEngine.computeProjectDurationUs(baseNext))
    _activeProjectState.value = ProjectLoadState.Ready(next)
    persistProjectImmediately(next)
}

internal fun MainViewModel.updateSelectedClipImageStyleImpl(
    maskShape: ImageMaskShape,
    borderWidthDp: Float,
    borderColorHex: Long,
    backgroundColorHex: Long?,
    blendTintHex: Long?
) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val trackId = _selectedTrackId.value ?: return
    val clipId = _selectedClipId.value ?: return
    commandStack.pushBeforeEdit(current, "Image Style & Mask")
    syncUndoRedoFlags()
    val updatedTracks = current.tracks.map { track ->
        if (track.id != trackId || track.locked) track
        else track.copy(
            clips = track.clips.map { clip ->
                if (clip.id != clipId) clip
                else clip.copy(
                    imageMaskShape = maskShape,
                    borderWidthDp = borderWidthDp.coerceIn(0f, 16f),
                    borderColorHex = borderColorHex,
                    backgroundColorHex = backgroundColorHex,
                    blendTintHex = blendTintHex
                )
            }
        )
    }
    val next = current.copy(tracks = updatedTracks, updatedAt = System.currentTimeMillis())
    _activeProjectState.value = ProjectLoadState.Ready(next)
    persistProjectImmediately(next)
}

internal fun MainViewModel.applyKenBurnsPresetToSelectedClipImpl(preset: KenBurnsPreset) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val trackId = _selectedTrackId.value ?: return
    val clipId = _selectedClipId.value ?: return
    commandStack.pushBeforeEdit(current, "Ken Burns: ${preset.label}")
    syncUndoRedoFlags()
    val next = MotionPresetEngine.applyKenBurnsPresetToClip(current, trackId, clipId, preset)
        .copy(updatedAt = System.currentTimeMillis())
    _activeProjectState.value = ProjectLoadState.Ready(next)
    persistProjectImmediately(next)
    showStudioNotification("Applied Ken Burns: ${preset.label}.", StudioNotificationType.INFO)
}

internal fun MainViewModel.addStickerGraphicToTimelineImpl(specId: String, insertAtUs: Long) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    viewModelScope.launch {
        val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: current
        val (updated, sel) = withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.kimo.core.media.LocalStickerGraphicPack.attachGraphicToProject(
                context = container.appContext,
                project = latest,
                specId = specId,
                insertAtUs = insertAtUs
            )
        }
        commandStack.pushBeforeEdit(latest, "Add Graphic")
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        _selectedTrackId.value = sel.first
        _selectedClipId.value = sel.second
        persistProjectImmediately(updated)
        showStudioNotification("Added transparent graphic overlay to timeline.", StudioNotificationType.SUCCESS)
    }
}

internal fun MainViewModel.addStudioAssetToTimelineImpl(
    item: com.kimo.core.assets.StudioAssetItem,
    customization: com.kimo.core.assets.AssetStyleCustomization,
    insertAtUs: Long
) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    viewModelScope.launch {
        val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: current
        val (updated, sel) = withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.kimo.core.assets.AssetLibraryRepository.attachAssetToProject(
                context = container.appContext,
                project = latest,
                item = item,
                customization = customization,
                insertAtUs = insertAtUs
            )
        }
        commandStack.pushBeforeEdit(latest, "Add ${item.title}")
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        _selectedTrackId.value = sel.first
        _selectedClipId.value = sel.second
        persistProjectImmediately(updated)
        showStudioNotification("Added ${item.title} to ${item.trackType.displayLabel}.", StudioNotificationType.SUCCESS)
    }
}

internal fun MainViewModel.setSelectedAsrModelIdImpl(modelId: String?) {
    viewModelScope.launch { container.settingsRepository.setSelectedAsrModelId(modelId) }
    _onDemandModelPrompt.update { prompt ->
        if (prompt != null && prompt.requiredModels.any { it.category == ModelCategory.SPEECH_TO_TEXT }) {
            prompt.copy(selectedModelId = modelId)
        } else prompt
    }
}

internal fun MainViewModel.setSelectedVisionModelIdImpl(modelId: String?) {
    viewModelScope.launch { container.settingsRepository.setSelectedVisionModelId(modelId) }
    _onDemandModelPrompt.update { prompt ->
        if (prompt != null && prompt.requiredModels.any { it.category == ModelCategory.VISION }) {
            prompt.copy(selectedModelId = modelId)
        } else prompt
    }
}

internal fun MainViewModel.setOptimizeForFasterEditingImpl(enabled: Boolean) {
    viewModelScope.launch { container.settingsRepository.setOptimizeForFasterEditing(enabled) }
    if (enabled) {
        (_activeProjectState.value as? ProjectLoadState.Ready)?.project?.id?.let { projectId ->
            enqueueProxyGenerationForProject(projectId)
        }
    }
}

internal fun MainViewModel.setSimpleStudioModeImpl(enabled: Boolean) {
    viewModelScope.launch { container.settingsRepository.setSimpleStudioMode(enabled) }
    if (enabled) {
        _isCompoundMultiSelectMode.value = false
        _multiSelectedClipIds.value = emptySet()
        _timelineTrimMode.value = com.kimo.core.model.TimelineTrimMode.NORMAL
    }
    showStudioNotification(
        message = if (enabled) "Simple Mode — focused tools for fast edits" else "Pro Mode — full timeline & grading suite",
        type = StudioNotificationType.INFO
    )
}

internal fun MainViewModel.enqueueProxyGenerationForProjectImpl(projectId: String) {
    if (!settings.value.optimizeForFasterEditing) return
    proxyGenerationJob?.cancel()
    proxyGenerationJob = viewModelScope.launch(container.dispatchers.io) {
        val initialSnapshot = (_activeProjectState.value as? ProjectLoadState.Ready)
            ?.project
            ?.takeIf { it.id == projectId }
        val has4kOrHighRes = initialSnapshot?.assets?.any {
            maxOf(it.width ?: 0, it.height ?: 0) >= 1920
        } == true
        // Start faster for 4K / high-res projects so scrubbing switches to 540p proxies rapidly
        delay(if (has4kOrHighRes) 600L else 1200L)
        val snapshot = (_activeProjectState.value as? ProjectLoadState.Ready)
            ?.project
            ?.takeIf { it.id == projectId }
            ?: return@launch

        // Prioritize heaviest / 4K video clips first so scrubbing unlocks immediately
        val prioritizedAssets = snapshot.assets.sortedByDescending {
            (it.width ?: 0).toLong() * (it.height ?: 0).toLong()
        }
        for (asset in prioritizedAssets) {
            ensureActive()
            if (!settings.value.optimizeForFasterEditing) break
            if (!container.proxyMediaManager.shouldGenerateProxy(asset)) continue
            val generatedPath = runCatching {
                container.proxyMediaManager.ensureProxyGenerated(asset)
            }.getOrNull() ?: continue

            val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: break
            if (latest.id != projectId) break
            val updated = latest.copy(
                assets = latest.assets.map { cur ->
                    if (cur.id == asset.id && cur.proxyPath != generatedPath) {
                        cur.copy(proxyPath = generatedPath)
                    } else {
                        cur
                    }
                }
            )
            if (updated != latest) {
                _activeProjectState.value = ProjectLoadState.Ready(updated)
                runCatching { container.projectRepository.saveProject(updated) }
            }
        }
    }
}
