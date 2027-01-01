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
 * Extracted local AI model registry, vision specs & Canvas AI Edit Director ops from [MainViewModel].
 */

internal fun MainViewModel.selectedVisionModelSpecImpl(): LocalModelSpec? {
    val id = settings.value.selectedVisionModelId ?: return null
    return modelCatalog.firstOrNull { it.id == id && it.category == ModelCategory.VISION }
}

internal fun MainViewModel.isSelectedAsrModelInstalledImpl(): Boolean {
    val resolved = selectedAsrModelSpec()
    if (resolved != null && isModelInstalled(resolved.id)) return true
    return container.resolveInstalledWhisperModelFiles(_asrLanguage.value, settings.value.selectedAsrModelId) != null
}

internal fun MainViewModel.isSelectedVisionModelInstalledImpl(): Boolean {
    val id = settings.value.selectedVisionModelId ?: return false
    return isModelInstalled(id)
}

internal fun MainViewModel.hasAnyAsrModelInstalledImpl(): Boolean {
    if (isSelectedAsrModelInstalled()) return true
    val asrIds = modelCatalog.filter { it.category == ModelCategory.SPEECH_TO_TEXT }.map { it.id }.toSet()
    return modelStates.value.any {
        it.id in asrIds && it.installStatus == ModelInstallStatus.INSTALLED.name
    }
}

internal fun MainViewModel.hasTranslationModelInstalledImpl(): Boolean {
    val trIds = modelCatalog.filter { it.category == ModelCategory.TRANSLATION }.map { it.id }.toSet()
    return modelStates.value.any {
        it.id in trIds && it.installStatus == ModelInstallStatus.INSTALLED.name
    }
}

internal fun MainViewModel.resolveAsrModelsForLanguageImpl(language: AsrLanguage): List<LocalModelSpec> {
    val allAsr = modelCatalog.filter { it.category == ModelCategory.SPEECH_TO_TEXT }
    val preferredIds = when (language) {
        AsrLanguage.ENGLISH -> listOf(
            "oriserve_hinglish_swift_onnx",
            "oriserve_hinglish_apex_onnx",
            "whisper_tiny_en_onnx",
            "whisper_tiny_multi_onnx",
            "whisper_small_multi_onnx",
            "shruti_hi_en"
        )
        AsrLanguage.TAMIL -> listOf(
            "shruti_ta",
            "oriserve_hinglish_apex_onnx",
            "whisper_tiny_multi_onnx",
            "whisper_small_multi_onnx",
            "shruti_hi_en"
        )
        AsrLanguage.BENGALI -> listOf(
            "shruti_bn",
            "oriserve_hinglish_apex_onnx",
            "whisper_tiny_multi_onnx",
            "whisper_small_multi_onnx",
            "shruti_hi_en"
        )
        else -> listOf(
            "oriserve_hinglish_swift_onnx",
            "oriserve_hinglish_apex_onnx",
            "whisper_tiny_multi_onnx",
            "whisper_small_multi_onnx",
            "whisper_tiny_en_onnx",
            "shruti_hi_en"
        )
    }
    val byId = allAsr.associateBy { it.id }
    val ordered = preferredIds.mapNotNull { byId[it] } + allAsr.filter { it.id !in preferredIds }
    return ordered.distinctBy { it.id }
}

internal fun MainViewModel.openOnDemandModelPromptForAsrImpl() {
    val lang = _asrLanguage.value
    _onDemandModelPrompt.value = OnDemandModelPrompt(
        title = "Speech Models",
        description = "Choose an offline speech pack for ${lang.label} captions (none default).",
        requiredModels = resolveAsrModelsForLanguage(lang),
        selectedModelId = settings.value.selectedAsrModelId,
        onSelectModel = ::setSelectedAsrModelId,
        continueLabel = "Generate",
        allowContinueWithoutModel = false,
        onContinue = { generateAutoSubtitles(forceRefresh = true) }
    )
}

internal fun MainViewModel.openOnDemandModelPromptForVisionImpl() {
    val visionModels = modelCatalog.filter { it.category == ModelCategory.VISION }
    _onDemandModelPrompt.value = OnDemandModelPrompt(
        title = "Vision Models",
        description = "Choose an on-device face, subject, or segmentation pack (none default).",
        requiredModels = visionModels,
        selectedModelId = settings.value.selectedVisionModelId,
        onSelectModel = ::setSelectedVisionModelId,
        continueLabel = "Scan Clip",
        allowContinueWithoutModel = true,
        skipActionLabel = "Done",
        onContinue = { analyzeSelectedOrFirstAsset(forceRefresh = true) }
    )
}

internal fun MainViewModel.openOnDemandModelPromptForTranslationImpl() {
    val translationModels = modelCatalog.filter { it.category == ModelCategory.TRANSLATION }
    _onDemandModelPrompt.value = OnDemandModelPrompt(
        title = "Translation Pack",
        description = "Offline English ↔ Hindi subtitle translation.",
        requiredModels = translationModels,
        selectedModelId = translationModels.firstOrNull { isModelInstalled(it.id) }?.id,
        continueLabel = "Translate",
        allowContinueWithoutModel = false,
        onContinue = { translateProjectSubtitles(forceRefresh = true) }
    )
}

internal fun MainViewModel.dismissOnDemandModelPromptImpl() {
    _onDemandModelPrompt.value = null
}

internal fun MainViewModel.verifyModelImpl(spec: LocalModelSpec) {
    viewModelScope.launch {
        val (ok, message) = container.modelDownloadManager.verifyInstalledModel(spec)
        showStudioNotification(
            message = "${spec.name}: $message",
            type = if (ok) StudioNotificationType.SUCCESS else StudioNotificationType.WARNING
        )
    }
}

internal fun MainViewModel.setAiAnalysisModeImpl(mode: AiAnalysisMode) {
    _aiAnalysisMode.value = mode
}

internal fun MainViewModel.clearAiAnalysisImpl() {
    _aiAnalysisState.value = AiAnalysisUiState.Idle
}

