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
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.BrandKitSpec
import com.kimo.core.model.CreationMode
import com.kimo.core.model.EasingSpec
import com.kimo.core.model.EditorProject
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.LocalModelSpec
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.ModelCategory
import com.kimo.core.model.ModelInstallStatus
import com.kimo.core.model.MotionTemplatePreset
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.SubtitleStyleSpec
import com.kimo.core.model.TrackType
import com.kimo.core.model.TransformSpec
import com.kimo.core.model.VoiceCharacterPreset
import com.kimo.core.motion.MotionPresetEngine
import com.kimo.core.motion.MotionPresetId
import com.kimo.core.motion.VisualEffectPresetId
import com.kimo.core.subtitles.SubtitleStyleEngine
import com.kimo.core.subtitles.SubtitleTemplatePreset
import com.kimo.core.timeline.TimelineCommandStack
import com.kimo.core.timeline.TimelineEngine
import com.kimo.core.translation.SubtitleDisplayMode
import com.kimo.core.translation.TranslationEngineMode
import com.kimo.core.translation.TranslationLanguage
import com.kimo.core.translation.TranslationUiState
import com.kimo.design.components.StudioNotificationType
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface ProjectLoadState {
    data object Idle : ProjectLoadState
    data object Loading : ProjectLoadState
    data class Ready(val project: EditorProject) : ProjectLoadState
    data class Error(val message: String) : ProjectLoadState
}

data class StudioNotificationMessage(
    val message: String,
    val type: StudioNotificationType = StudioNotificationType.INFO
)

data class OnDemandModelPrompt(
    val title: String,
    val description: String,
    val requiredModels: List<LocalModelSpec>,
    val continueLabel: String = "Continue",
    val allowContinueWithoutModel: Boolean = false,
    val skipActionLabel: String? = null,
    val onContinue: () -> Unit,
    val onContinueWithoutModel: (() -> Unit)? = null
)

class MainViewModel(
    private val container: KimoContainer
) : ViewModel() {

    private val _settingsLoaded = MutableStateFlow(false)
    val settingsLoaded: StateFlow<Boolean> = _settingsLoaded.asStateFlow()

    val settings: StateFlow<AppSettings> = container.settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val projects: StateFlow<List<ProjectEntity>> = container.projectRepository.observeProjects()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val modelStates: StateFlow<List<ModelRegistryEntity>> = container.modelRegistryRepository.observeInstalledStates()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val modelCatalog: List<LocalModelSpec> = container.modelRegistryRepository.catalog
    val templatePresets: List<MotionTemplatePreset> = container.modelRegistryRepository.templatePresets

    private val _activeProjectState = MutableStateFlow<ProjectLoadState>(ProjectLoadState.Idle)
    val activeProjectState: StateFlow<ProjectLoadState> = _activeProjectState.asStateFlow()

    private val _stagedMedia = MutableStateFlow<List<StagedMediaItem>>(emptyList())
    val stagedMedia: StateFlow<List<StagedMediaItem>> = _stagedMedia.asStateFlow()

    private val _grantedFolders = MutableStateFlow<List<GrantedStorageFolder>>(emptyList())
    val grantedFolders: StateFlow<List<GrantedStorageFolder>> = _grantedFolders.asStateFlow()

    private val _activeFolderTreeUri = MutableStateFlow<String?>(null)
    val activeFolderTreeUri: StateFlow<String?> = _activeFolderTreeUri.asStateFlow()

    private val _folderMediaItems = MutableStateFlow<List<StagedMediaItem>>(emptyList())
    val folderMediaItems: StateFlow<List<StagedMediaItem>> = _folderMediaItems.asStateFlow()

    private val _isScanningFolder = MutableStateFlow(false)
    val isScanningFolder: StateFlow<Boolean> = _isScanningFolder.asStateFlow()

    private val _isImportingMedia = MutableStateFlow(false)
    val isImportingMedia: StateFlow<Boolean> = _isImportingMedia.asStateFlow()

    private val _uploadProcessingState = MutableStateFlow<UploadProcessingState>(UploadProcessingState.Idle)
    val uploadProcessingState: StateFlow<UploadProcessingState> = _uploadProcessingState.asStateFlow()
    private var activeUploadJob: Job? = null

    private val _thumbnailsByAssetId = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    val thumbnailsByAssetId: StateFlow<Map<String, List<String>>> = _thumbnailsByAssetId.asStateFlow()

    private val _missingAssetIds = MutableStateFlow<Set<String>>(emptySet())
    val missingAssetIds: StateFlow<Set<String>> = _missingAssetIds.asStateFlow()

    // M3 Editing & Timeline Command Stack
    private val commandStack = TimelineCommandStack(maxDepth = 60)

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private val _selectedTrackId = MutableStateFlow<String?>(null)
    val selectedTrackId: StateFlow<String?> = _selectedTrackId.asStateFlow()

    private val _selectedClipId = MutableStateFlow<String?>(null)
    val selectedClipId: StateFlow<String?> = _selectedClipId.asStateFlow()

    @Volatile
    private var studioPlayheadUs: Long = 0L

    fun updateStudioPlayheadUs(playheadUs: Long) {
        studioPlayheadUs = playheadUs.coerceAtLeast(0L)
    }

    private val _timelineZoom = MutableStateFlow(1f)
    val timelineZoom: StateFlow<Float> = _timelineZoom.asStateFlow()

    private val _studioNotification = MutableStateFlow<StudioNotificationMessage?>(null)
    val studioNotification: StateFlow<StudioNotificationMessage?> = _studioNotification.asStateFlow()

    val exportState: StateFlow<ExportState> = container.basicMediaExporter.exportState
    val deviceCodecProfile: DeviceCodecProfile
        get() = container.basicMediaExporter.deviceCapabilities
    val defaultBrandKit: StateFlow<BrandKitSpec> = container.brandKitRepository.defaultBrandKit

    // M5 Model Downloader & Hybrid AI Analysis State
    val modelDownloads: StateFlow<Map<String, ModelDownloadProgress>> = container.modelDownloadManager.downloads

    private val _onDemandModelPrompt = MutableStateFlow<OnDemandModelPrompt?>(null)
    val onDemandModelPrompt: StateFlow<OnDemandModelPrompt?> = _onDemandModelPrompt.asStateFlow()

    private val _modelStorageBytes = MutableStateFlow(0L)
    val modelStorageBytes: StateFlow<Long> = _modelStorageBytes.asStateFlow()

    private val _aiAnalysisMode = MutableStateFlow(AiAnalysisMode.LOCAL_OFFLINE)
    val aiAnalysisMode: StateFlow<AiAnalysisMode> = _aiAnalysisMode.asStateFlow()

    private val _aiAnalysisState = MutableStateFlow<AiAnalysisUiState>(AiAnalysisUiState.Idle)
    val aiAnalysisState: StateFlow<AiAnalysisUiState> = _aiAnalysisState.asStateFlow()

    // M6 Shruti Offline ASR & Auto Subtitles State
    private val _asrMode = MutableStateFlow(AsrEngineMode.LOCAL_OFFLINE)
    val asrMode: StateFlow<AsrEngineMode> = _asrMode.asStateFlow()

    private val _asrLanguage = MutableStateFlow(AsrLanguage.AUTO)
    val asrLanguage: StateFlow<AsrLanguage> = _asrLanguage.asStateFlow()

    private val _asrUiState = MutableStateFlow<AsrUiState>(AsrUiState.Idle)
    val asrUiState: StateFlow<AsrUiState> = _asrUiState.asStateFlow()

    // M7 Offline Translation & Bilingual Subtitle Sync State
    private val _translationMode = MutableStateFlow(TranslationEngineMode.LOCAL_OFFLINE)
    val translationMode: StateFlow<TranslationEngineMode> = _translationMode.asStateFlow()

    private val _targetTranslationLanguage = MutableStateFlow(TranslationLanguage.HINDI)
    val targetTranslationLanguage: StateFlow<TranslationLanguage> = _targetTranslationLanguage.asStateFlow()

    private val _subtitleDisplayMode = MutableStateFlow(SubtitleDisplayMode.BILINGUAL)
    val subtitleDisplayMode: StateFlow<SubtitleDisplayMode> = _subtitleDisplayMode.asStateFlow()

    private val _translationUiState = MutableStateFlow<TranslationUiState>(TranslationUiState.Idle)
    val translationUiState: StateFlow<TranslationUiState> = _translationUiState.asStateFlow()

    // M9 Offline TTS Voiceover State
    private val _voiceoverUiState = MutableStateFlow<VoiceoverUiState>(VoiceoverUiState.Idle)
    val voiceoverUiState: StateFlow<VoiceoverUiState> = _voiceoverUiState.asStateFlow()

    init {
        viewModelScope.launch {
            container.modelRegistryRepository.ensureSeeded()
            refreshModelStorageStats()
        }
        viewModelScope.launch {
            container.settingsRepository.settingsFlow.collect {
                _settingsLoaded.value = true
            }
        }
        refreshGrantedFolders()
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            container.settingsRepository.setOnboardingCompleted(true)
        }
    }

    fun createAndOpenProject(
        name: String,
        notes: String = "",
        creationMode: CreationMode,
        aspectRatio: AspectRatioPreset,
        resolution: ExportResolution,
        noiseCleanEnabled: Boolean,
        presetId: String? = null,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            val currentSettings = settings.value
            val createdRaw = container.projectRepository.createProject(
                name = name,
                notes = notes,
                creationMode = creationMode,
                aspectRatio = aspectRatio,
                resolution = resolution,
                noiseCleanEnabled = noiseCleanEnabled,
                noiseCleanPreset = currentSettings.defaultNoiseCleanPreset,
                presetId = presetId,
                brandKit = container.brandKitRepository.defaultBrandKit.value
            )
            val matchedPreset = presetId?.let { id -> templatePresets.firstOrNull { it.id == id } }
            val finalProject = if (matchedPreset != null) {
                MotionPresetEngine.hydrateTemplateProject(createdRaw, matchedPreset).also {
                    container.projectRepository.saveProject(it)
                }
            } else {
                createdRaw
            }
            resetEditorSession(finalProject)
            onCreated(finalProject.id)
        }
    }

    fun loadProject(projectId: String) {
        val currentReady = (_activeProjectState.value as? ProjectLoadState.Ready)?.project
        if (currentReady?.id == projectId) {
            refreshAssetsAndThumbnails(currentReady)
            return
        }
        viewModelScope.launch {
            _activeProjectState.value = ProjectLoadState.Loading
            val loaded = container.projectRepository.loadProject(projectId)
            if (loaded != null) {
                resetEditorSession(loaded)
                refreshAssetsAndThumbnails(loaded)
            } else {
                _activeProjectState.value = ProjectLoadState.Error("Project file could not be opened.")
            }
        }
    }

    private fun resetEditorSession(project: EditorProject) {
        commandStack.clear()
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(project)
        autoSelectFirstClipIfNeeded(project)
        _studioNotification.value = null
        _aiAnalysisState.value = AiAnalysisUiState.Idle
        _asrUiState.value = AsrUiState.Idle
        _translationUiState.value = TranslationUiState.Idle
        _voiceoverUiState.value = VoiceoverUiState.Idle
    }

    private fun autoSelectFirstClipIfNeeded(project: EditorProject) {
        val currentClipId = _selectedClipId.value
        val stillExists = currentClipId != null && project.tracks.any { t ->
            t.clips.any { it.id == currentClipId }
        }
        if (stillExists) return

        val firstTrackWithClips = project.tracks.firstOrNull { it.clips.isNotEmpty() }
        _selectedTrackId.value = firstTrackWithClips?.id
        _selectedClipId.value = firstTrackWithClips?.clips?.firstOrNull()?.id
    }

    private fun syncUndoRedoFlags() {
        _canUndo.value = commandStack.canUndo
        _canRedo.value = commandStack.canRedo
    }

    fun refreshGrantedFolders() {
        val folders = container.mediaImportEngine.getPersistedStorageFolders()
        _grantedFolders.value = folders
        if (_activeFolderTreeUri.value == null && folders.isNotEmpty()) {
            selectGrantedFolder(folders.first().treeUri)
        }
    }

    fun onFolderPermissionGranted(treeUri: Uri) {
        container.mediaImportEngine.takePersistableReadPermission(treeUri)
        val folders = container.mediaImportEngine.getPersistedStorageFolders()
        _grantedFolders.value = folders
        selectGrantedFolder(treeUri.toString())
    }

    fun selectGrantedFolder(treeUri: String) {
        _activeFolderTreeUri.value = treeUri
        viewModelScope.launch {
            _isScanningFolder.value = true
            val scanned = container.mediaImportEngine.scanStorageFolder(Uri.parse(treeUri))
            _folderMediaItems.value = scanned
            _isScanningFolder.value = false
        }
    }

    fun stagePickerUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isImportingMedia.value = true
            try {
                val inspected = coroutineScope {
                    uris.map { uri ->
                        async {
                            runCatching {
                                container.mediaImportEngine.inspectUriForStaging(uri)
                            }.getOrNull()
                        }
                    }.awaitAll().filterNotNull()
                }
                if (inspected.isEmpty()) {
                    _uploadProcessingState.value = UploadProcessingState.Error(
                        "Unable to access the selected file(s). Please grant access in the file picker or try 'Browse audio & files'."
                    )
                } else {
                    if (_uploadProcessingState.value !is UploadProcessingState.Processing) {
                        _uploadProcessingState.value = UploadProcessingState.Idle
                    }
                    appendStagedItems(inspected)
                }
            } finally {
                _isImportingMedia.value = false
            }
        }
    }

    fun stageFolderSelection(items: List<StagedMediaItem>) {
        appendStagedItems(items)
    }

    private fun appendStagedItems(items: List<StagedMediaItem>) {
        if (items.isEmpty()) return
        _stagedMedia.update { current ->
            val existingUris = current.map { it.uriString }.toSet()
            current + items.filter { it.uriString !in existingUris }
        }
    }

    fun removeStagedItem(idOrUri: String) {
        _stagedMedia.update { list -> list.filterNot { it.id == idOrUri || it.uriString == idOrUri } }
    }

    fun moveStagedItem(id: String, delta: Int) {
        _stagedMedia.update { list ->
            val idx = list.indexOfFirst { it.id == id }
            if (idx < 0) return@update list
            val target = (idx + delta).coerceIn(0, list.lastIndex)
            if (target == idx) return@update list
            val mutable = list.toMutableList()
            val moved = mutable.removeAt(idx)
            mutable.add(target, moved)
            mutable
        }
    }

    fun reorderStagedItem(fromIndex: Int, toIndex: Int) {
        _stagedMedia.update { list ->
            if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) {
                return@update list
            }
            val mutable = list.toMutableList()
            val moved = mutable.removeAt(fromIndex)
            mutable.add(toIndex, moved)
            mutable
        }
    }

    fun clearStagedMedia() {
        _stagedMedia.value = emptyList()
    }

    fun cancelUploadProcessing() {
        activeUploadJob?.cancel()
        activeUploadJob = null
        _isImportingMedia.value = false
        _uploadProcessingState.value = UploadProcessingState.Cancelled()
    }

    fun resetUploadProcessingState() {
        if (_uploadProcessingState.value !is UploadProcessingState.Processing) {
            _uploadProcessingState.value = UploadProcessingState.Idle
        }
    }

    private fun launchProgressTicker(
        scope: kotlinx.coroutines.CoroutineScope,
        startedAtMs: Long,
        readStage: () -> Triple<UploadActionMode, String, String>,
        readProgress: () -> Float
    ): Job = scope.launch {
        while (isActive) {
            val elapsed = System.currentTimeMillis() - startedAtMs
            val progress = readProgress().coerceIn(0f, 1f)
            val (mode, stage, detail) = readStage()
            _uploadProcessingState.value = UploadProcessingState.Processing(
                mode = mode,
                stageLabel = stage,
                detailLabel = detail,
                progress = progress,
                elapsedMs = elapsed,
                estimatedRemainingMs = AutoClipPipelineEngine.computeEtaMs(elapsed, progress)
            )
            delay(100L)
        }
    }

    private suspend fun runAutoClipEnhancementPass(
        project: EditorProject,
        importedAssets: List<MediaAsset>,
        noiseCleanPreset: NoiseCleanPreset,
        onStageUpdate: (stage: String, detail: String, progress: Float) -> Unit
    ): EditorProject {
        val assetIds = importedAssets.map { it.id }.toSet()
        var enriched = project

        // 1) Local smart saliency & highlight framing analysis on lead visual clip
        val leadVisual = importedAssets.firstOrNull { it.mediaType != MediaType.AUDIO }
        if (leadVisual != null) {
            onStageUpdate(
                "Analyzing scenes & framing…",
                "Inspecting ${leadVisual.displayName} locally",
                0.38f
            )
            val mirageInstalled = modelStates.value.any {
                it.id == "mirage_v1" && it.installStatus == ModelInstallStatus.INSTALLED.name
            }
            val analysis = runCatching {
                container.hybridMediaAnalyzer.analyze(
                    asset = leadVisual,
                    mode = AiAnalysisMode.LOCAL_OFFLINE,
                    promptNotes = enriched.notes,
                    mirageInstalled = mirageInstalled,
                    forceRefresh = false
                )
            }.getOrNull()
            if (analysis != null) {
                val focusClip = enriched.tracks.firstOrNull {
                    it.type == TrackType.VIDEO || it.type == TrackType.OVERLAY || it.type == TrackType.IMAGE
                }?.let { tr -> tr.clips.firstOrNull { it.assetId == leadVisual.id }?.let { tr.id to it.id } }
                if (focusClip != null) {
                    val (tId, cId) = focusClip
                    val boxCenterX = (analysis.subjectBox.left + analysis.subjectBox.right) * 0.5f
                    val boxCenterY = (analysis.subjectBox.top + analysis.subjectBox.bottom) * 0.5f
                    enriched = TimelineEngine.updateClipTransform(
                        project = enriched,
                        trackId = tId,
                        clipId = cId,
                        transform = TransformSpec(
                            scaleX = 1.08f,
                            scaleY = 1.08f,
                            translateX = ((0.5f - boxCenterX) * 0.25f).coerceIn(-0.22f, 0.22f),
                            translateY = ((0.5f - boxCenterY) * 0.25f).coerceIn(-0.22f, 0.22f)
                        )
                    )
                }
            }
        }

        // 2) Auto-apply editable motion keyframes, color grade effects, Auto Noise Clean & caption preset
        onStageUpdate(
            "Adding motion, effects & noise clean…",
            "Enhancing ${importedAssets.size} editable timeline clip(s)",
            0.58f
        )
        enriched = AutoClipPipelineEngine.applyAutoClipEnhancements(
            project = enriched,
            targetAssetIds = assetIds,
            noiseCleanPreset = noiseCleanPreset
        )

        val asrAsset = importedAssets.firstOrNull { it.mediaType == MediaType.VIDEO || it.mediaType == MediaType.AUDIO }
            ?: importedAssets.firstOrNull()
        val shrutiInstalled = hasAnyAsrModelInstalled()
        if (shrutiInstalled || enriched.notes.isNotBlank()) {
            onStageUpdate(
                "Generating offline subtitles…",
                "Aligning speech windows & caption cues",
                0.78f
            )
            val subtitleResult = runCatching {
                container.hybridAsrEngine.generateSubtitles(
                    asset = asrAsset,
                    mode = AsrEngineMode.LOCAL_OFFLINE,
                    language = _asrLanguage.value,
                    scriptNotes = enriched.notes,
                    totalDurationUs = enriched.durationUs.coerceAtLeast(3_000_000L),
                    shrutiModelInstalled = shrutiInstalled,
                    forceRefresh = false
                )
            }.getOrNull()
            if (subtitleResult != null && subtitleResult.cues.isNotEmpty()) {
                enriched = SubtitleFormatter.syncSubtitlesToProject(enriched, subtitleResult.cues)
            }
        }

        return enriched
    }

    fun createProjectFromStagedMedia(
        name: String,
        notes: String,
        creationMode: CreationMode,
        aspectRatio: AspectRatioPreset,
        resolution: ExportResolution,
        autoEditMode: Boolean,
        presetId: String? = null,
        bypassModelPrompt: Boolean = false,
        onCreated: (String) -> Unit
    ) {
        val items = _stagedMedia.value
        if (items.isEmpty()) return
        if (autoEditMode &&
            !bypassModelPrompt &&
            notes.isBlank() &&
            items.any { it.mediaType != MediaType.IMAGE } &&
            !hasAnyAsrModelInstalled()
        ) {
            _onDemandModelPrompt.value = OnDemandModelPrompt(
                title = "Download Speech Model for Subtitles",
                description = "Clip Video needs a Shruti offline ASR model to generate real speech subtitles without fabricating placeholders.",
                requiredModels = resolveAsrModelsForLanguage(_asrLanguage.value),
                continueLabel = "Continue Clip Video",
                allowContinueWithoutModel = true,
                skipActionLabel = "Clip Without Subtitles",
                onContinue = {
                    createProjectFromStagedMedia(
                        name = name,
                        notes = notes,
                        creationMode = creationMode,
                        aspectRatio = aspectRatio,
                        resolution = resolution,
                        autoEditMode = true,
                        presetId = presetId,
                        bypassModelPrompt = true,
                        onCreated = onCreated
                    )
                },
                onContinueWithoutModel = {
                    createProjectFromStagedMedia(
                        name = name,
                        notes = notes,
                        creationMode = creationMode,
                        aspectRatio = aspectRatio,
                        resolution = resolution,
                        autoEditMode = true,
                        presetId = presetId,
                        bypassModelPrompt = true,
                        onCreated = onCreated
                    )
                }
            )
            return
        }
        activeUploadJob?.cancel()
        activeUploadJob = viewModelScope.launch {
            _isImportingMedia.value = true
            val mode = if (autoEditMode) UploadActionMode.CLIP_VIDEO_AUTO else UploadActionMode.DIRECT_IMPORT
            val startedAtMs = System.currentTimeMillis()
            var stageLabel = "Preparing selected media…"
            var detailLabel = "${items.size} file(s) queued"
            var currentProgress = 0.05f

            val ticker = launchProgressTicker(
                scope = this,
                startedAtMs = startedAtMs,
                readStage = { Triple(mode, stageLabel, detailLabel) },
                readProgress = { currentProgress }
            )
            var createdProjectId: String? = null
            try {
                val currentSettings = settings.value
                val created = container.projectRepository.createProject(
                    name = name,
                    notes = notes,
                    creationMode = creationMode,
                    aspectRatio = aspectRatio,
                    resolution = resolution,
                    noiseCleanEnabled = if (autoEditMode) true else currentSettings.defaultNoiseCleanEnabled,
                    noiseCleanPreset = currentSettings.defaultNoiseCleanPreset,
                    presetId = presetId
                )
                createdProjectId = created.id

                val assets = mutableListOf<MediaAsset>()
                items.forEachIndexed { idx, item ->
                    ensureActive()
                    stageLabel = "Importing media (${idx + 1}/${items.size})…"
                    detailLabel = item.displayName
                    currentProgress = 0.08f + ((idx + 1).toFloat() / items.size.toFloat()) * (if (autoEditMode) 0.22f else 0.52f)
                    assets.add(container.mediaImportEngine.materializeAsset(item))
                }

                ensureActive()
                stageLabel = "Building multi-track timeline…"
                detailLabel = "Placing ${assets.size} clip(s)"
                currentProgress = if (autoEditMode) 0.34f else 0.72f
                var updated = MediaImportEngine.applyImportedAssetsToProject(
                    project = created,
                    newAssets = assets,
                    autoEditMode = autoEditMode,
                    noiseCleanPreset = currentSettings.defaultNoiseCleanPreset
                )

                if (autoEditMode) {
                    ensureActive()
                    updated = runAutoClipEnhancementPass(
                        project = updated,
                        importedAssets = assets,
                        noiseCleanPreset = currentSettings.defaultNoiseCleanPreset,
                        onStageUpdate = { st, dt, p ->
                            stageLabel = st
                            detailLabel = dt
                            currentProgress = p
                        }
                    )
                }

                ensureActive()
                stageLabel = "Saving editable timeline…"
                detailLabel = "Opening Kimo Studio"
                currentProgress = 0.94f
                container.projectRepository.saveProject(
                    project = updated,
                    noiseCleanEnabled = if (autoEditMode) true else currentSettings.defaultNoiseCleanEnabled,
                    noiseCleanPreset = currentSettings.defaultNoiseCleanPreset
                )
                resetEditorSession(updated)
                _stagedMedia.value = emptyList()
                currentProgress = 1.0f
                ticker.cancel()
                _isImportingMedia.value = false
                _uploadProcessingState.value = UploadProcessingState.Idle
                refreshAssetsAndThumbnails(updated)
                if (autoEditMode) {
                    showStudioNotification(
                        message = "Clip Video complete: effects, noise clean & ${updated.subtitles.size} subtitle cue(s) ready to edit.",
                        type = StudioNotificationType.SUCCESS
                    )
                }
                onCreated(updated.id)
            } catch (_: CancellationException) {
                ticker.cancel()
                createdProjectId?.let { id ->
                    runCatching { container.projectRepository.deleteProject(id) }
                }
                _isImportingMedia.value = false
                _uploadProcessingState.value = UploadProcessingState.Cancelled()
            } catch (err: Exception) {
                ticker.cancel()
                createdProjectId?.let { id ->
                    runCatching { container.projectRepository.deleteProject(id) }
                }
                _isImportingMedia.value = false
                _uploadProcessingState.value = UploadProcessingState.Error(
                    err.localizedMessage ?: "Failed to process selected media."
                )
            } finally {
                activeUploadJob = null
            }
        }
    }

    fun importStagedIntoActiveProject(
        autoEditMode: Boolean,
        targetTrackId: String? = null,
        stackAsNewLayer: Boolean = false,
        insertAtUs: Long? = null,
        bypassModelPrompt: Boolean = false,
        onDone: () -> Unit = {}
    ) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val items = _stagedMedia.value
        if (items.isEmpty()) {
            onDone()
            return
        }
        if (autoEditMode &&
            !bypassModelPrompt &&
            current.notes.isBlank() &&
            items.any { it.mediaType != MediaType.IMAGE } &&
            !hasAnyAsrModelInstalled()
        ) {
            _onDemandModelPrompt.value = OnDemandModelPrompt(
                title = "Download Speech Model for Subtitles",
                description = "Auto-Clip needs a Shruti offline ASR model to transcribe speech into captions without placeholder lines.",
                requiredModels = resolveAsrModelsForLanguage(_asrLanguage.value),
                continueLabel = "Continue Clip Video",
                allowContinueWithoutModel = true,
                skipActionLabel = "Clip Without Subtitles",
                onContinue = {
                    importStagedIntoActiveProject(
                        autoEditMode = true,
                        targetTrackId = targetTrackId,
                        stackAsNewLayer = stackAsNewLayer,
                        insertAtUs = insertAtUs,
                        bypassModelPrompt = true,
                        onDone = onDone
                    )
                },
                onContinueWithoutModel = {
                    importStagedIntoActiveProject(
                        autoEditMode = true,
                        targetTrackId = targetTrackId,
                        stackAsNewLayer = stackAsNewLayer,
                        insertAtUs = insertAtUs,
                        bypassModelPrompt = true,
                        onDone = onDone
                    )
                }
            )
            return
        }
        activeUploadJob?.cancel()
        activeUploadJob = viewModelScope.launch {
            _isImportingMedia.value = true
            val mode = if (autoEditMode) UploadActionMode.CLIP_VIDEO_AUTO else UploadActionMode.DIRECT_IMPORT
            val startedAtMs = System.currentTimeMillis()
            var stageLabel = "Preparing selected media…"
            var detailLabel = "${items.size} file(s) queued"
            var currentProgress = 0.05f

            val ticker = launchProgressTicker(
                scope = this,
                startedAtMs = startedAtMs,
                readStage = { Triple(mode, stageLabel, detailLabel) },
                readProgress = { currentProgress }
            )
            try {
                val currentSettings = settings.value
                val assets = mutableListOf<MediaAsset>()
                items.forEachIndexed { idx, item ->
                    ensureActive()
                    stageLabel = "Importing media (${idx + 1}/${items.size})…"
                    detailLabel = item.displayName
                    currentProgress = 0.08f + ((idx + 1).toFloat() / items.size.toFloat()) * (if (autoEditMode) 0.22f else 0.55f)
                    assets.add(container.mediaImportEngine.materializeAsset(item))
                }

                ensureActive()
                stageLabel = if (stackAsNewLayer) "Stacking new timeline layer…" else "Adding clips inline…"
                detailLabel = "${assets.size} asset(s)"
                currentProgress = if (autoEditMode) 0.34f else 0.74f
                var updated = MediaImportEngine.applyImportedAssetsToProject(
                    project = current,
                    newAssets = assets,
                    autoEditMode = autoEditMode,
                    noiseCleanPreset = currentSettings.defaultNoiseCleanPreset,
                    targetTrackId = targetTrackId,
                    stackAsNewLayer = stackAsNewLayer,
                    insertAtUs = insertAtUs
                )

                if (autoEditMode) {
                    ensureActive()
                    updated = runAutoClipEnhancementPass(
                        project = updated,
                        importedAssets = assets,
                        noiseCleanPreset = currentSettings.defaultNoiseCleanPreset,
                        onStageUpdate = { st, dt, p ->
                            stageLabel = st
                            detailLabel = dt
                            currentProgress = p
                        }
                    )
                }

                ensureActive()
                stageLabel = "Updating timeline…"
                detailLabel = "Finalizing editable tracks"
                currentProgress = 0.94f
                commandStack.pushBeforeEdit(current)
                syncUndoRedoFlags()
                _activeProjectState.value = ProjectLoadState.Ready(updated)
                val newAssetIds = assets.map { it.id }.toSet()
                val addedTrack = updated.tracks.firstOrNull { t -> t.clips.any { it.assetId in newAssetIds } }
                val addedClip = addedTrack?.clips?.lastOrNull { it.assetId in newAssetIds }
                if (addedTrack != null && addedClip != null) {
                    _selectedTrackId.value = addedTrack.id
                    _selectedClipId.value = addedClip.id
                } else {
                    autoSelectFirstClipIfNeeded(updated)
                }
                container.projectRepository.saveProject(updated)
                _stagedMedia.value = emptyList()
                currentProgress = 1.0f
                ticker.cancel()
                _isImportingMedia.value = false
                _uploadProcessingState.value = UploadProcessingState.Idle
                refreshAssetsAndThumbnails(updated)
                val modeLabel = when {
                    autoEditMode -> "auto-clipped with effects & subtitles"
                    stackAsNewLayer -> "stacked on a new layer"
                    else -> "added inline"
                }
                showStudioNotification(
                    message = "${assets.size} file(s) $modeLabel.",
                    type = StudioNotificationType.SUCCESS
                )
                onDone()
            } catch (_: CancellationException) {
                ticker.cancel()
                _isImportingMedia.value = false
                _uploadProcessingState.value = UploadProcessingState.Cancelled()
            } catch (err: Exception) {
                ticker.cancel()
                _isImportingMedia.value = false
                _uploadProcessingState.value = UploadProcessingState.Error(
                    err.localizedMessage ?: "Failed to import selected media."
                )
            } finally {
                activeUploadJob = null
            }
        }
    }

    fun relinkMissingAsset(assetId: String, newUri: Uri) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        viewModelScope.launch {
            container.mediaImportEngine.takePersistableReadPermission(newUri)
            val updatedAssets = current.assets.map { asset ->
                if (asset.id == assetId) asset.copy(uri = newUri.toString()) else asset
            }
            val updated = current.copy(assets = updatedAssets)
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            container.projectRepository.saveProject(updated)
            refreshAssetsAndThumbnails(updated)
            showStudioNotification("Media relinked cleanly.", StudioNotificationType.SUCCESS)
        }
    }

    private fun refreshAssetsAndThumbnails(project: EditorProject) {
        viewModelScope.launch {
            _missingAssetIds.value = container.mediaImportEngine.checkMissingAssets(project.assets)
            for (asset in project.assets) {
                if (_thumbnailsByAssetId.value[asset.id].isNullOrEmpty()) {
                    val paths = container.mediaImportEngine.generateThumbnailStrip(asset)
                    if (paths.isNotEmpty()) {
                        _thumbnailsByAssetId.update { current -> current + (asset.id to paths) }
                    }
                }
            }
        }
    }

    // --- M3 Multi-Track Timeline Editing & Undo/Redo ---

    fun selectClip(trackId: String?, clipId: String?) {
        _selectedTrackId.value = trackId
        _selectedClipId.value = clipId
    }

    fun setTimelineZoom(zoom: Float) {
        _timelineZoom.value = zoom.coerceIn(0.5f, 3.0f)
    }

    fun showStudioNotification(
        message: String,
        type: StudioNotificationType = StudioNotificationType.INFO
    ) {
        _studioNotification.value = StudioNotificationMessage(message, type)
    }

    fun dismissStudioNotification() {
        _studioNotification.value = null
    }

    fun undo() {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val restored = commandStack.undo(current) ?: return
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(restored)
        autoSelectFirstClipIfNeeded(restored)
        viewModelScope.launch { container.projectRepository.saveProject(restored) }
        showStudioNotification("Undid last timeline edit.", StudioNotificationType.INFO)
    }

    fun redo() {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val restored = commandStack.redo(current) ?: return
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(restored)
        autoSelectFirstClipIfNeeded(restored)
        viewModelScope.launch { container.projectRepository.saveProject(restored) }
        showStudioNotification("Redid timeline edit.", StudioNotificationType.INFO)
    }

    fun moveClip(
        trackId: String,
        clipId: String,
        newTimelineStartUs: Long,
        playheadUs: Long,
        recordHistory: Boolean = true
    ): Boolean {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return false
        val track = current.tracks.firstOrNull { it.id == trackId } ?: return false
        if (track.locked) {
            showStudioNotification("${track.name} is locked.", StudioNotificationType.WARNING)
            return false
        }
        val (updated, didSnap) = TimelineEngine.moveClip(
            project = current,
            trackId = trackId,
            clipId = clipId,
            newTimelineStartUs = newTimelineStartUs,
            playheadUs = playheadUs,
            snapEnabled = settings.value.timelineSnapEnabled
        )
        if (updated != current) {
            if (recordHistory) {
                commandStack.pushBeforeEdit(current)
                syncUndoRedoFlags()
            }
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            viewModelScope.launch { container.projectRepository.saveProject(updated) }
        }
        return didSnap
    }

    fun moveClipAcrossTracks(
        sourceTrackId: String,
        clipId: String,
        targetTrackId: String,
        newTimelineStartUs: Long,
        createNewStackAbove: Boolean,
        playheadUs: Long
    ): Boolean {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return false
        val sourceTrack = current.tracks.firstOrNull { it.id == sourceTrackId } ?: return false
        if (sourceTrack.locked) {
            showStudioNotification("${sourceTrack.name} is locked.", StudioNotificationType.WARNING)
            return false
        }
        val (updated, resolvedTrackId, didSnap) = TimelineEngine.moveClipAcrossTracks(
            project = current,
            sourceTrackId = sourceTrackId,
            clipId = clipId,
            targetTrackId = targetTrackId,
            newTimelineStartUs = newTimelineStartUs,
            createNewStackAbove = createNewStackAbove,
            playheadUs = playheadUs,
            snapEnabled = settings.value.timelineSnapEnabled
        )
        if (updated != current) {
            commandStack.pushBeforeEdit(current)
            syncUndoRedoFlags()
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            _selectedTrackId.value = resolvedTrackId
            _selectedClipId.value = clipId
            viewModelScope.launch { container.projectRepository.saveProject(updated) }
            if (createNewStackAbove) {
                showStudioNotification("Stacked clip onto a new layer.", StudioNotificationType.SUCCESS)
            } else if (resolvedTrackId != sourceTrackId) {
                val targetName = updated.tracks.firstOrNull { it.id == resolvedTrackId }?.name ?: "layer"
                showStudioNotification("Moved clip to $targetName.", StudioNotificationType.INFO)
            }
        }
        return didSnap
    }

    fun addDynamicStackLayer(type: TrackType, customName: String? = null): String? {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return null
        val (updated, newTrackId) = TimelineEngine.addDynamicStackLayer(current, type, customName)
        commandStack.pushBeforeEdit(current)
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        viewModelScope.launch { container.projectRepository.saveProject(updated) }
        return newTrackId
    }

    fun reorderClipInTrack(trackId: String, fromIndex: Int, toIndex: Int) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val track = current.tracks.firstOrNull { it.id == trackId } ?: return
        if (track.locked) {
            showStudioNotification("${track.name} is locked.", StudioNotificationType.WARNING)
            return
        }
        val updated = TimelineEngine.reorderClipInTrack(current, trackId, fromIndex, toIndex)
        if (updated != current) {
            commandStack.pushBeforeEdit(current)
            syncUndoRedoFlags()
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            viewModelScope.launch { container.projectRepository.saveProject(updated) }
        }
    }

    fun trimClipStart(
        trackId: String,
        clipId: String,
        deltaUs: Long,
        playheadUs: Long
    ) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val track = current.tracks.firstOrNull { it.id == trackId } ?: return
        if (track.locked) {
            showStudioNotification("${track.name} is locked.", StudioNotificationType.WARNING)
            return
        }
        val updated = TimelineEngine.trimClipStart(
            project = current,
            trackId = trackId,
            clipId = clipId,
            deltaUs = deltaUs,
            playheadUs = playheadUs,
            snapEnabled = settings.value.timelineSnapEnabled
        )
        if (updated != current) {
            commandStack.pushBeforeEdit(current)
            syncUndoRedoFlags()
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            viewModelScope.launch { container.projectRepository.saveProject(updated) }
        }
    }

    fun trimClipEnd(
        trackId: String,
        clipId: String,
        deltaUs: Long,
        playheadUs: Long
    ) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val track = current.tracks.firstOrNull { it.id == trackId } ?: return
        if (track.locked) {
            showStudioNotification("${track.name} is locked.", StudioNotificationType.WARNING)
            return
        }
        val updated = TimelineEngine.trimClipEnd(
            project = current,
            trackId = trackId,
            clipId = clipId,
            deltaUs = deltaUs,
            playheadUs = playheadUs,
            snapEnabled = settings.value.timelineSnapEnabled
        )
        if (updated != current) {
            commandStack.pushBeforeEdit(current)
            syncUndoRedoFlags()
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            viewModelScope.launch { container.projectRepository.saveProject(updated) }
        }
    }

    fun splitSelectedOrActiveClipAtPlayhead(playheadUs: Long): Boolean {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return false
        val targetPair = resolveTargetTrackAndClip(current, playheadUs)
        if (targetPair == null) {
            showStudioNotification("Select a clip on the playhead to split.", StudioNotificationType.WARNING)
            return false
        }
        val (trackId, clipId) = targetPair
        val track = current.tracks.firstOrNull { it.id == trackId }
        if (track?.locked == true) {
            showStudioNotification("${track.name} is locked.", StudioNotificationType.WARNING)
            return false
        }
        val updated = TimelineEngine.splitClipAtPlayhead(current, trackId, clipId, playheadUs)
        if (updated == null) {
            showStudioNotification("Move playhead inside the clip before splitting.", StudioNotificationType.WARNING)
            return false
        }
        commandStack.pushBeforeEdit(current)
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        viewModelScope.launch { container.projectRepository.saveProject(updated) }
        showStudioNotification("Clip split at playhead.", StudioNotificationType.SUCCESS)
        return true
    }

    fun duplicateSelectedClip() {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val trackId = _selectedTrackId.value ?: return
        val clipId = _selectedClipId.value ?: return
        val track = current.tracks.firstOrNull { it.id == trackId }
        if (track?.locked == true) {
            showStudioNotification("${track.name} is locked.", StudioNotificationType.WARNING)
            return
        }
        val updated = TimelineEngine.duplicateClip(current, trackId, clipId) ?: return
        commandStack.pushBeforeEdit(current)
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        viewModelScope.launch { container.projectRepository.saveProject(updated) }
        showStudioNotification("Clip duplicated.", StudioNotificationType.SUCCESS)
    }

    fun deleteSelectedClip() {
        val trackId = _selectedTrackId.value ?: return
        val clipId = _selectedClipId.value ?: return
        deleteClipById(trackId, clipId)
    }

    fun deleteClipById(trackId: String, clipId: String) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val track = current.tracks.firstOrNull { it.id == trackId }
        if (track?.locked == true) {
            showStudioNotification("${track.name} is locked.", StudioNotificationType.WARNING)
            return
        }
        val updated = TimelineEngine.deleteClip(current, trackId, clipId)
        if (updated != current) {
            commandStack.pushBeforeEdit(current)
            syncUndoRedoFlags()
            _selectedClipId.value = null
            _selectedTrackId.value = null
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            viewModelScope.launch { container.projectRepository.saveProject(updated) }
            showStudioNotification("Asset removed (Undo available).", StudioNotificationType.INFO)
        }
    }

    fun updateSelectedClipLabel(newLabel: String) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val trackId = _selectedTrackId.value ?: return
        val clipId = _selectedClipId.value ?: return
        val updated = TimelineEngine.updateClipLabel(current, trackId, clipId, newLabel)
        if (updated != current) {
            commandStack.pushBeforeEdit(current)
            syncUndoRedoFlags()
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            viewModelScope.launch { container.projectRepository.saveProject(updated) }
        }
    }

    fun updateSelectedClipSpeed(newSpeed: Float) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val trackId = _selectedTrackId.value ?: return
        val clipId = _selectedClipId.value ?: return
        val updated = TimelineEngine.updateClipSpeed(current, trackId, clipId, newSpeed)
        if (updated != current) {
            commandStack.pushBeforeEdit(current)
            syncUndoRedoFlags()
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            viewModelScope.launch { container.projectRepository.saveProject(updated) }
            showStudioNotification("Playback speed set to ${String.format("%.2gx", newSpeed)}.", StudioNotificationType.INFO)
        }
    }

    fun addTextOverlay(text: String, startUs: Long) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val textTrack = current.tracks.firstOrNull { it.type == TrackType.TEXT }
        if (textTrack?.locked == true) {
            showStudioNotification("Text track is locked.", StudioNotificationType.WARNING)
            return
        }
        val (updated, newClipId) = TimelineEngine.addTextOverlayClip(current, text, startUs)
        commandStack.pushBeforeEdit(current)
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        _selectedTrackId.value = textTrack?.id
        _selectedClipId.value = newClipId
        viewModelScope.launch { container.projectRepository.saveProject(updated) }
        showStudioNotification("Text overlay added to canvas.", StudioNotificationType.SUCCESS)
    }

    fun pushTransformUndoSnapshot() {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        commandStack.pushBeforeEdit(current)
        syncUndoRedoFlags()
    }

    fun updateSelectedClipTransform(transform: TransformSpec, saveImmediately: Boolean = true) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val trackId = _selectedTrackId.value ?: return
        val clipId = _selectedClipId.value ?: return
        val updated = TimelineEngine.updateClipTransform(current, trackId, clipId, transform)
        if (updated != current) {
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            if (saveImmediately) {
                viewModelScope.launch { container.projectRepository.saveProject(updated) }
            }
        }
    }

    fun resetSelectedClipTransform() {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val trackId = _selectedTrackId.value ?: return
        val clipId = _selectedClipId.value ?: return
        commandStack.pushBeforeEdit(current)
        syncUndoRedoFlags()
        val updated = TimelineEngine.updateClipTransform(current, trackId, clipId, TransformSpec())
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        viewModelScope.launch { container.projectRepository.saveProject(updated) }
        showStudioNotification("Canvas framing reset.", StudioNotificationType.INFO)
    }

    fun toggleTrackLock(trackId: String) {
        updateActiveProject(recordHistory = true) { project ->
            TimelineEngine.toggleTrackLock(project, trackId)
        }
    }

    // --- M4 OpenMotion Keyframes, GL Effects & Brand Kit ---

    private fun resolveTargetVisualClip(
        project: EditorProject,
        playheadUs: Long = studioPlayheadUs
    ): Pair<String, String>? {
        val visualTypes = setOf(TrackType.VIDEO, TrackType.IMAGE, TrackType.OVERLAY, TrackType.TEXT)
        val selTrackId = _selectedTrackId.value
        val selClipId = _selectedClipId.value
        if (selTrackId != null && selClipId != null) {
            val selTrack = project.tracks.firstOrNull { it.id == selTrackId && it.type in visualTypes }
            val selClip = selTrack?.clips?.firstOrNull { it.id == selClipId }
            if (selTrack != null && selClip != null) {
                return selTrack.id to selClip.id
            }
        }
        // Prefer the topmost visible visual clip active at playhead
        val priorityOrder = listOf(TrackType.VIDEO, TrackType.OVERLAY, TrackType.IMAGE, TrackType.TEXT)
        for (type in priorityOrder) {
            project.tracks.filter { it.type == type && it.visible }.forEach { track ->
                val active = track.clips.firstOrNull { clip ->
                    val end = clip.timelineStartUs + TimelineEngine.clipDurationUs(clip)
                    playheadUs in clip.timelineStartUs..end
                }
                if (active != null) {
                    _selectedTrackId.value = track.id
                    _selectedClipId.value = active.id
                    return track.id to active.id
                }
            }
        }
        // Fallback to first visual clip anywhere in project
        val firstTrack = project.tracks.firstOrNull { it.type in visualTypes && it.clips.isNotEmpty() }
            ?: return null
        val firstClip = firstTrack.clips.firstOrNull() ?: return null
        _selectedTrackId.value = firstTrack.id
        _selectedClipId.value = firstClip.id
        return firstTrack.id to firstClip.id
    }

    fun applyMotionPresetToSelectedClip(presetId: MotionPresetId) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val (trackId, clipId) = resolveTargetVisualClip(current) ?: run {
            showStudioNotification("Add a video, photo, or text clip first.", StudioNotificationType.WARNING)
            return
        }
        val track = current.tracks.firstOrNull { it.id == trackId } ?: return
        if (track.locked) {
            showStudioNotification("${track.name} is locked.", StudioNotificationType.WARNING)
            return
        }
        val updated = MotionPresetEngine.applyMotionPresetToClip(current, trackId, clipId, presetId)
        if (updated != current) {
            commandStack.pushBeforeEdit(current)
            syncUndoRedoFlags()
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            viewModelScope.launch { container.projectRepository.saveProject(updated) }
            showStudioNotification(
                message = if (presetId == MotionPresetId.NONE) "Cleared motion from clip." else "Applied ${presetId.label} motion.",
                type = StudioNotificationType.SUCCESS
            )
        }
    }

    fun addKeyframeAtPlayhead(
        playheadUs: Long,
        property: KeyframeProperty,
        value: Float,
        easing: EasingSpec
    ) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val (trackId, clipId) = resolveTargetVisualClip(current, playheadUs) ?: return
        val track = current.tracks.firstOrNull { it.id == trackId } ?: return
        if (track.locked) {
            showStudioNotification("${track.name} is locked.", StudioNotificationType.WARNING)
            return
        }
        val updated = MotionPresetEngine.upsertKeyframeAtPlayhead(
            project = current,
            trackId = trackId,
            clipId = clipId,
            playheadUs = playheadUs,
            property = property,
            value = value,
            easing = easing
        )
        if (updated != current) {
            commandStack.pushBeforeEdit(current)
            syncUndoRedoFlags()
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            viewModelScope.launch { container.projectRepository.saveProject(updated) }
            showStudioNotification("Saved ${property.name.lowercase()} motion point.", StudioNotificationType.SUCCESS)
        }
    }

    fun removeKeyframesNearPlayhead(playheadUs: Long) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val (trackId, clipId) = resolveTargetVisualClip(current, playheadUs) ?: return
        val updated = MotionPresetEngine.removeKeyframesNearPlayhead(current, trackId, clipId, playheadUs)
        if (updated != current) {
            commandStack.pushBeforeEdit(current)
            syncUndoRedoFlags()
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            viewModelScope.launch { container.projectRepository.saveProject(updated) }
            showStudioNotification("Removed motion point.", StudioNotificationType.INFO)
        }
    }

    fun updateSelectedClipEasingCurve(easing: EasingSpec, label: String) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val (trackId, clipId) = resolveTargetVisualClip(current) ?: return
        val updated = MotionPresetEngine.updateAllKeyframesEasing(current, trackId, clipId, easing)
        if (updated != current) {
            commandStack.pushBeforeEdit(current)
            syncUndoRedoFlags()
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            viewModelScope.launch { container.projectRepository.saveProject(updated) }
            showStudioNotification("Motion feel set to $label.", StudioNotificationType.INFO)
        }
    }

    fun toggleVisualEffectOnSelectedClip(preset: VisualEffectPresetId) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val (trackId, clipId) = resolveTargetVisualClip(current) ?: run {
            showStudioNotification("Add a video or photo clip first.", StudioNotificationType.WARNING)
            return
        }
        val track = current.tracks.firstOrNull { it.id == trackId } ?: return
        if (track.locked) {
            showStudioNotification("${track.name} is locked.", StudioNotificationType.WARNING)
            return
        }
        val updated = MotionPresetEngine.toggleEffectOnClip(current, trackId, clipId, preset)
        if (updated != current) {
            commandStack.pushBeforeEdit(current)
            syncUndoRedoFlags()
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            viewModelScope.launch { container.projectRepository.saveProject(updated) }
            val appliedNow = updated.tracks
                .firstOrNull { it.id == trackId }
                ?.clips?.firstOrNull { it.id == clipId }
                ?.effects?.any { it.effectType == preset.effectType && it.enabled } == true
            showStudioNotification(
                message = if (appliedNow) "Applied ${preset.label} filter." else "Removed ${preset.label} filter.",
                type = StudioNotificationType.INFO
            )
        }
    }

    fun updateVisualEffectIntensity(effectType: String, intensity: Float) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val (trackId, clipId) = resolveTargetVisualClip(current) ?: return
        val updated = MotionPresetEngine.updateEffectIntensity(current, trackId, clipId, effectType, intensity)
        if (updated != current) {
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            viewModelScope.launch { container.projectRepository.saveProject(updated) }
        }
    }

    fun applyBrandKit(
        brandKit: BrandKitSpec,
        saveAsDefault: Boolean,
        stampBrandCallout: Boolean,
        playheadUs: Long
    ) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        commandStack.pushBeforeEdit(current)
        syncUndoRedoFlags()

        var nextProject = current.copy(brandKit = brandKit)
        if (stampBrandCallout && brandKit.brandName.isNotBlank()) {
            val (withCallout, _) = TimelineEngine.addTextOverlayClip(
                project = nextProject,
                text = brandKit.brandName.trim(),
                startUs = playheadUs
            )
            nextProject = withCallout
        }
        _activeProjectState.value = ProjectLoadState.Ready(nextProject)
        viewModelScope.launch {
            if (saveAsDefault) {
                container.brandKitRepository.saveDefaultBrandKit(brandKit)
            }
            container.projectRepository.saveProject(nextProject)
        }
        showStudioNotification("Brand Kit applied to project.", StudioNotificationType.SUCCESS)
    }

    fun importBrandLogo(uri: Uri, currentKit: BrandKitSpec, onImported: (BrandKitSpec) -> Unit) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project
        viewModelScope.launch {
            val path = container.brandKitRepository.importBrandLogo(uri)
            if (path != null) {
                val assetId = "brand_logo_${UUID.randomUUID().toString().take(6)}"
                val updatedKit = currentKit.copy(logoAssetId = path)
                if (current != null) {
                    val logoAsset = MediaAsset(
                        id = assetId,
                        uri = Uri.fromFile(java.io.File(path)).toString(),
                        localPath = path,
                        displayName = "Brand Logo",
                        mediaType = MediaType.IMAGE
                    )
                    val updatedProject = current.copy(
                        brandKit = updatedKit,
                        assets = (current.assets.filterNot { it.displayName == "Brand Logo" } + logoAsset)
                    )
                    _activeProjectState.value = ProjectLoadState.Ready(updatedProject)
                    container.projectRepository.saveProject(updatedProject)
                }
                container.brandKitRepository.saveDefaultBrandKit(updatedKit)
                onImported(updatedKit)
                showStudioNotification("Brand logo saved locally.", StudioNotificationType.SUCCESS)
            } else {
                showStudioNotification("Could not load selected logo image.", StudioNotificationType.WARNING)
            }
        }
    }

    private fun resolveTargetTrackAndClip(project: EditorProject, playheadUs: Long): Pair<String, String>? {
        val selTrackId = _selectedTrackId.value
        val selClipId = _selectedClipId.value
        if (selTrackId != null && selClipId != null) {
            val selTrack = project.tracks.firstOrNull { it.id == selTrackId }
            val selClip = selTrack?.clips?.firstOrNull { it.id == selClipId }
            if (selClip != null) {
                val end = selClip.timelineStartUs + TimelineEngine.clipDurationUs(selClip)
                if (playheadUs in (selClip.timelineStartUs + 1) until end) {
                    return selTrackId to selClipId
                }
            }
        }
        project.tracks.forEach { track ->
            val match = track.clips.firstOrNull { clip ->
                val end = clip.timelineStartUs + TimelineEngine.clipDurationUs(clip)
                playheadUs in (clip.timelineStartUs + 1) until end
            }
            if (match != null) return track.id to match.id
        }
        return null
    }

    // --- Canvas Aspect Ratio & Audio ---

    fun updateActiveProjectAspect(aspectRatio: AspectRatioPreset) {
        updateActiveProject(recordHistory = true) { project ->
            project.copy(
                aspectRatio = aspectRatio,
                width = aspectRatio.width,
                height = aspectRatio.height
            )
        }
    }

    fun updateActiveProjectCustomAspect(width: Int, height: Int) {
        val safeW = (width.coerceIn(320, 3840) / 2) * 2
        val safeH = (height.coerceIn(320, 3840) / 2) * 2
        updateActiveProject(recordHistory = true) { project ->
            project.copy(
                aspectRatio = AspectRatioPreset.CUSTOM,
                width = safeW,
                height = safeH
            )
        }
        showStudioNotification("Canvas set to ${safeW} × ${safeH}.", StudioNotificationType.SUCCESS)
    }

    fun updateActiveProjectNotes(notes: String) {
        updateActiveProject(recordHistory = false) { project ->
            project.copy(notes = notes)
        }
    }

    fun updateActiveProjectNoiseClean(enabled: Boolean, preset: NoiseCleanPreset) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        commandStack.pushBeforeEdit(current)
        syncUndoRedoFlags()
        val updatedTracks = current.tracks.map { track ->
            track.copy(
                clips = track.clips.map { clip ->
                    clip.copy(
                        audioEnhancement = clip.audioEnhancement.copy(
                            noiseCleanEnabled = enabled,
                            preset = preset,
                            suppressionStrength = preset.suppressionStrength,
                            voiceIsolationLevel = preset.voiceIsolation
                        )
                    )
                }
            )
        }
        val updated = current.copy(tracks = updatedTracks)
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        viewModelScope.launch {
            container.projectRepository.saveProject(
                project = updated,
                noiseCleanEnabled = enabled,
                noiseCleanPreset = preset
            )
        }
    }

    fun toggleTrackVisibility(trackId: String) {
        updateActiveProject(recordHistory = true) { project ->
            project.copy(
                tracks = project.tracks.map { track ->
                    if (track.id == trackId) track.copy(visible = !track.visible) else track
                }
            )
        }
    }

    fun toggleTrackMute(trackId: String) {
        updateActiveProject(recordHistory = true) { project ->
            project.copy(
                tracks = project.tracks.map { track ->
                    if (track.id == trackId) track.copy(muted = !track.muted) else track
                }
            )
        }
    }

    private inline fun updateActiveProject(
        recordHistory: Boolean = false,
        transform: (EditorProject) -> EditorProject
    ) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val updated = transform(current)
        if (updated == current) return
        if (recordHistory) {
            commandStack.pushBeforeEdit(current)
            syncUndoRedoFlags()
        }
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        viewModelScope.launch {
            container.projectRepository.saveProject(updated)
        }
    }

    // --- Export Actions (Media3 Transformer) ---

    fun startMp4Export(profile: ExportRenderProfile = ExportRenderProfile()) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        container.basicMediaExporter.startExport(
            project = current,
            missingAssetIds = _missingAssetIds.value,
            scope = viewModelScope,
            subtitleDisplayMode = _subtitleDisplayMode.value,
            profile = profile
        )
    }

    fun cancelMp4Export() {
        container.basicMediaExporter.cancelExport()
    }

    fun resetExportState() {
        container.basicMediaExporter.resetState()
    }

    fun saveLastExportToGallery(filePath: String) {
        val project = (_activeProjectState.value as? ProjectLoadState.Ready)?.project
        val displayName = (project?.name ?: "kimo_export").replace(Regex("[^A-Za-z0-9_-]"), "_")
        viewModelScope.launch {
            val savedUri = container.basicMediaExporter.saveExportToGallery(filePath, displayName)
            if (savedUri != null) {
                showStudioNotification("Saved MP4 to Movies/Kimo Editor.", StudioNotificationType.SUCCESS)
            } else {
                showStudioNotification("Could not save MP4 to device gallery.", StudioNotificationType.WARNING)
            }
        }
    }

    fun buildShareExportIntent(filePath: String): Intent? {
        return container.basicMediaExporter.buildShareIntent(filePath)
    }

    fun renameProject(projectId: String, newName: String) {
        viewModelScope.launch {
            container.projectRepository.renameProject(projectId, newName)
            val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project
            if (current != null && current.id == projectId && newName.isNotBlank()) {
                _activeProjectState.value = ProjectLoadState.Ready(current.copy(name = newName.trim()))
            }
        }
    }

    fun duplicateProject(projectId: String) {
        viewModelScope.launch {
            container.projectRepository.duplicateProject(projectId)
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            container.projectRepository.deleteProject(projectId)
        }
    }

    // --- M5 Offline Model Downloader & SHA-256 Verification ---

    fun refreshModelStorageStats() {
        _modelStorageBytes.value = container.modelDownloadManager.calculateUsedStorageBytes()
    }

    fun downloadModel(spec: LocalModelSpec) {
        container.modelDownloadManager.startDownload(
            spec = spec,
            wifiOnly = settings.value.wifiOnlyDownloads,
            scope = viewModelScope
        ) { success, message ->
            refreshModelStorageStats()
            showStudioNotification(
                message = message,
                type = if (success) StudioNotificationType.SUCCESS else StudioNotificationType.WARNING
            )
        }
    }

    fun cancelModelDownload(modelId: String) {
        container.modelDownloadManager.cancelDownload(modelId)
        refreshModelStorageStats()
    }

    fun deleteModel(spec: LocalModelSpec) {
        viewModelScope.launch {
            container.modelDownloadManager.deleteModel(spec)
            refreshModelStorageStats()
            showStudioNotification("${spec.name} removed from device storage.", StudioNotificationType.INFO)
        }
    }

    fun isModelInstalled(modelId: String): Boolean {
        return modelStates.value.any {
            it.id == modelId && it.installStatus == ModelInstallStatus.INSTALLED.name
        }
    }

    fun hasAnyAsrModelInstalled(): Boolean {
        val asrIds = modelCatalog.filter { it.category == ModelCategory.SPEECH_TO_TEXT }.map { it.id }.toSet()
        return modelStates.value.any {
            it.id in asrIds && it.installStatus == ModelInstallStatus.INSTALLED.name
        }
    }

    fun hasTranslationModelInstalled(): Boolean {
        val trIds = modelCatalog.filter { it.category == ModelCategory.TRANSLATION }.map { it.id }.toSet()
        return modelStates.value.any {
            it.id in trIds && it.installStatus == ModelInstallStatus.INSTALLED.name
        }
    }

    fun resolveAsrModelsForLanguage(language: AsrLanguage): List<LocalModelSpec> {
        val allAsr = modelCatalog.filter { it.category == ModelCategory.SPEECH_TO_TEXT }
        val preferred = when (language) {
            AsrLanguage.TAMIL -> allAsr.filter { it.id == "shruti_ta" || it.id == "shruti_hi_en" }
            AsrLanguage.BENGALI -> allAsr.filter { it.id == "shruti_bn" || it.id == "shruti_hi_en" }
            AsrLanguage.HINDI, AsrLanguage.HINGLISH, AsrLanguage.ENGLISH, AsrLanguage.AUTO ->
                allAsr.filter { it.id == "shruti_hi_en" } + allAsr.filter { it.id != "shruti_hi_en" }
            else -> allAsr
        }
        return preferred.distinctBy { it.id }
    }

    fun openOnDemandModelPromptForAsr() {
        val lang = _asrLanguage.value
        _onDemandModelPrompt.value = OnDemandModelPrompt(
            title = "Download Shruti Speech Model",
            description = "Choose a Shruti offline speech-to-text pack for ${lang.label} so Kimo can transcribe real spoken words into subtitles.",
            requiredModels = resolveAsrModelsForLanguage(lang),
            continueLabel = "Generate Subtitles",
            allowContinueWithoutModel = false,
            onContinue = { generateAutoSubtitles(forceRefresh = true) }
        )
    }

    fun openOnDemandModelPromptForTranslation() {
        val translationModels = modelCatalog.filter { it.category == ModelCategory.TRANSLATION }
        _onDemandModelPrompt.value = OnDemandModelPrompt(
            title = "Download Offline Translation Pack",
            description = "Download OPUS-MT English ↔ Hindi for private offline subtitle translation.",
            requiredModels = translationModels,
            continueLabel = "Translate Subtitles",
            allowContinueWithoutModel = false,
            onContinue = { translateProjectSubtitles(forceRefresh = true) }
        )
    }

    fun dismissOnDemandModelPrompt() {
        _onDemandModelPrompt.value = null
    }

    fun verifyModel(spec: LocalModelSpec) {
        viewModelScope.launch {
            val (ok, message) = container.modelDownloadManager.verifyInstalledModel(spec)
            showStudioNotification(
                message = "${spec.name}: $message",
                type = if (ok) StudioNotificationType.SUCCESS else StudioNotificationType.WARNING
            )
        }
    }

    // --- M5 Hybrid Media Analysis (Local Offline + Optional Gemini 3.8 Flash Fallback) ---

    fun setAiAnalysisMode(mode: AiAnalysisMode) {
        _aiAnalysisMode.value = mode
    }

    fun clearAiAnalysis() {
        _aiAnalysisState.value = AiAnalysisUiState.Idle
    }

    fun analyzeSelectedOrFirstAsset(forceRefresh: Boolean = false) {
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
        val mirageInstalled = isModelInstalled("mirage_v1")

        viewModelScope.launch {
            _aiAnalysisState.value = AiAnalysisUiState.Analyzing(
                message = if (mode == AiAnalysisMode.GEMINI_WITH_LOCAL_FALLBACK) {
                    "Analyzing \"${targetAsset.displayName}\" with Gemini 3.8 Flash (auto offline fallback)…"
                } else {
                    "Analyzing \"${targetAsset.displayName}\" offline on-device…"
                }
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
                throw e
            } catch (e: Exception) {
                _aiAnalysisState.value = AiAnalysisUiState.Error(
                    e.localizedMessage ?: "Media analysis failed."
                )
            }
        }
    }

    fun applyAiSmartFramingAndMotion(result: MediaAnalysisResult) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val targetPair = resolveSelectedOrFirstVisualClip(current, result.assetId) ?: run {
            showStudioNotification("Select a visual clip to apply Smart Framing & Motion.", StudioNotificationType.WARNING)
            return
        }
        val (trackId, clipId) = targetPair
        val track = current.tracks.firstOrNull { it.id == trackId } ?: return
        if (track.locked) {
            showStudioNotification("${track.name} is locked.", StudioNotificationType.WARNING)
            return
        }
        val existingClip = track.clips.firstOrNull { it.id == clipId } ?: return

        commandStack.pushBeforeEdit(current)
        syncUndoRedoFlags()

        // Smoothly re-center subject bounding box into canvas focal center
        val offsetX = ((0.5f - result.subjectBox.centerX) * 0.45f).coerceIn(-0.35f, 0.35f)
        val offsetY = ((0.5f - result.subjectBox.centerY) * 0.45f).coerceIn(-0.35f, 0.35f)
        val smartScale = if (result.subjectBox.width < 0.55f) 1.12f else 1.04f

        var updated = TimelineEngine.updateClipTransform(
            project = current,
            trackId = trackId,
            clipId = clipId,
            transform = existingClip.transform.copy(
                translateX = offsetX,
                translateY = offsetY,
                scaleX = smartScale,
                scaleY = smartScale
            )
        )
        updated = MotionPresetEngine.applyMotionPresetToClip(
            project = updated,
            trackId = trackId,
            clipId = clipId,
            presetId = result.recommendedMotionPreset()
        )
        val look = result.recommendedLook()
        if (look != null) {
            val hasLookAlready = updated.tracks
                .firstOrNull { it.id == trackId }
                ?.clips?.firstOrNull { it.id == clipId }
                ?.effects?.any { it.effectType == look.effectType } == true
            if (!hasLookAlready) {
                updated = MotionPresetEngine.toggleEffectOnClip(updated, trackId, clipId, look)
            }
        }

        _selectedTrackId.value = trackId
        _selectedClipId.value = clipId
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        viewModelScope.launch { container.projectRepository.saveProject(updated) }
        showStudioNotification(
            message = "Applied Smart Framing + ${result.recommendedMotionPreset().label}.",
            type = StudioNotificationType.SUCCESS
        )
    }

    fun applyAiSmartCut(cut: SmartClipSuggestion, onSeekTarget: (Long) -> Unit = {}) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val activeResult = (_aiAnalysisState.value as? AiAnalysisUiState.Ready)?.result
        val targetPair = resolveSelectedOrFirstVisualClip(current, activeResult?.assetId) ?: run {
            showStudioNotification("No editable clip found for Smart Cut.", StudioNotificationType.WARNING)
            return
        }
        val (trackId, clipId) = targetPair
        val track = current.tracks.firstOrNull { it.id == trackId } ?: return
        if (track.locked) {
            showStudioNotification("${track.name} is locked.", StudioNotificationType.WARNING)
            return
        }
        val clip = track.clips.firstOrNull { it.id == clipId } ?: return
        val clipDuration = TimelineEngine.clipDurationUs(clip)
        val clipEnd = clip.timelineStartUs + clipDuration

        // Map relative cut window onto clip timeline range
        val targetSplitStart = (clip.timelineStartUs + cut.startUs)
            .coerceIn(clip.timelineStartUs, clipEnd)
        val targetSplitEnd = (clip.timelineStartUs + cut.endUs)
            .coerceIn(targetSplitStart, clipEnd)

        var updated = current
        var changed = false

        // Split at cut start if strictly inside clip
        if (targetSplitStart > clip.timelineStartUs + 250_000L && targetSplitStart < clipEnd - 250_000L) {
            TimelineEngine.splitClipAtPlayhead(updated, trackId, clipId, targetSplitStart)?.let {
                updated = it
                changed = true
            }
        }

        // Split at cut end on whichever clip now spans targetSplitEnd
        val secondCandidate = updated.tracks
            .firstOrNull { it.id == trackId }
            ?.clips?.firstOrNull { c ->
                val end = c.timelineStartUs + TimelineEngine.clipDurationUs(c)
                targetSplitEnd > c.timelineStartUs + 250_000L && targetSplitEnd < end - 250_000L
            }
        if (secondCandidate != null) {
            TimelineEngine.splitClipAtPlayhead(updated, trackId, secondCandidate.id, targetSplitEnd)?.let {
                updated = it
                changed = true
            }
        }

        if (changed) {
            commandStack.pushBeforeEdit(current)
            syncUndoRedoFlags()
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            viewModelScope.launch { container.projectRepository.saveProject(updated) }
            onSeekTarget(targetSplitStart)
            showStudioNotification("Applied Smart Cut: ${cut.title}.", StudioNotificationType.SUCCESS)
        } else {
            onSeekTarget(targetSplitStart)
            showStudioNotification("Jumped playhead to ${cut.title}.", StudioNotificationType.INFO)
        }
    }

    private fun resolveSelectedOrFirstVisualClip(
        project: EditorProject,
        preferredAssetId: String?
    ): Pair<String, String>? {
        val selTrackId = _selectedTrackId.value
        val selClipId = _selectedClipId.value
        if (selTrackId != null && selClipId != null) {
            val found = project.tracks.firstOrNull { it.id == selTrackId }
                ?.clips?.firstOrNull { it.id == selClipId }
            if (found != null) return selTrackId to selClipId
        }
        if (preferredAssetId != null) {
            project.tracks.forEach { track ->
                val match = track.clips.firstOrNull { it.assetId == preferredAssetId }
                if (match != null) return track.id to match.id
            }
        }
        val firstTrack = project.tracks.firstOrNull { it.clips.isNotEmpty() } ?: return null
        val firstClip = firstTrack.clips.firstOrNull() ?: return null
        return firstTrack.id to firstClip.id
    }

    // --- M6 Shruti Offline ASR & Auto Subtitles ---

    fun setAsrMode(mode: AsrEngineMode) {
        _asrMode.value = mode
    }

    fun setAsrLanguage(language: AsrLanguage) {
        _asrLanguage.value = language
    }

    fun generateAutoSubtitles(forceRefresh: Boolean = false) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project
        if (current == null) {
            _asrUiState.value = AsrUiState.Error("Open a project before generating subtitles.")
            return
        }
        val subtitleTrack = current.tracks.firstOrNull { it.type == TrackType.SUBTITLE }
        if (subtitleTrack?.locked == true) {
            _asrUiState.value = AsrUiState.Error("Subtitle track is locked. Unlock it to generate captions.")
            return
        }

        val targetAsset = current.assets.firstOrNull { it.mediaType == MediaType.AUDIO }
            ?: current.assets.firstOrNull { it.mediaType == MediaType.VIDEO }
            ?: current.assets.firstOrNull()

        val mode = _asrMode.value
        val language = _asrLanguage.value
        val shrutiInstalled = hasAnyAsrModelInstalled()
        if (mode == AsrEngineMode.LOCAL_OFFLINE && !shrutiInstalled && current.notes.isBlank()) {
            val required = resolveAsrModelsForLanguage(language)
            val msg = "Shruti offline ASR model is not downloaded. Download a speech pack to transcribe real captions."
            _asrUiState.value = AsrUiState.ModelRequired(
                requiredModels = required,
                message = msg
            )
            _onDemandModelPrompt.value = OnDemandModelPrompt(
                title = "Download Shruti Speech Model",
                description = msg,
                requiredModels = required,
                continueLabel = "Generate Subtitles",
                allowContinueWithoutModel = false,
                onContinue = { generateAutoSubtitles(forceRefresh = true) }
            )
            return
        }
        val projectDuration = TimelineEngine.computeProjectDurationUs(current)
            .coerceAtLeast(targetAsset?.durationUs ?: 5_000_000L)

        viewModelScope.launch {
            _asrUiState.value = AsrUiState.Transcribing(
                if (mode == AsrEngineMode.GEMINI_ASSIST_WITH_LOCAL_FALLBACK) {
                    "Transcribing audio with Gemini Assist (offline Shruti fallback ready)…"
                } else {
                    "Detecting speech windows & building ${language.label} captions offline…"
                }
            )
            try {
                val result = container.hybridAsrEngine.generateSubtitles(
                    asset = targetAsset,
                    mode = mode,
                    language = language,
                    scriptNotes = current.notes,
                    totalDurationUs = projectDuration,
                    shrutiModelInstalled = shrutiInstalled,
                    forceRefresh = forceRefresh
                )
                val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: current
                val updated = SubtitleFormatter.syncSubtitlesToProject(latest, result.cues)
                commandStack.pushBeforeEdit(latest)
                syncUndoRedoFlags()
                _activeProjectState.value = ProjectLoadState.Ready(updated)
                container.projectRepository.saveProject(updated)
                _asrUiState.value = AsrUiState.Ready(result)
                showStudioNotification(
                    message = if (result.cues.isEmpty()) {
                        result.notice ?: "No caption lines found. Add script notes or switch to Gemini Assist."
                    } else {
                        "Added ${result.cues.size} subtitle cues to timeline."
                    },
                    type = if (result.cues.isEmpty()) StudioNotificationType.INFO else StudioNotificationType.SUCCESS
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _asrUiState.value = AsrUiState.Error(
                    e.localizedMessage ?: "Auto subtitle generation failed."
                )
            }
        }
    }

    fun addManualSubtitleCue(startUs: Long, endUs: Long, text: String) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val subtitleTrack = current.tracks.firstOrNull { it.type == TrackType.SUBTITLE }
        if (subtitleTrack?.locked == true) {
            showStudioNotification("Subtitle track is locked.", StudioNotificationType.WARNING)
            return
        }
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return

        val lang = _asrLanguage.value.let { if (it == AsrLanguage.AUTO) "en" else it.code }
        val newCue = SubtitleCue(
            id = "cue_${UUID.randomUUID().toString().take(8)}",
            startUs = startUs.coerceAtLeast(0L),
            endUs = endUs.coerceAtLeast(startUs + 400_000L),
            originalText = cleanText,
            sourceLanguage = lang
        )
        val updated = SubtitleFormatter.syncSubtitlesToProject(current, current.subtitles + newCue)
        commandStack.pushBeforeEdit(current)
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        viewModelScope.launch { container.projectRepository.saveProject(updated) }
        showStudioNotification("Subtitle cue added.", StudioNotificationType.SUCCESS)
    }

    fun importSubtitleCues(imported: List<SubtitleCue>) {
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

    fun updateSubtitleCue(cueId: String, newText: String, startUs: Long, endUs: Long) {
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

    fun deleteSubtitleCue(cueId: String) {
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

    // --- M7 Offline Translation & Bilingual Subtitle Sync ---

    fun setTranslationMode(mode: TranslationEngineMode) {
        _translationMode.value = mode
    }

    fun setTargetTranslationLanguage(language: TranslationLanguage) {
        _targetTranslationLanguage.value = language
    }

    fun setSubtitleDisplayMode(mode: SubtitleDisplayMode) {
        _subtitleDisplayMode.value = mode
    }

    fun translateProjectSubtitles(forceRefresh: Boolean = false) {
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

        viewModelScope.launch {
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
                throw e
            } catch (e: Exception) {
                _translationUiState.value = TranslationUiState.Error(
                    e.localizedMessage ?: "Subtitle translation failed."
                )
            }
        }
    }

    fun updateSubtitleCueTranslation(cueId: String, translatedText: String?) {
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

    fun clearSubtitleTranslations() {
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

    // --- M8 Subtitle Studio Styling & Burn-in ---

    fun updateSubtitleStyle(style: SubtitleStyleSpec) {
        updateActiveProject(recordHistory = true) { project ->
            project.copy(subtitleStyle = style)
        }
    }

    fun applySubtitlePreset(preset: SubtitleTemplatePreset) {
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

    // --- M9 Auto Noise Clean DSP, Multi-Track Audio Mixer & Offline TTS Voiceover ---

    fun updateActiveProjectAudioEnhancement(spec: AudioEnhancementSpec) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        commandStack.pushBeforeEdit(current)
        syncUndoRedoFlags()
        val updatedTracks = current.tracks.map { track ->
            track.copy(
                clips = track.clips.map { clip ->
                    clip.copy(
                        audioEnhancement = clip.audioEnhancement.copy(
                            noiseCleanEnabled = spec.noiseCleanEnabled,
                            preset = spec.preset,
                            suppressionStrength = spec.suppressionStrength.coerceIn(0f, 1f),
                            voiceIsolationLevel = spec.voiceIsolationLevel.coerceIn(0f, 1f),
                            voiceClarityBoost = spec.voiceClarityBoost.coerceIn(0f, 1f),
                            loudnessTargetLufs = spec.loudnessTargetLufs.coerceIn(-24f, -10f),
                            pitchFactor = spec.pitchFactor.coerceIn(0.65f, 1.45f),
                            voiceProfile = spec.voiceProfile
                        )
                    )
                }
            )
        }
        val updated = current.copy(tracks = updatedTracks)
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        viewModelScope.launch {
            container.projectRepository.saveProject(
                project = updated,
                noiseCleanEnabled = spec.noiseCleanEnabled,
                noiseCleanPreset = spec.preset
            )
        }
    }

    fun updateTrackVolume(trackId: String, volume: Float) {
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

    fun generateOfflineVoiceover(
        scriptText: String,
        language: VoiceoverLanguage,
        speechRate: Float,
        pitch: Float,
        startUs: Long,
        autoDuckBackground: Boolean,
        voiceProfile: VoiceCharacterPreset = VoiceCharacterPreset.NATURAL
    ) {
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

    // Settings updates
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { container.settingsRepository.setThemeMode(mode) }
    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setDynamicColorEnabled(enabled) }
    fun setAccentPalette(palette: AccentPalette) = viewModelScope.launch { container.settingsRepository.setAccentPalette(palette) }
    fun setDefaultAspectRatio(aspect: AspectRatioPreset) = viewModelScope.launch { container.settingsRepository.setDefaultAspectRatio(aspect) }
    fun setDefaultResolution(res: ExportResolution) = viewModelScope.launch { container.settingsRepository.setDefaultResolution(res) }
    fun setDefaultFps(fps: Int) = viewModelScope.launch { container.settingsRepository.setDefaultFps(fps) }
    fun setDefaultNoiseCleanEnabled(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setDefaultNoiseCleanEnabled(enabled) }
    fun setDefaultNoiseCleanPreset(preset: NoiseCleanPreset) = viewModelScope.launch { container.settingsRepository.setDefaultNoiseCleanPreset(preset) }
    fun setTimelineSnapEnabled(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setTimelineSnapEnabled(enabled) }
    fun setHapticsEnabled(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setHapticsEnabled(enabled) }
    fun setReducedMotion(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setReducedMotion(enabled) }
    fun setWifiOnlyDownloads(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setWifiOnlyDownloads(enabled) }
    val kimoContainer: KimoContainer get() = container

    fun setInferenceThreads(threads: Int) = viewModelScope.launch { container.settingsRepository.setInferenceThreads(threads) }
    fun setCacheLimitMb(limitMb: Int) = viewModelScope.launch {
        container.settingsRepository.setCacheLimitMb(limitMb)
        container.storageLayout.evictCachesDownTo(limitMb.toLong() * 1024L * 1024L)
    }
    fun currentCacheUsageMb(): Long = container.storageLayout.calculateEvictableCacheBytes() / (1024L * 1024L)
    fun clearTemporaryCache(onCleared: (Long) -> Unit = {}) = viewModelScope.launch {
        val freedBytes = container.storageLayout.evictCachesDownTo(0L)
        onCleared(freedBytes / (1024L * 1024L))
        showStudioNotification("Temporary cache cleared. Your videos and projects are untouched.", StudioNotificationType.SUCCESS)
    }

    companion object {
        fun factory(container: KimoContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MainViewModel(container) as T
                }
            }
    }
}