internal fun MainViewModel.analyzeSelectedOrFirstAssetImpl(forceRefresh: Boolean) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project
    if (current == null) {
        _aiAnalysisState.value = AiAnalysisUiState.Error("Open a project before running AI analysis.")
        return
    }

    val selectedClip = current.tracks
        .firstOrNull { it.id == _selectedTrackId.value }
        ?.clips?.firstOrNull { it.id == _selectedClipId.value }

    val targetAsset = selectedClip?.assetId?.let { id ->
        current.assets.firstOrNull { it.id == id }
    } ?: current.assets.firstOrNull { it.mediaType != MediaType.AUDIO }
        ?: current.assets.firstOrNull()

    if (targetAsset == null) {
        _aiAnalysisState.value = AiAnalysisUiState.Error(
            "Import at least one photo or video clip to analyze framing and highlight cuts."
        )
        return
    }

    val mode = _aiAnalysisMode.value
    val mirageInstalled = isSelectedVisionModelInstalled()

    activeCanvasAiJob?.cancel()
    activeCanvasAiJob = viewModelScope.launch {
        _aiAnalysisState.value = AiAnalysisUiState.Analyzing(
            message = if (mode == AiAnalysisMode.GEMINI_WITH_LOCAL_FALLBACK) {
                "Analyzing \"${targetAsset.displayName}\" with Gemini AI (auto offline fallback)…"
            } else {
                "Analyzing \"${targetAsset.displayName}\" offline on-device…"
            }
        )
        _canvasAiOverlayState.value = com.kimo.features.studio.CanvasAiOverlayState(
            isWorking = true,
            title = if (mode == AiAnalysisMode.GEMINI_WITH_LOCAL_FALLBACK) "Gemini Vision" else "On-Device Vision",
            statusHint = "Scanning framing & highlight moments…",
            canCancel = true
        )
        try {
            val result = container.hybridMediaAnalyzer.analyze(
                asset = targetAsset,
                mode = mode,
                promptNotes = current.notes,
                mirageInstalled = mirageInstalled,
                forceRefresh = forceRefresh
            )
            _aiAnalysisState.value = AiAnalysisUiState.Ready(result)
        } catch (e: CancellationException) {
            _aiAnalysisState.value = AiAnalysisUiState.Idle
            throw e
        } catch (e: Exception) {
            _aiAnalysisState.value = AiAnalysisUiState.Error(
                e.localizedMessage ?: "Media analysis failed."
            )
        } finally {
            _canvasAiOverlayState.value = com.kimo.features.studio.CanvasAiOverlayState()
        }
    }
}

internal fun MainViewModel.cancelCanvasAiJobImpl() {
    activeCanvasAiJob?.cancel()
    activeCanvasAiJob = null
    _canvasAiOverlayState.value = com.kimo.features.studio.CanvasAiOverlayState()
    showStudioNotification("Stopped AI task.", StudioNotificationType.INFO)
}

internal fun MainViewModel.updateProjectDepthTypographyImpl(spec: com.kimo.core.model.DepthTypographySpec) {
    if (_compoundEditPath.value.isNotEmpty()) {
        showStudioNotification("Exit compound group to edit Depth Text.", StudioNotificationType.INFO)
        return
    }
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    commandStack.pushBeforeEdit(current, label = "Update Depth Text")
    syncUndoRedoFlags()
    val updated = current.withUpdatedDepthTypographyItem(spec)
        .copy(updatedAt = System.currentTimeMillis())
    _activeProjectState.value = ProjectLoadState.Ready(updated)
    persistProjectImmediately(updated)
}

internal fun MainViewModel.disableProjectDepthTypographyItemsImpl(ids: Set<String>) {
    if (ids.isEmpty()) return
    if (_compoundEditPath.value.isNotEmpty()) {
        showStudioNotification("Exit compound group to edit Depth Text.", StudioNotificationType.INFO)
        return
    }
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val items = current.effectiveDepthTypographyItems()
    var nextProject = current
    var changed = false
    items.forEach { item ->
        if (item.id in ids && item.enabled) {
            nextProject = nextProject.withUpdatedDepthTypographyItem(item.copy(enabled = false))
            changed = true
        }
    }
    if (!changed) return
    commandStack.pushBeforeEdit(current, label = "Hide Depth Text")
    syncUndoRedoFlags()
    val updated = nextProject.copy(updatedAt = System.currentTimeMillis())
    _activeProjectState.value = ProjectLoadState.Ready(updated)
    persistProjectImmediately(updated)
}

internal fun MainViewModel.addProjectDepthTypographyImpl(spec: com.kimo.core.model.DepthTypographySpec): String? {
    if (_compoundEditPath.value.isNotEmpty()) {
        showStudioNotification("Exit compound group to add Depth Text.", StudioNotificationType.INFO)
        return null
    }
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return null
    commandStack.pushBeforeEdit(current, label = "Add Depth Text")
    syncUndoRedoFlags()
    val updated = current.withAddedDepthTypographyItem(spec)
        .copy(updatedAt = System.currentTimeMillis())
    _activeProjectState.value = ProjectLoadState.Ready(updated)
    persistProjectImmediately(updated)
    return updated.depthTypographyItems.lastOrNull()?.id
}

internal fun MainViewModel.removeProjectDepthTypographyImpl(id: String) {
    if (_compoundEditPath.value.isNotEmpty()) {
        showStudioNotification("Exit compound group to remove Depth Text.", StudioNotificationType.INFO)
        return
    }
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    commandStack.pushBeforeEdit(current, label = "Remove Depth Text")
    syncUndoRedoFlags()
    val updated = current.withRemovedDepthTypographyItem(id)
        .copy(updatedAt = System.currentTimeMillis())
    _activeProjectState.value = ProjectLoadState.Ready(updated)
    persistProjectImmediately(updated)
}

internal fun MainViewModel.updateProjectVisualElementsImpl(
    elements: List<com.kimo.core.visualelements.VisualElement>,
    label: String
) {
    if (_compoundEditPath.value.isNotEmpty()) {
        showStudioNotification("Exit compound group to edit Props.", StudioNotificationType.INFO)
        return
    }
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    commandStack.pushBeforeEdit(current, label = label.ifBlank { "Updated props" })
    syncUndoRedoFlags()
    val updated = current.copy(visualElements = elements, updatedAt = System.currentTimeMillis())
    _activeProjectState.value = ProjectLoadState.Ready(updated)
    persistProjectImmediately(updated)
}

internal fun MainViewModel.runAutonomousAiEditPipelineImpl(options: com.kimo.core.ai.AiAutoEditOptions) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    activeCanvasAiJob?.cancel()
    activeCanvasAiJob = viewModelScope.launch {
        _canvasAiOverlayState.value = com.kimo.features.studio.CanvasAiOverlayState(
            isWorking = true,
            title = "Autonomous AI Director",
            statusHint = "1/5 Analyzing video context, motion & audio…",
            canCancel = true
        )
        try {
            // Ensure waveforms exist for primary audio/video clips so silence trim & beat detection are accurate
            val primaryClip = current.tracks
                .firstOrNull { it.type.isVisualTrack && it.clips.isNotEmpty() }
                ?.clips?.firstOrNull()
            if (primaryClip != null) {
                val asset = current.assets.firstOrNull { it.id == primaryClip.assetId }
                val wfKey = primaryClip.waveformCacheKey
                if (asset != null && _waveformsByKey.value[wfKey].isNullOrEmpty()) {
                    val wf = kotlinx.coroutines.withTimeoutOrNull(3_500L) {
                        withContext(Dispatchers.IO) {
                            runCatching {
                                AudioExtractionManager.ensureWaveformForAsset(container.appContext, asset)
                            }.getOrNull()
                        }
                    }
                    if (wf != null && wf.second.isNotEmpty()) {
                        _waveformsByKey.update { cur ->
                            val extra = if (!wfKey.isNullOrBlank()) {
                                mapOf(wf.first to wf.second, wfKey to wf.second)
                            } else {
                                mapOf(wf.first to wf.second)
                            }
                            cur + extra
                        }
                    }
                }
            }

            val captionHook: (suspend (EditorProject) -> EditorProject)? = if (options.autoCaptions) {
                { proj ->
                    val resolution = com.kimo.core.asr.MultiSourceCaptionEngine.resolveSources(
                        project = proj,
                        selectedTrackId = _selectedTrackId.value,
                        selectedClipId = _selectedClipId.value,
                        target = _captionConfig.value.sourceTarget
                    )
                    if (resolution is com.kimo.core.asr.CaptionSourceResolution.Resolved) {
                        val asrMode = AsrEngineMode.GEMINI_ASSIST_WITH_LOCAL_FALLBACK
                        val result = com.kimo.core.asr.MultiSourceCaptionEngine.generateMultiSourceCaptions(
                            context = container.appContext,
                            hybridAsrEngine = container.hybridAsrEngine,
                            sources = resolution.sources,
                            mode = asrMode,
                            language = _asrLanguage.value,
                            config = _captionConfig.value,
                            scriptNotes = proj.notes,
                            shrutiModelInstalled = isSelectedAsrModelInstalled(),
                            preferredModelId = selectedAsrModelSpec()?.id ?: settings.value.selectedAsrModelId,
                            forceRefresh = false
                        )
                        if (result.cues.isNotEmpty()) {
                            SubtitleFormatter.syncSubtitlesToProject(proj, result.cues)
                        } else proj
                    } else proj
                }
            } else null

            val outcome = container.autonomousAiEditPipeline.executeFullPipeline(
                project = current,
                options = options,
                waveformsByKey = _waveformsByKey.value,
                onEnsureCaptions = captionHook,
                onStageUpdate = { stage ->
                    _canvasAiOverlayState.value = _canvasAiOverlayState.value.copy(statusHint = stage)
                }
            )

            when (outcome) {
                is com.kimo.core.ai.AutonomousAiPipelineOutcome.Success -> {
                    val latestBefore = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: current
                    commandStack.pushBeforeEdit(latestBefore, "AI Auto-Edit (${options.vibe.label})")
                    syncUndoRedoFlags()

                    val finalProject = outcome.updatedProject
                    _activeProjectState.value = ProjectLoadState.Ready(finalProject)
                    _lastAutonomousAiReport.value = outcome.report
                    persistProjectImmediately(finalProject)
                    showStudioNotification(
                        "AI Auto-Edit applied: ${outcome.report.toCompactBadgeSummary()}",
                        StudioNotificationType.SUCCESS
                    )
                }
                is com.kimo.core.ai.AutonomousAiPipelineOutcome.Failure -> {
                    showStudioNotification(outcome.message, StudioNotificationType.WARNING)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            showStudioNotification(
                e.localizedMessage ?: "Autonomous AI Edit failed.",
                StudioNotificationType.WARNING
            )
        } finally {
            _canvasAiOverlayState.value = com.kimo.features.studio.CanvasAiOverlayState()
        }
    }
}

internal fun MainViewModel.runCanvasAiEditDirectorImpl(prompt: String) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val cleanPrompt = prompt.trim().ifBlank {
        "Enhance color, motion, voice clarity, and add a bold behind-subject hook title"
    }
    activeCanvasAiJob?.cancel()
    activeCanvasAiJob = viewModelScope.launch {
        _canvasAiOverlayState.value = com.kimo.features.studio.CanvasAiOverlayState(
            isWorking = true,
            title = "Gemini AI Director",
            statusHint = "Reading your timeline & video frames…",
            canCancel = true
        )
        try {
            val previewBitmaps = withContext(Dispatchers.IO) {
                extractCanvasPreviewBitmaps(current, maxFrames = 2)
            }
            val subtitleSample = current.subtitles.take(8).joinToString(" ") { it.originalText }
            val outcome = container.kimoGeminiGateway.planCanvasAiEdit(
                prompt = cleanPrompt,
                projectName = current.name,
                durationSec = (current.durationUs.coerceAtLeast(3_000_000L)) / 1_000_000.0,
                existingSubtitleSample = subtitleSample,
                previewFrames = previewBitmaps,
                onStatusUpdate = { status ->
                    _canvasAiOverlayState.value = _canvasAiOverlayState.value.copy(statusHint = status)
                }
            )
            previewBitmaps.forEach { if (!it.isRecycled) it.recycle() }

            when (outcome) {
                is com.kimo.core.ai.GeminiGatewayOutcome.Success -> {
                    val plan = outcome.data
                    val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: current
                    commandStack.pushBeforeEdit(latest)
                    syncUndoRedoFlags()

                    var updated = latest
                    val targetPair = resolveSelectedOrFirstVisualClip(updated, null)
                    if (targetPair != null) {
                        val (trackId, clipId) = targetPair
                        val motionId = runCatching { MotionPresetId.valueOf(plan.motionPreset) }
                            .getOrDefault(MotionPresetId.KEN_BURNS)
                        updated = MotionPresetEngine.applyMotionPresetToClip(
                            project = updated,
                            trackId = trackId,
                            clipId = clipId,
                            presetId = motionId
                        )
                        val lookId = runCatching {
                            if (plan.visualLook.equals("NONE", ignoreCase = true)) null
                            else VisualEffectPresetId.valueOf(plan.visualLook)
                        }.getOrNull()
                        if (lookId != null) {
                            updated = MotionPresetEngine.toggleEffectOnClip(
                                project = updated,
                                trackId = trackId,
                                clipId = clipId,
                                preset = lookId
                            )
                        }
                        updated = updated.copy(
                            tracks = updated.tracks.map { track ->
                                if (track.id != trackId) track
                                else track.copy(
                                    clips = track.clips.map { clip ->
                                        if (clip.id != clipId) clip
                                        else {
                                            val baseGrade = clip.colorGrade
                                            clip.copy(
                                                speed = plan.targetSpeed.toFloat().coerceIn(0.75f, 1.35f),
                                                colorGrade = baseGrade.copy(
                                                    enabled = true,
                                                    exposure = (baseGrade.exposure + plan.exposureDelta.toFloat()).coerceIn(-0.4f, 0.45f),
                                                    contrast = (baseGrade.contrast + plan.contrastDelta.toFloat()).coerceIn(-0.3f, 0.45f),
                                                    saturation = (baseGrade.saturation + plan.saturationDelta.toFloat()).coerceIn(-0.35f, 0.45f),
                                                    temperature = (baseGrade.temperature + plan.warmthDelta.toFloat()).coerceIn(-0.35f, 0.35f)
                                                )
                                            )
                                        }
                                    }
                                )
                            }
                        )
                    }

                    if (plan.enableVoiceDenoise) {
                        val noisePreset = runCatching { NoiseCleanPreset.valueOf(plan.voiceDenoisePreset) }
                            .getOrDefault(NoiseCleanPreset.STUDIO_SPEECH)
                        updated = updated.copy(
                            tracks = updated.tracks.map { track ->
                                if (track.type == TrackType.VIDEO || track.type == TrackType.AUDIO) {
                                    track.copy(
                                        clips = track.clips.map { clip ->
                                            clip.copy(
                                                audioEnhancement = clip.audioEnhancement.copy(
                                                    noiseCleanEnabled = true,
                                                    preset = noisePreset
                                                )
                                            )
                                        }
                                    )
                                } else track
                            }
                        )
                    }

                    val subPreset = SubtitleTemplatePreset.entries.firstOrNull {
                        it.id.equals(plan.captionStyleId, ignoreCase = true)
                    }
                    if (subPreset != null) {
                        updated = updated.copy(
                            subtitleStyle = SubtitleStyleEngine.presetSpec(subPreset, updated.brandKit)
                        )
                    }

                    if (plan.applyDepthTypography && plan.depthTypography != null) {
                        updated = updated.copy(
                            depthTypography = mapSuggestionToDepthTypographySpec(plan.depthTypography)
                        )
                    }

                    updated = updated.copy(updatedAt = System.currentTimeMillis())
                    _activeProjectState.value = ProjectLoadState.Ready(updated)
                    persistProjectImmediately(updated)
                    showStudioNotification(plan.summary, StudioNotificationType.SUCCESS)
                }
                is com.kimo.core.ai.GeminiGatewayOutcome.Unavailable -> {
                    showStudioNotification(outcome.reason, StudioNotificationType.WARNING)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            showStudioNotification(
                e.localizedMessage ?: "AI Edit Director failed.",
                StudioNotificationType.WARNING
            )
        } finally {
            _canvasAiOverlayState.value = com.kimo.features.studio.CanvasAiOverlayState()
        }
    }
}

internal fun MainViewModel.aiStyleDepthTypographyImpl() {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    activeCanvasAiJob?.cancel()
    activeCanvasAiJob = viewModelScope.launch {
        _canvasAiOverlayState.value = com.kimo.features.studio.CanvasAiOverlayState(
            isWorking = true,
            title = "Gemini Cutout Type",
            statusHint = "Styling behind-subject typography…",
            canCancel = true
        )
        try {
            val frame = withContext(Dispatchers.IO) {
                extractCanvasPreviewBitmaps(current, maxFrames = 1).firstOrNull()
            }
            val contextHint = buildString {
                append(current.name)
                if (current.notes.isNotBlank()) append(" — ${current.notes.take(180)}")
                val firstSub = current.subtitles.firstOrNull()?.originalText
                if (!firstSub.isNullOrBlank()) append(" — $firstSub")
            }
            val outcome = container.kimoGeminiGateway.styleBehindSubjectTypography(
                topicOrNotes = contextHint,
                currentHeadline = current.depthTypography.headline,
                previewFrame = frame,
                onStatusUpdate = { status ->
                    _canvasAiOverlayState.value = _canvasAiOverlayState.value.copy(statusHint = status)
                }
            )
            frame?.let { if (!it.isRecycled) it.recycle() }

            when (outcome) {
                is com.kimo.core.ai.GeminiGatewayOutcome.Success -> {
                    val spec = mapSuggestionToDepthTypographySpec(outcome.data)
                    val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: current
                    commandStack.pushBeforeEdit(latest)
                    syncUndoRedoFlags()
                    val updated = latest.copy(
                        depthTypography = spec,
                        updatedAt = System.currentTimeMillis()
                    )
                    _activeProjectState.value = ProjectLoadState.Ready(updated)
                    persistProjectImmediately(updated)
                    showStudioNotification(
                        "Styled behind-subject title: \"${spec.headline}\"",
                        StudioNotificationType.SUCCESS
                    )
                }
                is com.kimo.core.ai.GeminiGatewayOutcome.Unavailable -> {
                    showStudioNotification(outcome.reason, StudioNotificationType.WARNING)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            showStudioNotification(
                e.localizedMessage ?: "Failed to style behind-subject title.",
                StudioNotificationType.WARNING
            )
        } finally {
            _canvasAiOverlayState.value = com.kimo.features.studio.CanvasAiOverlayState()
        }
    }
}

internal fun MainViewModel.runAiBeatSyncAutoPaceImpl() {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val visualTrack = current.tracks.firstOrNull { it.type.isVisualTrack && it.clips.isNotEmpty() }
    if (visualTrack == null) {
        showStudioNotification("Add a video clip first before running AI Beat-Sync.", StudioNotificationType.WARNING)
        return
    }
    activeCanvasAiJob?.cancel()
    activeCanvasAiJob = viewModelScope.launch {
        _canvasAiOverlayState.value = com.kimo.features.studio.CanvasAiOverlayState(
            isWorking = true,
            title = "Gemini Beat-Sync",
            statusHint = "Detecting audio rhythm & beat drops…",
            canCancel = true
        )
        try {
            val audioClip = current.tracks.firstOrNull { it.type.isAudioTrack && it.clips.isNotEmpty() }
                ?.clips?.firstOrNull()
                ?: visualTrack.clips.first()
            val audioAsset = current.assets.firstOrNull { it.id == audioClip.assetId }
            val cacheKey = audioClip.waveformCacheKey ?: audioAsset?.let { "wf_${it.id}" } ?: ""
            var peaks = _waveformsByKey.value[cacheKey].orEmpty()
            if (peaks.isEmpty() && audioAsset != null) {
                val resolved = withContext(container.dispatchers.io) {
                    runCatching {
                        AudioExtractionManager.ensureWaveformForAsset(container.appContext, audioAsset)
                    }.getOrNull()
                }
                if (resolved != null && resolved.second.isNotEmpty()) {
                    peaks = resolved.second
                    _waveformsByKey.update { cur -> cur + (resolved.first to resolved.second) }
                }
            }
            val totalDurUs = current.durationUs.coerceAtLeast(TimelineEngine.clipDurationUs(audioClip))
            val effectivePeaks = if (peaks.isNotEmpty()) {
                peaks
            } else {
                val count = ((totalDurUs / 500_000L).toInt() * 4).coerceIn(16, 96)
                List(count) { idx -> if (idx % 4 == 0) 0.94f else 0.26f }
            }
            val beatUs = AudioExtractionManager.detectBeatMarkersUs(
                peaks = effectivePeaks,
                durationUs = totalDurUs,
                sensitivity = 0.52f
            )
            val beatTimesSec = beatUs.map { it / 1_000_000.0 }
            val outcome = container.kimoGeminiGateway.planBeatSyncedEdit(
                beatTimesSec = beatTimesSec,
                totalDurationSec = totalDurUs / 1_000_000.0,
                clipCount = visualTrack.clips.size,
                projectName = current.name,
                onStatusUpdate = { status ->
                    _canvasAiOverlayState.value = _canvasAiOverlayState.value.copy(statusHint = status)
                }
            )
            when (outcome) {
                is com.kimo.core.ai.GeminiGatewayOutcome.Success -> {
                    val plan = outcome.data
                    val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: current
                    commandStack.pushBeforeEdit(latest, "AI Beat-Sync")
                    syncUndoRedoFlags()

                    val rampPoints = when (plan.speedRampStyle.uppercase()) {
                        "PULSE_DROP" -> listOf(
                            com.kimo.core.model.SpeedRampPoint(0f, 1.0f),
                            com.kimo.core.model.SpeedRampPoint(0.28f, 1.45f),
                            com.kimo.core.model.SpeedRampPoint(0.45f, 0.72f),
                            com.kimo.core.model.SpeedRampPoint(0.75f, 1.25f),
                            com.kimo.core.model.SpeedRampPoint(1f, 1.0f)
                        )
                        "SMOOTH_SURGE" -> listOf(
                            com.kimo.core.model.SpeedRampPoint(0f, 0.9f),
                            com.kimo.core.model.SpeedRampPoint(0.5f, 1.35f),
                            com.kimo.core.model.SpeedRampPoint(1f, 1.0f)
                        )
                        "HERO_SLOWMO" -> listOf(
                            com.kimo.core.model.SpeedRampPoint(0f, 1.15f),
                            com.kimo.core.model.SpeedRampPoint(0.35f, 0.6f),
                            com.kimo.core.model.SpeedRampPoint(0.70f, 0.65f),
                            com.kimo.core.model.SpeedRampPoint(1f, 1.1f)
                        )
                        else -> emptyList()
                    }

                    val transitionDurMs = plan.transitionDurationMs.toLong().coerceIn(180L, 520L)
                    val motionId = runCatching { MotionPresetId.valueOf(plan.motionPreset) }
                        .getOrDefault(MotionPresetId.KEN_BURNS)

                    var updated = latest.copy(
                        tracks = latest.tracks.map { track ->
                            if (track.id != visualTrack.id) track
                            else track.copy(
                                clips = track.clips.mapIndexed { idx, clip ->
                                    val clipStartUs = clip.timelineStartUs
                                    val clipEndUs = clipStartUs + TimelineEngine.clipDurationUs(clip)
                                    val localBeats = beatUs.filter { it in clipStartUs..clipEndUs }
                                        .map { it - clipStartUs }
                                    clip.copy(
                                        beatMarkersUs = if (localBeats.isNotEmpty()) localBeats else beatUs.take(12),
                                        inTransition = if (idx > 0) {
                                            ClipTransitionSpec(type = plan.transitionType, durationMs = transitionDurMs)
                                        } else clip.inTransition,
                                        speedRampPresetName = if (rampPoints.isNotEmpty() && idx == 0) plan.speedRampStyle else clip.speedRampPresetName,
                                        speedRampPoints = if (rampPoints.isNotEmpty() && idx == 0) rampPoints else clip.speedRampPoints
                                    )
                                }
                            )
                        }
                    )

                    visualTrack.clips.firstOrNull()?.let { firstClip ->
                        updated = MotionPresetEngine.applyMotionPresetToClip(
                            project = updated,
                            trackId = visualTrack.id,
                            clipId = firstClip.id,
                            presetId = motionId
                        )
                    }

                    if (updated.depthTypography.enabled) {
                        val titleStartUs = (plan.depthTitleStartSec.coerceAtLeast(0.0) * 1_000_000.0).toLong()
                            .coerceAtMost((totalDurUs - 1_500_000L).coerceAtLeast(0L))
                        val spanUs = (updated.depthTypography.endUs - updated.depthTypography.startUs)
                            .coerceIn(2_000_000L, 6_000_000L)
                        updated = updated.copy(
                            depthTypography = updated.depthTypography.copy(
                                startUs = titleStartUs,
                                endUs = (titleStartUs + spanUs).coerceAtMost(totalDurUs.coerceAtLeast(titleStartUs + 1_500_000L))
                            )
                        )
                    }

                    updated = updated.copy(updatedAt = System.currentTimeMillis())
                    _activeProjectState.value = ProjectLoadState.Ready(updated)
                    persistProjectImmediately(updated)
                    showStudioNotification(
                        "${plan.summary} (${beatUs.size} beats synced)",
                        StudioNotificationType.SUCCESS
                    )
                }
                is com.kimo.core.ai.GeminiGatewayOutcome.Unavailable -> {
                    showStudioNotification(outcome.reason, StudioNotificationType.WARNING)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            showStudioNotification(
                e.localizedMessage ?: "AI Beat-Sync failed.",
                StudioNotificationType.WARNING
            )
        } finally {
            _canvasAiOverlayState.value = com.kimo.features.studio.CanvasAiOverlayState()
        }
    }
}

internal fun MainViewModel.runAiBrollAndPunchInDirectorImpl() {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val visualTrack = current.tracks.firstOrNull { it.type.isVisualTrack && it.clips.isNotEmpty() }
    if (visualTrack == null) {
        showStudioNotification("Add a video clip first before running AI Punch-Ins.", StudioNotificationType.WARNING)
        return
    }
    activeCanvasAiJob?.cancel()
    activeCanvasAiJob = viewModelScope.launch {
        _canvasAiOverlayState.value = com.kimo.features.studio.CanvasAiOverlayState(
            isWorking = true,
            title = "Gemini B-Roll & Punch-In",
            statusHint = "Analyzing spoken hooks & visual beats…",
            canCancel = true
        )
        try {
            val totalDurUs = current.durationUs.coerceAtLeast(3_000_000L)
            val usedAssetIds = current.tracks.flatMap { it.clips }.map { it.assetId }.toSet()
            val unusedBrollAssets = current.assets
                .filter { it.mediaType != MediaType.AUDIO && it.id !in usedAssetIds }
                .map { it.id to it.displayName }

            val outcome = container.kimoGeminiGateway.planPunchInsAndCallouts(
                cues = current.subtitles,
                notes = current.notes,
                totalDurationSec = totalDurUs / 1_000_000.0,
                availableBrollAssets = unusedBrollAssets,
                projectName = current.name,
                onStatusUpdate = { status ->
                    _canvasAiOverlayState.value = _canvasAiOverlayState.value.copy(statusHint = status)
                }
            )
            when (outcome) {
                is com.kimo.core.ai.GeminiGatewayOutcome.Success -> {
                    val plan = outcome.data
                    val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: current
                    commandStack.pushBeforeEdit(latest, "AI Punch-Ins & Callouts")
                    syncUndoRedoFlags()

                    var updated = latest
                    var punchInCount = 0
                    var calloutCount = 0
                    var brollCount = 0

                    plan.items.take(6).forEach { item ->
                        val startUs = (item.timeSec.coerceAtLeast(0.2) * 1_000_000.0).toLong()
                            .coerceAtMost((totalDurUs - 600_000L).coerceAtLeast(0L))
                        val durUs = (item.durationSec.coerceIn(0.9, 3.0) * 1_000_000.0).toLong()

                        when (item.actionType.uppercase()) {
                            "PUNCH_IN" -> {
                                val targetClip = updated.tracks
                                    .firstOrNull { it.id == visualTrack.id }
                                    ?.clips
                                    ?.firstOrNull { clip ->
                                        val end = clip.timelineStartUs + TimelineEngine.clipDurationUs(clip)
                                        startUs in clip.timelineStartUs..end
                                    }
                                    ?: updated.tracks.firstOrNull { it.id == visualTrack.id }?.clips?.firstOrNull()

                                if (targetClip != null) {
                                    val localStart = (startUs - targetClip.timelineStartUs).coerceAtLeast(0L)
                                    val clipDur = TimelineEngine.clipDurationUs(targetClip)
                                    val rampIn = (localStart + 220_000L).coerceAtMost(clipDur)
                                    val rampOut = (localStart + durUs).coerceAtMost(clipDur)
                                    val zoom = item.zoomScale.toFloat().coerceIn(1.08f, 1.24f)
                                    val kfPrefix = "ai_punch_${UUID.randomUUID().toString().take(6)}"
                                    val newKfs = listOf(
                                        Keyframe("${kfPrefix}_sx0", localStart, KeyframeProperty.SCALE_X, 1.0f),
                                        Keyframe("${kfPrefix}_sy0", localStart, KeyframeProperty.SCALE_Y, 1.0f),
                                        Keyframe("${kfPrefix}_sx1", rampIn, KeyframeProperty.SCALE_X, zoom),
                                        Keyframe("${kfPrefix}_sy1", rampIn, KeyframeProperty.SCALE_Y, zoom),
                                        Keyframe("${kfPrefix}_sx2", rampOut, KeyframeProperty.SCALE_X, 1.0f),
                                        Keyframe("${kfPrefix}_sy2", rampOut, KeyframeProperty.SCALE_Y, 1.0f)
                                    )
                                    updated = updated.copy(
                                        tracks = updated.tracks.map { track ->
                                            if (track.id != visualTrack.id) track
                                            else track.copy(
                                                clips = track.clips.map { clip ->
                                                    if (clip.id != targetClip.id) clip
                                                    else clip.copy(
                                                        keyframes = (clip.keyframes + newKfs).sortedBy { it.timeOffsetUs }
                                                    )
                                                }
                                            )
                                        }
                                    )
                                    punchInCount++
                                }
                            }
                            "CALLOUT" -> {
                                val text = item.calloutText.trim().take(28)
                                if (text.isNotBlank()) {
                                    val style = TextOverlayStyleSpec(
                                        fontSizeSp = 26f,
                                        textColorHex = 0xFFFFFFFFL,
                                        accentColorHex = 0xFF38BDF8L,
                                        backgroundColorHex = 0xCC0F172AL,
                                        backgroundAlpha = 0.85f,
                                        cornerRadiusDp = 12f,
                                        motion = TextOverlayMotion.POP_IN
                                    )
                                    val (withCallout, _) = TimelineEngine.addTextOverlayClip(
                                        project = updated,
                                        text = text.uppercase(),
                                        startUs = startUs,
                                        durationUs = durUs,
                                        style = style
                                    )
                                    updated = withCallout
                                    calloutCount++
                                }
                            }
                            "BROLL_CUTAWAY" -> {
                                val brollAsset = updated.assets.firstOrNull {
                                    it.id == item.brollAssetId && it.mediaType != MediaType.AUDIO
                                }
                                if (brollAsset != null) {
                                    val brollClip = EditorClip(
                                        id = "broll_${UUID.randomUUID().toString().take(8)}",
                                        assetId = brollAsset.id,
                                        label = brollAsset.displayName,
                                        timelineStartUs = startUs,
                                        sourceStartUs = 0L,
                                        sourceEndUs = durUs.coerceAtMost(brollAsset.durationUs ?: durUs),
                                        transform = TransformSpec(scaleX = 0.92f, scaleY = 0.92f),
                                        inTransition = ClipTransitionSpec(type = "cross_dissolve", durationMs = 240L)
                                    )
                                    val overlayTrack = updated.tracks.firstOrNull {
                                        it.type == TrackType.OVERLAY && !it.locked
                                    }
                                    updated = updated.copy(
                                        tracks = if (overlayTrack != null) {
                                            updated.tracks.map { t ->
                                                if (t.id == overlayTrack.id) {
                                                    t.copy(clips = (t.clips + brollClip).sortedBy { it.timelineStartUs })
                                                } else t
                                            }
                                        } else {
                                            updated.tracks + EditorTrack(
                                                id = "track_overlay_${UUID.randomUUID().toString().take(6)}",
                                                name = "B-Roll Overlay",
                                                type = TrackType.OVERLAY,
                                                clips = listOf(brollClip),
                                                visible = true
                                            )
                                        }
                                    )
                                    brollCount++
                                }
                            }
                        }
                    }

                    updated = updated.copy(updatedAt = System.currentTimeMillis())
                    _activeProjectState.value = ProjectLoadState.Ready(updated)
                    persistProjectImmediately(updated)
                    val parts = buildList {
                        if (punchInCount > 0) add("$punchInCount punch-in(s)")
                        if (calloutCount > 0) add("$calloutCount callout(s)")
                        if (brollCount > 0) add("$brollCount B-roll cut(s)")
                    }
                    val msg = if (parts.isNotEmpty()) {
                        "Inserted ${parts.joinToString(", ")}."
                    } else {
                        plan.summary
                    }
                    showStudioNotification(msg, StudioNotificationType.SUCCESS)
                }
                is com.kimo.core.ai.GeminiGatewayOutcome.Unavailable -> {
                    showStudioNotification(outcome.reason, StudioNotificationType.WARNING)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            showStudioNotification(
                e.localizedMessage ?: "AI B-Roll & Punch-In Director failed.",
                StudioNotificationType.WARNING
            )
        } finally {
            _canvasAiOverlayState.value = com.kimo.features.studio.CanvasAiOverlayState()
        }
    }
}

internal fun MainViewModel.saveActiveProjectAsCustomTemplateImpl(name: String) {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    val cleanName = name.trim().ifBlank { current.name }.take(28)
    viewModelScope.launch {
        val firstVisualClip = current.tracks
            .firstOrNull { it.type.isVisualTrack }
            ?.clips?.firstOrNull()
        val presetId = "custom_${UUID.randomUUID().toString().take(8)}"
        val subtitlePresetId = current.subtitleStyle.templateId.ifBlank { "hormozi" }
        val resolvedAspect = when {
            current.width > current.height -> AspectRatioPreset.LANDSCAPE_16_9
            current.width == current.height -> AspectRatioPreset.SQUARE_1_1
            else -> AspectRatioPreset.PORTRAIT_9_16
        }
        val preset = MotionTemplatePreset(
            id = presetId,
            name = cleanName,
            category = "Custom",
            description = if (current.depthTypography.enabled) {
                "Saved look • \"${current.depthTypography.headline.ifBlank { cleanName }}\""
            } else {
                "Saved custom Studio look & caption style"
            },
            defaultAspect = resolvedAspect,
            defaultDurationSec = ((current.durationUs / 1_000_000L).toInt()).coerceIn(5, 60),
            tags = listOf("custom", "cutout", "studio"),
            motionPresetId = firstVisualClip?.motionRecipeId ?: MotionPresetId.KEN_BURNS.name,
            subtitleTemplateId = subtitlePresetId,
            accentHex = current.depthTypography.accentColorHex,
            headlineSample = current.depthTypography.headline.ifBlank { cleanName.uppercase() }
        )
        val saved = com.kimo.core.storage.SavedCustomTemplate(
            preset = preset,
            depthTypography = current.depthTypography,
            colorGrade = firstVisualClip?.colorGrade?.takeIf { it.enabled },
            subtitleStyle = current.subtitleStyle,
            createdAtMs = System.currentTimeMillis()
        )
        container.customTemplateRepository.saveTemplate(saved)
        container.cloudSyncCoordinator.pushCustomTemplate(saved)
        showStudioNotification(
            "Saved \"$cleanName\" to your Templates deck.",
            StudioNotificationType.SUCCESS
        )
    }
}

internal fun MainViewModel.deleteCustomTemplateImpl(presetId: String) {
    viewModelScope.launch {
        container.customTemplateRepository.deleteTemplate(presetId)
        container.cloudSyncCoordinator.deleteCloudCustomTemplate(presetId)
        showStudioNotification("Removed custom template.", StudioNotificationType.INFO)
    }
}

internal fun MainViewModel.aiPolishCaptionsImpl() {
    val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
    if (current.subtitles.isEmpty()) {
        showStudioNotification("Add or generate captions before running Gemini polish.", StudioNotificationType.INFO)
        return
    }
    activeCanvasAiJob?.cancel()
    activeCanvasAiJob = viewModelScope.launch {
        _canvasAiOverlayState.value = com.kimo.features.studio.CanvasAiOverlayState(
            isWorking = true,
            title = "Gemini Caption Polish",
            statusHint = "Tightening ${current.subtitles.size} caption cues…",
            canCancel = true
        )
        try {
            val outcome = container.kimoGeminiGateway.polishCaptions(
                cues = current.subtitles,
                onStatusUpdate = { status ->
                    _canvasAiOverlayState.value = _canvasAiOverlayState.value.copy(statusHint = status)
                }
            )
            when (outcome) {
                is com.kimo.core.ai.GeminiGatewayOutcome.Success -> {
                    val polishedById = outcome.data.items.associateBy { it.id }
                    val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: current
                    val nextCues = latest.subtitles.map { cue ->
                        val polished = polishedById[cue.id]
                        if (polished != null && polished.text.isNotBlank()) {
                            cue.copy(originalText = polished.text.trim())
                        } else cue
                    }
                    commandStack.pushBeforeEdit(latest)
                    syncUndoRedoFlags()
                    val updated = SubtitleFormatter.syncSubtitlesToProject(latest, nextCues)
                    _activeProjectState.value = ProjectLoadState.Ready(updated)
                    persistProjectImmediately(updated)
                    showStudioNotification(outcome.data.summary, StudioNotificationType.SUCCESS)
                }
                is com.kimo.core.ai.GeminiGatewayOutcome.Unavailable -> {
                    showStudioNotification(outcome.reason, StudioNotificationType.WARNING)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            showStudioNotification(
                e.localizedMessage ?: "Caption polish failed.",
                StudioNotificationType.WARNING
            )
        } finally {
            _canvasAiOverlayState.value = com.kimo.features.studio.CanvasAiOverlayState()
        }
    }
}

internal fun MainViewModel.generateScriptFromStickyNotesImpl(
    notes: List<String>,
    onDone: (String?) -> Unit
) {
    viewModelScope.launch {
        val outcome = withContext(Dispatchers.IO) {
            container.kimoGeminiGateway.generateScriptFromNotes(notes = notes)
        }
        when (outcome) {
            is com.kimo.core.ai.GeminiGatewayOutcome.Success -> {
                val payload = outcome.data
                val scriptBody = buildString {
                    if (payload.hookHeadline.isNotBlank()) {
                        append("[HOOK TITLE: ${payload.hookHeadline.uppercase()}]\n\n")
                    }
                    if (payload.fullScript.isNotBlank()) {
                        append(payload.fullScript.trim())
                    } else {
                        payload.scenes.forEach { scene ->
                            append("[${scene.section} • ${scene.durationSec}s]\n")
                            append("${scene.voiceover}\n\n")
                        }
                    }
                }.trim()
                val title = payload.title.ifBlank { "Gemini Creator Script" }
                val saved = container.cameraStudioRepository.upsertScript(
                    com.kimo.feature.camera.domain.model.TeleprompterScript(
                        id = "",
                        title = title,
                        body = scriptBody,
                        category = "AI Script"
                    )
                )
                showStudioNotification("Gemini created script \"$title\".", StudioNotificationType.SUCCESS)
                onDone(saved.id)
            }
            is com.kimo.core.ai.GeminiGatewayOutcome.Unavailable -> {
                val fallbackBody = notes.filter { it.isNotBlank() }.joinToString("\n\n")
                if (fallbackBody.isNotBlank()) {
                    val saved = container.cameraStudioRepository.upsertScript(
                        com.kimo.feature.camera.domain.model.TeleprompterScript(
                            id = "",
                            title = "Combined Notes Script",
                            body = fallbackBody,
                            category = "Notes"
                        )
                    )
                    showStudioNotification(
                        "${outcome.reason} Saved combined script offline.",
                        StudioNotificationType.INFO
                    )
                    onDone(saved.id)
                } else {
                    showStudioNotification(outcome.reason, StudioNotificationType.WARNING)
                    onDone(null)
                }
            }
        }
    }
}

internal fun MainViewModel.extractCanvasPreviewBitmapsImpl(project: EditorProject, maxFrames: Int): List<android.graphics.Bitmap> {
    val result = mutableListOf<android.graphics.Bitmap>()
    val targetAsset = project.assets.firstOrNull { it.mediaType == MediaType.VIDEO }
        ?: project.assets.firstOrNull { it.mediaType == MediaType.IMAGE }
        ?: return result
    val localPath = targetAsset.localPath
    if (targetAsset.mediaType == MediaType.IMAGE) {
        val bmp = if (localPath != null && File(localPath).exists()) {
            android.graphics.BitmapFactory.decodeFile(localPath)
        } else null
        if (bmp != null) {
            result.add(scaleBitmapForGemini(bmp))
        }
        return result
    }
    val retriever = android.media.MediaMetadataRetriever()
    try {
        if (localPath != null && File(localPath).exists()) {
            retriever.setDataSource(localPath)
        } else {
            retriever.setDataSource(container.appContext, Uri.parse(targetAsset.uri))
        }
        val durationUs = (targetAsset.durationUs ?: 3_000_000L).coerceAtLeast(1_500_000L)
        val timestamps = if (maxFrames <= 1) {
            listOf((durationUs * 0.25).toLong())
        } else {
            listOf((durationUs * 0.18).toLong(), (durationUs * 0.62).toLong())
        }
        timestamps.forEach { tsUs ->
            val raw = retriever.getFrameAtTime(tsUs, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            if (raw != null) {
                result.add(scaleBitmapForGemini(raw))
            }
        }
    } catch (_: Throwable) {
    } finally {
        runCatching { retriever.release() }
    }
    return result
}

internal fun MainViewModel.scaleBitmapForGeminiImpl(src: android.graphics.Bitmap, maxEdge: Int): android.graphics.Bitmap {
    val largest = maxOf(src.width, src.height)
    if (largest <= maxEdge) return src
    val ratio = maxEdge.toFloat() / largest.toFloat()
    val w = (src.width * ratio).toInt().coerceAtLeast(64)
    val h = (src.height * ratio).toInt().coerceAtLeast(64)
    val scaled = android.graphics.Bitmap.createScaledBitmap(src, w, h, true)
    if (scaled != src) src.recycle()
    return scaled
}
