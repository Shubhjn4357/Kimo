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
    val selectedModelId: String? = null,
    val onSelectModel: ((String?) -> Unit)? = null,
    val continueLabel: String = "Continue",
    val allowContinueWithoutModel: Boolean = false,
    val skipActionLabel: String? = null,
    val onContinue: () -> Unit,
    val onContinueWithoutModel: (() -> Unit)? = null
)

data class MediaLibraryState(
    val assets: List<MediaAsset> = emptyList(),
    val isImporting: Boolean = false
)

data class SelectedMediaState(
    val selectedAssetIds: Set<String> = emptySet()
)

data class TimelineSelectionState(
    val trackId: String? = null,
    val clipId: String? = null
)

data class PreviewSelectionState(
    val assetId: String? = null,
    val isPreviewingLibraryMedia: Boolean = false
)

class MainViewModel(
    internal val container: KimoContainer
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
    val customTemplates: StateFlow<List<com.kimo.core.storage.SavedCustomTemplate>> =
        container.customTemplateRepository.customTemplates
    val allTemplatePresets: StateFlow<List<MotionTemplatePreset>> = customTemplates
        .map { saved -> saved.map { it.preset } + templatePresets }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), templatePresets)

    internal val _activeProjectState = MutableStateFlow<ProjectLoadState>(ProjectLoadState.Idle)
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

    internal val _isImportingMedia = MutableStateFlow(false)
    val isImportingMedia: StateFlow<Boolean> = _isImportingMedia.asStateFlow()

    private val _uploadProcessingState = MutableStateFlow<UploadProcessingState>(UploadProcessingState.Idle)
    val uploadProcessingState: StateFlow<UploadProcessingState> = _uploadProcessingState.asStateFlow()
    private var activeUploadJob: Job? = null

    internal val _canvasAiOverlayState = MutableStateFlow(com.kimo.features.studio.CanvasAiOverlayState())
    val canvasAiOverlayState: StateFlow<com.kimo.features.studio.CanvasAiOverlayState> = _canvasAiOverlayState.asStateFlow()
    internal var activeCanvasAiJob: Job? = null

    internal val _thumbnailsByAssetId = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    val thumbnailsByAssetId: StateFlow<Map<String, List<String>>> = _thumbnailsByAssetId.asStateFlow()

    private val _missingAssetIds = MutableStateFlow<Set<String>>(emptySet())
    val missingAssetIds: StateFlow<Set<String>> = _missingAssetIds.asStateFlow()

    internal val _waveformsByKey = MutableStateFlow<Map<String, List<Float>>>(emptyMap())
    val waveformsByKey: StateFlow<Map<String, List<Float>>> = _waveformsByKey.asStateFlow()

    private val _audioExtractionErrors = MutableStateFlow<Map<String, String>>(emptyMap())
    val audioExtractionErrors: StateFlow<Map<String, String>> = _audioExtractionErrors.asStateFlow()

    internal val _reversingProgressByClipId = MutableStateFlow<Map<String, Float>>(emptyMap())
    val reversingProgressByClipId: StateFlow<Map<String, Float>> = _reversingProgressByClipId.asStateFlow()
    internal val reverseJobs = mutableMapOf<String, Job>()

    internal val _clipAttributeClipboard = MutableStateFlow<com.kimo.core.model.ClipAttributeClipboard?>(null)
    val clipAttributeClipboard: StateFlow<com.kimo.core.model.ClipAttributeClipboard?> =
        _clipAttributeClipboard.asStateFlow()

    internal val _trackingProgressByClipId = MutableStateFlow<Map<String, Float>>(emptyMap())
    val trackingProgressByClipId: StateFlow<Map<String, Float>> = _trackingProgressByClipId.asStateFlow()

    internal val _autoReframeProgress = MutableStateFlow<Float?>(null)
    val autoReframeProgress: StateFlow<Float?> = _autoReframeProgress.asStateFlow()

    // Phase 5: Compound / Nested Clips & Slip/Slide Precision Trimming
    internal val _timelineTrimMode = MutableStateFlow(com.kimo.core.model.TimelineTrimMode.NORMAL)
    val timelineTrimMode: StateFlow<com.kimo.core.model.TimelineTrimMode> = _timelineTrimMode.asStateFlow()

    internal val _isCompoundMultiSelectMode = MutableStateFlow(false)
    val isCompoundMultiSelectMode: StateFlow<Boolean> = _isCompoundMultiSelectMode.asStateFlow()

    internal val _multiSelectedClipIds = MutableStateFlow<Set<String>>(emptySet())
    val multiSelectedClipIds: StateFlow<Set<String>> = _multiSelectedClipIds.asStateFlow()

    internal val _compoundEditPath = MutableStateFlow<List<String>>(emptyList())
    val compoundEditPath: StateFlow<List<String>> = _compoundEditPath.asStateFlow()

    internal val _slipPreviewState = MutableStateFlow<TimelineEngine.SlipPreviewState?>(null)
    val slipPreviewState: StateFlow<TimelineEngine.SlipPreviewState?> = _slipPreviewState.asStateFlow()

    internal val _slidePreviewState = MutableStateFlow<TimelineEngine.SlidePreviewState?>(null)
    val slidePreviewState: StateFlow<TimelineEngine.SlidePreviewState?> = _slidePreviewState.asStateFlow()

    internal var slideDragBaselineRoot: EditorProject? = null
    internal var slideDragBaselineScoped: EditorProject? = null

    private var audioExtractionJob: Job? = null
    private var thumbnailRefreshJob: Job? = null
    internal var proxyGenerationJob: Job? = null
    private var loadProjectJob: Job? = null

    internal val _fillerRemovalUiState = MutableStateFlow(com.kimo.features.studio.FillerRemovalUiState())
    val fillerRemovalUiState: StateFlow<com.kimo.features.studio.FillerRemovalUiState> =
        _fillerRemovalUiState.asStateFlow()
    internal var preFillerCutSnapshot: EditorProject? = null

    // M3 / Phase 18 Editing & Timeline Command Stack
    internal val commandStack = TimelineCommandStack(maxDepth = 60)

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private val _editHistoryEntries = MutableStateFlow<List<EditHistoryEntry>>(emptyList())
    val editHistoryEntries: StateFlow<List<EditHistoryEntry>> = _editHistoryEntries.asStateFlow()

    private val _pendingRecoveryDraft = MutableStateFlow<ProjectRecoveryDraft?>(null)
    val pendingRecoveryDraft: StateFlow<ProjectRecoveryDraft?> = _pendingRecoveryDraft.asStateFlow()

    private val _projectCheckpoints = MutableStateFlow<List<com.kimo.core.storage.ProjectCheckpoint>>(emptyList())
    val projectCheckpoints: StateFlow<List<com.kimo.core.storage.ProjectCheckpoint>> = _projectCheckpoints.asStateFlow()

    @Volatile
    private var lastContinuousEditLabel: String = ""
    @Volatile
    private var lastContinuousEditAtMs: Long = 0L
    @Volatile
    private var lastRecoveryDraftWriteMs: Long = 0L

    internal fun pushContinuousHistorySnapshot(current: EditorProject, label: String) {
        val now = System.currentTimeMillis()
        if (lastContinuousEditLabel != label || (now - lastContinuousEditAtMs) > 650L) {
            commandStack.pushBeforeEdit(current, label)
            syncUndoRedoFlags()
        }
        lastContinuousEditLabel = label
        lastContinuousEditAtMs = now
    }

    private val _timelineRippleEnabled = MutableStateFlow(false)
    val timelineRippleEnabled: StateFlow<Boolean> = _timelineRippleEnabled.asStateFlow()

    fun setTimelineRippleEnabled(enabled: Boolean) {
        _timelineRippleEnabled.value = enabled
    }

    private val _beatSnapEnabled = MutableStateFlow(true)
    val beatSnapEnabled: StateFlow<Boolean> = _beatSnapEnabled.asStateFlow()

    fun setBeatSnapEnabled(enabled: Boolean) {
        _beatSnapEnabled.value = enabled
    }

    internal val _selectedTrackId = MutableStateFlow<String?>(null)
    val selectedTrackId: StateFlow<String?> = _selectedTrackId.asStateFlow()

    internal val _selectedClipId = MutableStateFlow<String?>(null)
    val selectedClipId: StateFlow<String?> = _selectedClipId.asStateFlow()

    private val _selectedMediaAssetIds = MutableStateFlow<Set<String>>(emptySet())
    private val _previewLibraryAssetId = MutableStateFlow<String?>(null)

    val mediaLibraryState: StateFlow<MediaLibraryState> = combine(
        _activeProjectState,
        _isImportingMedia
    ) { projectState, importing ->
        val assets = (projectState as? ProjectLoadState.Ready)?.project?.assets.orEmpty()
        MediaLibraryState(assets = assets, isImporting = importing)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MediaLibraryState())

    val selectedMediaState: StateFlow<SelectedMediaState> = _selectedMediaAssetIds
        .combine(_activeProjectState) { ids, projectState ->
            val validIds = (projectState as? ProjectLoadState.Ready)?.project?.assets?.map { it.id }?.toSet().orEmpty()
            SelectedMediaState(selectedAssetIds = ids.intersect(validIds))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SelectedMediaState())

    val timelineSelectionState: StateFlow<TimelineSelectionState> = combine(
        _selectedTrackId,
        _selectedClipId
    ) { trackId, clipId ->
        TimelineSelectionState(trackId = trackId, clipId = clipId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TimelineSelectionState())

    val previewSelectionState: StateFlow<PreviewSelectionState> = _previewLibraryAssetId
        .combine(_activeProjectState) { assetId, projectState ->
            val exists = assetId != null && (projectState as? ProjectLoadState.Ready)?.project?.assets?.any { it.id == assetId } == true
            PreviewSelectionState(
                assetId = if (exists) assetId else null,
                isPreviewingLibraryMedia = exists
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PreviewSelectionState())

    @Volatile
    internal var studioPlayheadUs: Long = 0L

    private var scrubWindowJob: Job? = null
    private var debouncedSaveJob: Job? = null
    @Volatile
    private var pendingDraftProject: EditorProject? = null
    @Volatile
    private var autoCheckpointEditCount: Int = 0
    @Volatile
    private var lastAutoCheckpointAtMs: Long = 0L
    private var autoCheckpointJob: Job? = null

    internal fun scheduleDebouncedProjectSave(
        project: EditorProject,
        delayMs: Long = 280L,
        actionLabel: String = "Edit"
    ) {
        pendingDraftProject = project
        val now = System.currentTimeMillis()
        if (now - lastRecoveryDraftWriteMs > 1200L) {
            lastRecoveryDraftWriteMs = now
            viewModelScope.launch {
                container.projectRecoveryManager.writeDraft(project, actionLabel)
            }
        }
        autoCheckpointEditCount += 1
        if (autoCheckpointEditCount >= AUTO_CHECKPOINT_EDIT_THRESHOLD ||
            (lastAutoCheckpointAtMs > 0L && now - lastAutoCheckpointAtMs >= AUTO_CHECKPOINT_INTERVAL_MS)
        ) {
            autoCheckpointEditCount = 0
            lastAutoCheckpointAtMs = now
            maybeSaveAutoCheckpointInBackground(project, actionLabel)
        } else if (lastAutoCheckpointAtMs == 0L) {
            lastAutoCheckpointAtMs = now
        }
        debouncedSaveJob?.cancel()
        debouncedSaveJob = viewModelScope.launch {
            kotlinx.coroutines.delay(delayMs)
            val snapshot = pendingDraftProject
            if (snapshot != null && snapshot.id == project.id) {
                pendingDraftProject = null
                container.projectRepository.saveProject(snapshot)
            }
        }
    }

    private fun maybeSaveAutoCheckpointInBackground(project: EditorProject, actionLabel: String) {
        autoCheckpointJob?.cancel()
        autoCheckpointJob = viewModelScope.launch(container.dispatchers.io) {
            val cleanAction = actionLabel.trim().take(24).ifBlank { "Auto-Save" }
            runCatching {
                container.projectRecoveryManager.saveCheckpoint(
                    project = project,
                    label = "Auto · $cleanAction",
                    isAutoCheckpoint = true
                )
                val updatedList = container.projectRecoveryManager.listCheckpoints(project.id)
                if ((_activeProjectState.value as? ProjectLoadState.Ready)?.project?.id == project.id) {
                    _projectCheckpoints.value = updatedList
                }
            }
        }
    }

    internal fun persistProjectImmediately(project: EditorProject) {
        if (pendingDraftProject?.id == project.id) {
            pendingDraftProject = null
            debouncedSaveJob?.cancel()
        }
        viewModelScope.launch {
            container.projectRepository.saveProject(project)
        }
    }

    fun flushPendingProjectSave() {
        val pending = pendingDraftProject
            ?: (_activeProjectState.value as? ProjectLoadState.Ready)?.project
            ?: return
        pendingDraftProject = null
        debouncedSaveJob?.cancel()
        debouncedSaveJob = null
        viewModelScope.launch {
            container.projectRepository.saveProject(pending)
        }
    }

    private val _keyframeEditModeActive = MutableStateFlow(false)
    val keyframeEditModeActive: StateFlow<Boolean> = _keyframeEditModeActive.asStateFlow()

    private val _copiedKeyframes = MutableStateFlow<List<Keyframe>>(emptyList())
    val copiedKeyframes: StateFlow<List<Keyframe>> = _copiedKeyframes.asStateFlow()

    fun updateStudioPlayheadUs(playheadUs: Long) {
        val clamped = playheadUs.coerceAtLeast(0L)
        studioPlayheadUs = clamped
        val project = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        if (project.assets.none { it.mediaType != MediaType.AUDIO }) return
        scrubWindowJob?.cancel()
        scrubWindowJob = viewModelScope.launch {
            delay(240L)
            val currentProject = (_activeProjectState.value as? ProjectLoadState.Ready)
                ?.project
                ?.takeIf { it.id == project.id }
                ?: return@launch
            val ranked = container.mediaImportEngine.rankAssetsAroundPlayhead(currentProject, clamped)
            val topWindow = ranked.take(MAX_SCRUB_CACHE_WINDOW)
            val missingNearby = topWindow.any { _thumbnailsByAssetId.value[it.id].isNullOrEmpty() }
            val exceedsWindow = _thumbnailsByAssetId.value.size > MAX_SCRUB_CACHE_WINDOW
            if (missingNearby || exceedsWindow) {
                refreshAssetsAndThumbnails(currentProject, clamped)
            }
        }
    }

    private val _timelineZoom = MutableStateFlow(1f)
    val timelineZoom: StateFlow<Float> = _timelineZoom.asStateFlow()

    private val _studioNotification = MutableStateFlow<StudioNotificationMessage?>(null)
    val studioNotification: StateFlow<StudioNotificationMessage?> = _studioNotification.asStateFlow()

    val exportState: StateFlow<ExportState> = container.basicMediaExporter.exportState
    val deviceCodecProfile: DeviceCodecProfile
        get() = container.basicMediaExporter.deviceCapabilities
    val defaultBrandKit: StateFlow<BrandKitSpec> = container.brandKitRepository.defaultBrandKit
    val brandProfiles: StateFlow<List<BrandKitSpec>> = container.brandKitRepository.brandProfiles

    // M5 Model Downloader & Hybrid AI Analysis State
    val modelDownloads: StateFlow<Map<String, ModelDownloadProgress>> = container.modelDownloadManager.downloads

    internal val _onDemandModelPrompt = MutableStateFlow<OnDemandModelPrompt?>(null)
    val onDemandModelPrompt: StateFlow<OnDemandModelPrompt?> = _onDemandModelPrompt.asStateFlow()

    private val _modelStorageBytes = MutableStateFlow(0L)
    val modelStorageBytes: StateFlow<Long> = _modelStorageBytes.asStateFlow()

    internal val _aiAnalysisMode = MutableStateFlow(AiAnalysisMode.LOCAL_OFFLINE)
    val aiAnalysisMode: StateFlow<AiAnalysisMode> = _aiAnalysisMode.asStateFlow()

    internal val _aiAnalysisState = MutableStateFlow<AiAnalysisUiState>(AiAnalysisUiState.Idle)
    val aiAnalysisState: StateFlow<AiAnalysisUiState> = _aiAnalysisState.asStateFlow()

    // M6 Shruti Offline ASR & Auto Subtitles State
    private val _asrMode = MutableStateFlow(AsrEngineMode.LOCAL_OFFLINE)
    val asrMode: StateFlow<AsrEngineMode> = _asrMode.asStateFlow()

    internal val _asrLanguage = MutableStateFlow(AsrLanguage.AUTO)
    val asrLanguage: StateFlow<AsrLanguage> = _asrLanguage.asStateFlow()

    internal val _captionConfig = MutableStateFlow(com.kimo.core.asr.CaptionGenerationConfig())
    val captionConfig: StateFlow<com.kimo.core.asr.CaptionGenerationConfig> = _captionConfig.asStateFlow()

    private val _asrUiState = MutableStateFlow<AsrUiState>(AsrUiState.Idle)
    val asrUiState: StateFlow<AsrUiState> = _asrUiState.asStateFlow()

    // M7 Offline Translation & Bilingual Subtitle Sync State
    internal val _translationMode = MutableStateFlow(TranslationEngineMode.LOCAL_OFFLINE)
    val translationMode: StateFlow<TranslationEngineMode> = _translationMode.asStateFlow()

    internal val _targetTranslationLanguage = MutableStateFlow(TranslationLanguage.HINDI)
    val targetTranslationLanguage: StateFlow<TranslationLanguage> = _targetTranslationLanguage.asStateFlow()

    internal val _subtitleDisplayMode = MutableStateFlow(SubtitleDisplayMode.BILINGUAL)
    val subtitleDisplayMode: StateFlow<SubtitleDisplayMode> = _subtitleDisplayMode.asStateFlow()

    internal val _translationUiState = MutableStateFlow<TranslationUiState>(TranslationUiState.Idle)
    val translationUiState: StateFlow<TranslationUiState> = _translationUiState.asStateFlow()

    // M9 Offline TTS & Live Mic Voiceover State
    internal val _voiceoverUiState = MutableStateFlow<VoiceoverUiState>(VoiceoverUiState.Idle)
    val voiceoverUiState: StateFlow<VoiceoverUiState> = _voiceoverUiState.asStateFlow()
    val voiceoverRecordingState: StateFlow<com.kimo.core.audio.VoiceoverRecordingSnapshot> =
        container.liveVoiceoverRecorder.state

    val cloudSyncStatus: StateFlow<com.kimo.core.cloud.CloudSyncStatus> =
        container.cloudSyncCoordinator.status

    val cloudProjectBackups: StateFlow<List<com.kimo.core.cloud.CloudProjectBackup>> =
        container.cloudSyncCoordinator.projectBackups

    val savedCameraLooks: StateFlow<List<com.kimo.core.model.CustomColorPreset>> =
        container.cameraPreferencesDataStore.prefsFlow
            .map { prefs ->
                prefs.savedProPresets.values
                    .sortedBy { it.slot.ordinal }
                    .map { ColorGradingEngine.savedProPresetToColorPreset(it) }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    fun triggerCloudSyncNow() {
        container.cloudSyncCoordinator.syncAllLocalToCloud()
        showStudioNotification("Syncing projects & templates to Kimo Cloud…", StudioNotificationType.INFO)
    }

    fun restoreCloudProjectBackup(
        backup: com.kimo.core.cloud.CloudProjectBackup,
        onRestoredProject: (String) -> Unit
    ) {
        viewModelScope.launch {
            val result = container.cloudSyncCoordinator.restoreCloudProject(backup)
            if (result == null) {
                showStudioNotification("Could not decode cloud backup for ${backup.name}.", StudioNotificationType.WARNING)
            } else {
                val relinkNote = if (result.missingAssetCount > 0) {
                    " Relink ${result.missingAssetCount} missing clip(s) on this device."
                } else {
                    ""
                }
                showStudioNotification(
                    "Restored \"${result.project.name}\" from Cloud.$relinkNote",
                    if (result.missingAssetCount > 0) StudioNotificationType.INFO else StudioNotificationType.SUCCESS
                )
                onRestoredProject(result.project.id)
            }
        }
    }

    fun deleteCloudAccountAndData(
        context: android.content.Context,
        onFinished: (String?) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = container.cloudSyncCoordinator.deleteAccountAndCloudData(context)
            res.onSuccess {
                showStudioNotification("Cloud account & synced data deleted.", StudioNotificationType.SUCCESS)
                onFinished(null)
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Could not delete cloud account."
                showStudioNotification(msg, StudioNotificationType.WARNING)
                onFinished(msg)
            }
        }
    }

    fun signOutCloudSync(context: android.content.Context) {
        viewModelScope.launch {
            container.cloudSyncCoordinator.signOut(context)
            showStudioNotification("Signed out of Kimo Cloud Sync.", StudioNotificationType.INFO)
        }
    }

    init {
        container.cloudSyncCoordinator.startObservingAuthState(viewModelScope)
        viewModelScope.launch(container.dispatchers.io) {
            // Defer model catalog seeding & disk stats slightly so CameraX cold startup gets full CPU/IO priority.
            delay(1200L)
            runCatching { container.modelRegistryRepository.ensureSeeded() }
            runCatching { refreshModelStorageStats() }
        }
        viewModelScope.launch {
            container.settingsRepository.settingsFlow
                .catch { _settingsLoaded.value = true }
                .collect {
                    _settingsLoaded.value = true
                }
        }
        viewModelScope.launch {
            delay(900L)
            if (!_settingsLoaded.value) {
                _settingsLoaded.value = true
            }
        }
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
            val customSaved = presetId?.let { id -> container.customTemplateRepository.findByPresetId(id) }
            val matchedPreset = customSaved?.preset ?: presetId?.let { id -> templatePresets.firstOrNull { it.id == id } }
            val finalProject = if (matchedPreset != null) {
                var hydrated = MotionPresetEngine.hydrateTemplateProject(createdRaw, matchedPreset)
                if (customSaved != null) {
                    hydrated = hydrated.copy(
                        depthTypography = customSaved.depthTypography,
                        subtitleStyle = customSaved.subtitleStyle ?: hydrated.subtitleStyle
                    )
                }
                hydrated.also { container.projectRepository.saveProject(it) }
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
        val toFlush = pendingDraftProject ?: currentReady
        pendingDraftProject = null
        debouncedSaveJob?.cancel()
        debouncedSaveJob = null
        loadProjectJob?.cancel()
        _activeProjectState.value = ProjectLoadState.Loading

        if (toFlush != null && toFlush.id != projectId) {
            viewModelScope.launch(container.dispatchers.io) {
                runCatching { container.projectRepository.saveProject(toFlush) }
            }
        }

        loadProjectJob = viewModelScope.launch {
            try {
                if (toFlush != null && toFlush.id == projectId) {
                    runCatching { container.projectRepository.saveProject(toFlush) }
                }
                val loaded = withContext(container.dispatchers.io) {
                    container.projectRepository.loadProject(projectId)
                }
                if (loaded != null) {
                    resetEditorSession(loaded)
                    val recoveryDraft = runCatching {
                        container.projectRecoveryManager.hasNewerRecoveryDraft(
                            projectId = loaded.id,
                            committedUpdatedAtMs = loaded.updatedAt
                        )
                    }.getOrNull()
                    _pendingRecoveryDraft.value = recoveryDraft
                    _projectCheckpoints.value = runCatching {
                        container.projectRecoveryManager.listCheckpoints(loaded.id)
                    }.getOrDefault(emptyList())
                    refreshAssetsAndThumbnails(loaded)
                    scheduleAudioExtractionAndWaveforms(loaded.id)
                    enqueueProxyGenerationForProject(loaded.id)
                } else {
                    _activeProjectState.value = ProjectLoadState.Error("Project file could not be opened.")
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                container.logger.error("MainViewModel", "Failed to load project $projectId", t)
                _activeProjectState.value = ProjectLoadState.Error(
                    t.message?.takeIf { it.isNotBlank() } ?: "Project file could not be opened."
                )
            }
        }
    }

    fun restoreRecoveryDraft() {
        val draft = _pendingRecoveryDraft.value ?: return
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project
        if (current != null && current.id == draft.projectId) {
            commandStack.pushBeforeEdit(current, "Before Recovery Restore")
            syncUndoRedoFlags()
        }
        val migrated = container.projectRepository.migrateIfNeeded(draft.project)
        _pendingRecoveryDraft.value = null
        _activeProjectState.value = ProjectLoadState.Ready(migrated)
        pruneStaleTimelineSelection(migrated)
        refreshAssetsAndThumbnails(migrated)
        scheduleAudioExtractionAndWaveforms(migrated.id)
        persistProjectImmediately(migrated)
        showStudioNotification("Restored unsaved recovery draft.", StudioNotificationType.SUCCESS)
    }

    fun discardRecoveryDraft() {
        val draft = _pendingRecoveryDraft.value ?: return
        _pendingRecoveryDraft.value = null
        viewModelScope.launch {
            container.projectRecoveryManager.clearDraft(draft.projectId)
        }
        showStudioNotification("Discarded recovery draft.", StudioNotificationType.INFO)
    }

    internal fun resetEditorSession(project: EditorProject) {
        audioExtractionJob?.cancel()
        audioExtractionJob = null
        thumbnailRefreshJob?.cancel()
        thumbnailRefreshJob = null
        scrubWindowJob?.cancel()
        scrubWindowJob = null
        autoCheckpointJob?.cancel()
        autoCheckpointJob = null
        proxyGenerationJob?.cancel()
        proxyGenerationJob = null
        autoCheckpointEditCount = 0
        lastAutoCheckpointAtMs = 0L
        commandStack.clear()
        syncUndoRedoFlags()
        _pendingRecoveryDraft.value = null
        _projectCheckpoints.value = emptyList()
        _activeProjectState.value = ProjectLoadState.Ready(project)
        _selectedTrackId.value = null
        _selectedClipId.value = null
        _selectedMediaAssetIds.value = emptySet()
        _previewLibraryAssetId.value = null
        _audioExtractionErrors.value = emptyMap()
        _studioNotification.value = null
        _aiAnalysisState.value = AiAnalysisUiState.Idle
        _asrUiState.value = AsrUiState.Idle
        _translationUiState.value = TranslationUiState.Idle
        _voiceoverUiState.value = VoiceoverUiState.Idle
        activeCanvasAiJob?.cancel()
        activeCanvasAiJob = null
        _canvasAiOverlayState.value = com.kimo.features.studio.CanvasAiOverlayState()
        preFillerCutSnapshot = null
        _fillerRemovalUiState.value = com.kimo.features.studio.FillerRemovalUiState()
        _timelineTrimMode.value = com.kimo.core.model.TimelineTrimMode.NORMAL
        _isCompoundMultiSelectMode.value = false
        _multiSelectedClipIds.value = emptySet()
        _compoundEditPath.value = emptyList()
        _slipPreviewState.value = null
        _slidePreviewState.value = null
        slideDragBaselineRoot = null
        slideDragBaselineScoped = null
    }

    /**
     * Deloads heavy Studio Editor background jobs, cached thumbnail path maps, waveform arrays,
     * and undo history when leaving the Studio Editor so Camera & Dashboard stay fast and lean.
     */
    fun releaseStudioEditorCaches() {
        flushPendingProjectSave()
        audioExtractionJob?.cancel()
        audioExtractionJob = null
        thumbnailRefreshJob?.cancel()
        thumbnailRefreshJob = null
        scrubWindowJob?.cancel()
        scrubWindowJob = null
        autoCheckpointJob?.cancel()
        autoCheckpointJob = null
        proxyGenerationJob?.cancel()
        proxyGenerationJob = null
        autoCheckpointEditCount = 0
        lastAutoCheckpointAtMs = 0L
        commandStack.clear()
        syncUndoRedoFlags()
        _thumbnailsByAssetId.value = emptyMap()
        container.mediaImportEngine.evictThumbnailStripsExcept(emptySet())
        _waveformsByKey.value = emptyMap()
        _audioExtractionErrors.value = emptyMap()
        _copiedKeyframes.value = emptyList()
        _missingAssetIds.value = emptySet()
        _pendingRecoveryDraft.value = null
        _projectCheckpoints.value = emptyList()
        _selectedTrackId.value = null
        _selectedClipId.value = null
        _selectedMediaAssetIds.value = emptySet()
        _previewLibraryAssetId.value = null
        _aiAnalysisState.value = AiAnalysisUiState.Idle
        _asrUiState.value = AsrUiState.Idle
        _translationUiState.value = TranslationUiState.Idle
        _voiceoverUiState.value = VoiceoverUiState.Idle
        activeCanvasAiJob?.cancel()
        activeCanvasAiJob = null
        _canvasAiOverlayState.value = com.kimo.features.studio.CanvasAiOverlayState()
        preFillerCutSnapshot = null
        _fillerRemovalUiState.value = com.kimo.features.studio.FillerRemovalUiState()
        _timelineTrimMode.value = com.kimo.core.model.TimelineTrimMode.NORMAL
        _isCompoundMultiSelectMode.value = false
        _multiSelectedClipIds.value = emptySet()
        _compoundEditPath.value = emptyList()
        _slipPreviewState.value = null
        _slidePreviewState.value = null
        slideDragBaselineRoot = null
        slideDragBaselineScoped = null
        _activeProjectState.value = ProjectLoadState.Idle
    }

    internal fun currentRootProject(): EditorProject? =
        (_activeProjectState.value as? ProjectLoadState.Ready)?.project

    internal fun currentScopedProject(): EditorProject? {
        val root = currentRootProject() ?: return null
        return TimelineEngine.resolveScopedProjectForCompound(root, _compoundEditPath.value)
    }

    internal fun commitScopedMutation(
        rootBefore: EditorProject,
        updatedScoped: EditorProject,
        undoLabel: String? = null,
        continuousUndo: Boolean = false,
        immediateSave: Boolean = false,
        persistSave: Boolean = true
    ): EditorProject {
        val nextRoot = if (_compoundEditPath.value.isEmpty()) {
            updatedScoped
        } else {
            TimelineEngine.commitScopedTracksToCompound(
                rootProject = rootBefore,
                compoundPath = _compoundEditPath.value,
                editedScoped = updatedScoped
            )
        }
        if (nextRoot != rootBefore) {
            if (undoLabel != null) {
                if (continuousUndo) {
                    pushContinuousHistorySnapshot(rootBefore, undoLabel)
                } else {
                    commandStack.pushBeforeEdit(rootBefore, undoLabel)
                    syncUndoRedoFlags()
                }
            }
            _activeProjectState.value = ProjectLoadState.Ready(nextRoot)
            if (persistSave) {
                if (immediateSave) {
                    persistProjectImmediately(nextRoot)
                } else {
                    scheduleDebouncedProjectSave(nextRoot, actionLabel = undoLabel ?: "Edit")
                }
            }
        }
        return nextRoot
    }

    private fun sanitizeCompoundEditPath(project: EditorProject): List<String> {
        val valid = _compoundEditPath.value.takeWhile { id ->
            project.compoundClips.any { it.id == id }
        }
        if (valid != _compoundEditPath.value) {
            _compoundEditPath.value = valid
        }
        return valid
    }

    internal fun pruneStaleTimelineSelection(project: EditorProject) {
        val scopedProject = TimelineEngine.resolveScopedProjectForCompound(project, sanitizeCompoundEditPath(project))
        val currentTrackId = _selectedTrackId.value
        val currentClipId = _selectedClipId.value
        if (currentTrackId == null || currentClipId == null) {
            _selectedTrackId.value = null
            _selectedClipId.value = null
            return
        }
        val stillExists = scopedProject.tracks.any { t ->
            t.id == currentTrackId && t.clips.any { it.id == currentClipId }
        }
        if (!stillExists) {
            _selectedTrackId.value = null
            _selectedClipId.value = null
        }
    }

    internal fun syncUndoRedoFlags() {
        _canUndo.value = commandStack.canUndo
        _canRedo.value = commandStack.canRedo
        _editHistoryEntries.value = commandStack.historyEntries()
    }

    fun refreshGrantedFolders() {
        viewModelScope.launch {
            val folders = withContext(container.dispatchers.io) {
                container.mediaImportEngine.getPersistedStorageFolders()
            }
            _grantedFolders.value = folders
            if (_activeFolderTreeUri.value == null && folders.isNotEmpty()) {
                selectGrantedFolder(folders.first().treeUri)
            }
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
                // Process picked URIs sequentially on Dispatchers.IO to avoid multi-bitmap OOM or codec starvation
                val inspected = withContext(container.dispatchers.io) {
                    uris.mapNotNull { uri ->
                        ensureActive()
                        runCatching {
                            container.mediaImportEngine.inspectUriForStaging(uri)
                        }.getOrNull()
                    }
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
            } catch (err: Throwable) {
                if (err is CancellationException) throw err
                _uploadProcessingState.value = UploadProcessingState.Error(
                    err.localizedMessage ?: "Failed to inspect selected media."
                )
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
            val mirageInstalled = isSelectedVisionModelInstalled()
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
        val selectedAsrId = settings.value.selectedAsrModelId
        val shrutiInstalled = isSelectedAsrModelInstalled()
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
                    preferredModelId = selectedAsrId,
                    forceRefresh = false
                )
            }.getOrNull()
            if (subtitleResult != null && subtitleResult.cues.isNotEmpty()) {
                enriched = SubtitleFormatter.syncSubtitlesToProject(enriched, subtitleResult.cues)
            }
        }

        return enriched
    }

    /**
     * Creates an AI-directed project from a text prompt and an optional reference image/file.
     * Analyzes the optional reference (palette, luminance, warmth, contrast) and prompt keywords
     * to configure the project's AI direction, color look, and storyboard notes without blindly
     * dropping the reference file onto the video track.
     */
    fun createAiPromptProject(
        name: String,
        prompt: String,
        referenceUri: Uri?,
        referenceName: String?,
        creationMode: CreationMode,
        aspectRatio: AspectRatioPreset,
        resolution: ExportResolution,
        noiseCleanEnabled: Boolean,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            val currentSettings = settings.value
            val refAnalysis = withContext(Dispatchers.IO) {
                analyzeOptionalReference(referenceUri, referenceName)
            }
            val combinedNotes = buildString {
                if (prompt.isNotBlank()) append(prompt.trim())
                if (refAnalysis.summaryLine.isNotBlank()) {
                    if (isNotEmpty()) append("\n\n")
                    append(refAnalysis.summaryLine)
                }
            }
            val created = container.projectRepository.createProject(
                name = name.ifBlank { "AI Studio Edit" },
                notes = combinedNotes,
                creationMode = creationMode,
                aspectRatio = aspectRatio,
                resolution = resolution,
                noiseCleanEnabled = noiseCleanEnabled,
                noiseCleanPreset = currentSettings.defaultNoiseCleanPreset,
                presetId = refAnalysis.recommendedPresetId
            )

            // Store AI-analyzed look (from optional reference or prompt keywords) as a project preset
            val aiGrade = deriveAiColorGradeFromPromptAndRef(prompt, refAnalysis)
            var updated = if (aiGrade.enabled) {
                val aiPresetId = "ai_ref_${System.currentTimeMillis()}"
                val aiPreset = CustomColorPreset(
                    id = aiPresetId,
                    name = if (referenceName != null) "AI Ref: ${referenceName.take(18)}" else "AI Prompt Look",
                    category = "AI Direction",
                    description = refAnalysis.summaryLine.ifBlank { "AI look derived from prompt" },
                    grade = aiGrade
                )
                created.copy(
                    customColorPresets = created.customColorPresets + aiPreset,
                    appliedPresetId = aiPresetId,
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                created.copy(updatedAt = System.currentTimeMillis())
            }

            // Synthesize full playable AI-directed storyboard scenes directly from the prompt
            // so the user opens straight into an editable multi-scene timeline without needing any file upload!
            val synthesized = withContext(container.dispatchers.io) {
                synthesizeAiStoryboardScenes(
                    project = updated,
                    prompt = prompt.ifBlank { name.ifBlank { "AI Story" } },
                    refAnalysis = refAnalysis,
                    aiGrade = aiGrade
                )
            }
            updated = synthesized
            container.projectRepository.saveProject(updated)
            loadProject(updated.id)
            showStudioNotification(
                message = if (referenceUri != null) {
                    "AI generated ${updated.assets.size} styled scenes using reference '${referenceName ?: "file"}'."
                } else {
                    "AI generated ${updated.assets.size} storyboard scenes — edit, restyle, or export now."
                },
                type = StudioNotificationType.SUCCESS
            )
            onCreated(updated.id)
        }
    }

    /**
     * Synthesizes a multi-scene playable storyboard (1080p styled canvases + Ken Burns motion
     * + minimal editorial text + timed subtitle beats) directly from a creator prompt & optional
     * reference palette so Prompt Mode produces a complete editable video immediately.
     */
    private fun synthesizeAiStoryboardScenes(
        project: EditorProject,
        prompt: String,
        refAnalysis: ReferenceAnalysisResult,
        aiGrade: ColorGradeSpec
    ): EditorProject {
        val rawBeats = prompt
            .split(Regex("[\\n.!?।;]+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { listOf(prompt.trim().ifBlank { project.name }) }
        val scenes = when {
            rawBeats.size >= 3 -> rawBeats.take(5)
            rawBeats.size == 2 -> rawBeats + listOf("Closing CTA • ${project.name}")
            else -> {
                val base = rawBeats.first()
                val words = base.split(Regex("\\s+")).filter { it.isNotBlank() }
                if (words.size >= 9) {
                    words.chunked((words.size + 2) / 3).map { it.joinToString(" ") }
                } else {
                    listOf(base, "Visual Focus • ${project.name}", "Final Beat")
                }
            }
        }

        val (frameW, frameH) = when (project.aspectRatio) {
            AspectRatioPreset.PORTRAIT_9_16 -> 1080 to 1920
            AspectRatioPreset.SQUARE_1_1 -> 1080 to 1080
            AspectRatioPreset.SOCIAL_4_5 -> 1080 to 1350
            else -> 1920 to 1080
        }

        val lower = prompt.lowercase()
        val palettes: List<Pair<Int, Int>> = when {
            lower.contains("neon") || lower.contains("cyber") || lower.contains("night") -> listOf(
                0xFF0A0E2A.toInt() to 0xFF3A1C71.toInt(),
                0xFF091B2C.toInt() to 0xFF0077B6.toInt(),
                0xFF1A0826.toInt() to 0xFFD76D77.toInt()
            )
            lower.contains("warm") || lower.contains("sunset") || lower.contains("golden") || refAnalysis.warmthBias > 0.12f -> listOf(
                0xFF2B140C.toInt() to 0xFFD96B27.toInt(),
                0xFF3A1C14.toInt() to 0xFFF2A65A.toInt(),
                0xFF1F120E.toInt() to 0xFFC85A32.toInt()
            )
            lower.contains("noir") || lower.contains("minimal") || lower.contains("clean") -> listOf(
                0xFF0E1014.toInt() to 0xFF2B313C.toInt(),
                0xFF161920.toInt() to 0xFF3B4252.toInt(),
                0xFF0B0C10.toInt() to 0xFF232730.toInt()
            )
            lower.contains("nature") || lower.contains("travel") || lower.contains("ocean") || refAnalysis.warmthBias < -0.10f -> listOf(
                0xFF0B2535.toInt() to 0xFF1D6F8A.toInt(),
                0xFF0E2A24.toInt() to 0xFF2A9D8F.toInt(),
                0xFF10253B.toInt() to 0xFF457B9D.toInt()
            )
            else -> listOf(
                0xFF11131C.toInt() to 0xFF2C2654.toInt(),
                0xFF171324.toInt() to 0xFF4D2B6B.toInt(),
                0xFF101828.toInt() to 0xFF1D4E89.toInt()
            )
        }

        val outDir = File(container.appContext.filesDir, "ai_scenes/${project.id}").apply { mkdirs() }
        val sceneDurUs = 3_200_000L
        var result = project
        val subtitleCues = mutableListOf<SubtitleCue>()

        scenes.forEachIndexed { idx, beatText ->
            val (topColor, bottomColor) = palettes[idx % palettes.size]
            val outFile = File(outDir, "scene_${idx + 1}.png")
            runCatching {
                val bmp = android.graphics.Bitmap.createBitmap(frameW, frameH, android.graphics.Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(bmp)
                val gradPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    shader = android.graphics.LinearGradient(
                        0f, 0f, frameW * 0.85f, frameH.toFloat(),
                        intArrayOf(topColor, bottomColor, 0xFF090A0F.toInt()),
                        floatArrayOf(0f, 0.62f, 1f),
                        android.graphics.Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, frameW.toFloat(), frameH.toFloat(), gradPaint)

                // Soft atmospheric radial bokeh glow for cinematic depth
                val glowPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    val cx = frameW * (0.28f + (idx % 3) * 0.22f)
                    val cy = frameH * (0.30f + ((idx + 1) % 2) * 0.24f)
                    val radius = minOf(frameW, frameH) * 0.62f
                    shader = android.graphics.RadialGradient(
                        cx, cy, radius,
                        intArrayOf(0x44FFFFFF, 0x12FFFFFF, 0x00000000),
                        floatArrayOf(0f, 0.45f, 1f),
                        android.graphics.Shader.TileMode.CLAMP
                    )
                }
                canvas.drawCircle(
                    frameW * (0.28f + (idx % 3) * 0.22f),
                    frameH * (0.30f + ((idx + 1) % 2) * 0.24f),
                    minOf(frameW, frameH) * 0.62f,
                    glowPaint
                )

                // Subtle editorial grid hairline
                val linePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0x1EFFFFFF
                    strokeWidth = 2f
                }
                canvas.drawLine(frameW * 0.08f, frameH * 0.14f, frameW * 0.92f, frameH * 0.14f, linePaint)
                canvas.drawLine(frameW * 0.08f, frameH * 0.86f, frameW * 0.92f, frameH * 0.86f, linePaint)

                java.io.FileOutputStream(outFile).use { fos ->
                    bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 92, fos)
                }
                bmp.recycle()
            }

            if (outFile.exists() && outFile.length() > 0L) {
                val assetId = "ai_scene_${idx + 1}_${UUID.randomUUID().toString().take(6)}"
                val asset = MediaAsset(
                    id = assetId,
                    uri = Uri.fromFile(outFile).toString(),
                    localPath = outFile.absolutePath,
                    displayName = "AI Scene ${idx + 1}",
                    mediaType = MediaType.IMAGE,
                    durationUs = sceneDurUs,
                    width = frameW,
                    height = frameH
                )
                val startUs = idx * sceneDurUs
                val clip = EditorClip(
                    id = "clip_ai_${idx + 1}_${UUID.randomUUID().toString().take(6)}",
                    assetId = assetId,
                    label = "Scene ${idx + 1}",
                    timelineStartUs = startUs,
                    sourceStartUs = 0L,
                    sourceEndUs = sceneDurUs,
                    colorGrade = if (aiGrade.enabled) aiGrade else ColorGradeSpec(),
                    keyframes = listOf(
                        Keyframe(
                            id = "kf_scale_s_$idx",
                            timeOffsetUs = 0L,
                            property = KeyframeProperty.SCALE,
                            value = 1.0f,
                            easing = EasingSpec(type = EasingType.EASE_IN_OUT)
                        ),
                        Keyframe(
                            id = "kf_scale_e_$idx",
                            timeOffsetUs = sceneDurUs,
                            property = KeyframeProperty.SCALE,
                            value = 1.12f,
                            easing = EasingSpec(type = EasingType.EASE_OUT)
                        ),
                        Keyframe(
                            id = "kf_tx_s_$idx",
                            timeOffsetUs = 0L,
                            property = KeyframeProperty.TRANSLATE_X,
                            value = if (idx % 2 == 0) -0.02f else 0.02f,
                            easing = EasingSpec(type = EasingType.EASE_IN_OUT)
                        ),
                        Keyframe(
                            id = "kf_tx_e_$idx",
                            timeOffsetUs = sceneDurUs,
                            property = KeyframeProperty.TRANSLATE_X,
                            value = if (idx % 2 == 0) 0.02f else -0.02f,
                            easing = EasingSpec(type = EasingType.EASE_OUT)
                        )
                    )
                )
                val videoTrack = result.tracks.firstOrNull { it.type == TrackType.VIDEO }
                val updatedTracks = if (videoTrack != null) {
                    result.tracks.map { tr ->
                        if (tr.id == videoTrack.id) tr.copy(clips = (tr.clips + clip).sortedBy { it.timelineStartUs }) else tr
                    }
                } else {
                    result.tracks + EditorTrack(
                        id = "track_video_main",
                        name = "Video",
                        type = TrackType.VIDEO,
                        clips = listOf(clip)
                    )
                }
                result = result.copy(
                    assets = result.assets + asset,
                    tracks = updatedTracks
                )

                // Add minimal 2027 borderless editorial title overlay on Text track
                val shortHeadline = beatText.take(44)
                result = TimelineEngine.addTextOverlayClip(
                    project = result,
                    text = shortHeadline,
                    startUs = startUs + 120_000L,
                    durationUs = (sceneDurUs - 240_000L).coerceAtLeast(1_200_000L),
                    style = TextOverlayStyleSpec(
                        fontSizeSp = if (idx == 0) 30f else 24f,
                        bold = true,
                        textColorHex = 0xFFFFFFFFL,
                        backgroundColorHex = 0x00000000L,
                        backgroundAlpha = 0f,
                        outlineEnabled = false,
                        shadowEnabled = true,
                        shadowColorHex = 0xAA000000L,
                        shadowBlurRadius = 10f,
                        letterSpacingSp = 0.35f,
                        motion = TextOverlayMotion.SLIDE_UP
                    )
                ).first

                subtitleCues += SubtitleCue(
                    id = "ai_sub_${idx + 1}_${UUID.randomUUID().toString().take(6)}",
                    startUs = startUs + 150_000L,
                    endUs = startUs + sceneDurUs - 150_000L,
                    originalText = beatText,
                    sourceLanguage = "en"
                )
            }
        }

        if (subtitleCues.isNotEmpty()) {
            result = SubtitleFormatter.syncSubtitlesToProject(result, subtitleCues)
        }
        return result.copy(
            durationUs = TimelineEngine.computeProjectDurationUs(result),
            updatedAt = System.currentTimeMillis()
        )
    }

    private data class ReferenceAnalysisResult(
        val summaryLine: String = "",
        val recommendedPresetId: String? = null,
        val warmthBias: Float = 0f,
        val contrastBias: Float = 0f,
        val saturationBias: Float = 0f,
        val exposureBias: Float = 0f
    )

    private fun analyzeOptionalReference(uri: Uri?, displayName: String?): ReferenceAnalysisResult {
        if (uri == null) return ReferenceAnalysisResult()
        val label = displayName ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Reference"
        return runCatching {
            val resolver = container.appContext.contentResolver
            val mime = resolver.getType(uri).orEmpty()
            if (mime.startsWith("image/")) {
                val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 }
                val bmp: android.graphics.Bitmap? = resolver.openInputStream(uri)?.use { stream ->
                    android.graphics.BitmapFactory.decodeStream(stream, null, opts)
                }
                if (bmp != null) {
                    var sumR = 0L
                    var sumG = 0L
                    var sumB = 0L
                    var sumLumaSq = 0.0
                    var sumLuma = 0.0
                    var count = 0
                    val stepX = (bmp.width / 24).coerceAtLeast(1)
                    val stepY = (bmp.height / 24).coerceAtLeast(1)
                    for (y in 0 until bmp.height step stepY) {
                        for (x in 0 until bmp.width step stepX) {
                            val px = bmp.getPixel(x, y)
                            val r = (px shr 16) and 0xFF
                            val g = (px shr 8) and 0xFF
                            val b = px and 0xFF
                            sumR += r
                            sumG += g
                            sumB += b
                            val l = (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255.0
                            sumLuma += l
                            sumLumaSq += l * l
                            count++
                        }
                    }
                    bmp.recycle()
                    if (count > 0) {
                        val avgR = (sumR / count) / 255f
                        val avgG = (sumG / count) / 255f
                        val avgB = (sumB / count) / 255f
                        val meanL = (sumLuma / count).toFloat()
                        val stdL = kotlin.math.sqrt(((sumLumaSq / count) - meanL * meanL).coerceAtLeast(0.0)).toFloat()
                        val warmth = ((avgR - avgB) * 0.9f).coerceIn(-0.45f, 0.45f)
                        val maxC = maxOf(avgR, avgG, avgB)
                        val minC = minOf(avgR, avgG, avgB)
                        val sat = ((maxC - minC) * 1.1f - 0.15f).coerceIn(-0.4f, 0.35f)
                        val contrast = ((stdL - 0.20f) * 1.2f).coerceIn(-0.15f, 0.28f)
                        val exposure = ((meanL - 0.48f) * 0.45f).coerceIn(-0.35f, 0.35f)
                        val toneLabel = when {
                            warmth > 0.12f -> "warm golden palette"
                            warmth < -0.10f -> "cool cinematic palette"
                            else -> "balanced neutral palette"
                        }
                        val presetId = when {
                            warmth > 0.14f -> "warm_golden_hour"
                            warmth < -0.12f -> "cool_nordic"
                            contrast > 0.14f -> "cinematic_teal_amber"
                            else -> "doc_true_neutral"
                        }
                        return@runCatching ReferenceAnalysisResult(
                            summaryLine = "[AI Reference: $label — $toneLabel, contrast ${String.format(java.util.Locale.US, "%+.0f%%", contrast * 100)}]",
                            recommendedPresetId = presetId,
                            warmthBias = warmth,
                            contrastBias = contrast,
                            saturationBias = sat,
                            exposureBias = exposure
                        )
                    }
                }
            }
            ReferenceAnalysisResult(
                summaryLine = "[AI Reference File: $label (${mime.ifBlank { "attachment" }}) — used for creative direction]"
            )
        }.getOrElse {
            ReferenceAnalysisResult(summaryLine = "[AI Reference: $label]")
        }
    }

    private fun deriveAiColorGradeFromPromptAndRef(
        prompt: String,
        ref: ReferenceAnalysisResult
    ): ColorGradeSpec {
        val lower = prompt.lowercase()
        val basePreset = when {
            lower.contains("noir") || lower.contains("black and white") || lower.contains("b&w") ->
                ColorGradingEngine.builtInPresets.firstOrNull { it.id == "bw_silver_gelatin" }?.grade
            lower.contains("vintage") || lower.contains("retro") || lower.contains("film") ->
                ColorGradingEngine.builtInPresets.firstOrNull { it.id == "film_kodak_gold" }?.grade
            lower.contains("warm") || lower.contains("golden") || lower.contains("sunset") ->
                ColorGradingEngine.builtInPresets.firstOrNull { it.id == "warm_golden_hour" }?.grade
            lower.contains("moody") || lower.contains("dark") || lower.contains("dramatic") ->
                ColorGradingEngine.builtInPresets.firstOrNull { it.id == "moody_obsidian" }?.grade
            lower.contains("neon") || lower.contains("cyber") || lower.contains("night") ->
                ColorGradingEngine.builtInPresets.firstOrNull { it.id == "night_neon_tokyo" }?.grade
            ref.recommendedPresetId != null ->
                ColorGradingEngine.builtInPresets.firstOrNull { it.id == ref.recommendedPresetId }?.grade
            else -> null
        }
        val base = basePreset ?: ColorGradeSpec()
        val hasRefAdjust = kotlin.math.abs(ref.warmthBias) > 0.01f ||
            kotlin.math.abs(ref.contrastBias) > 0.01f ||
            kotlin.math.abs(ref.saturationBias) > 0.01f
        return if (basePreset != null || hasRefAdjust) {
            base.copy(
                enabled = true,
                temperature = (base.temperature + ref.warmthBias * 0.5f).coerceIn(-1f, 1f),
                contrast = (base.contrast + ref.contrastBias * 0.45f).coerceIn(-0.5f, 0.8f),
                saturation = (base.saturation + ref.saturationBias * 0.45f).coerceIn(-1f, 1f),
                exposure = (base.exposure + ref.exposureBias * 0.35f).coerceIn(-1.5f, 1.5f)
            )
        } else {
            ColorGradeSpec()
        }
    }

    fun createProjectFromStagedMedia(
        name: String,
        notes: String,
        creationMode: CreationMode,
        aspectRatio: AspectRatioPreset,
        resolution: ExportResolution,
        autoEditMode: Boolean,
        presetId: String? = null,
        depthTypography: com.kimo.core.model.DepthTypographySpec? = null,
        bypassModelPrompt: Boolean = false,
        onCreated: (String) -> Unit
    ) {
        val items = _stagedMedia.value
        if (items.isEmpty()) return
        if (autoEditMode &&
            !bypassModelPrompt &&
            notes.isBlank() &&
            items.any { it.mediaType != MediaType.IMAGE } &&
            !isSelectedAsrModelInstalled()
        ) {
            _onDemandModelPrompt.value = OnDemandModelPrompt(
                title = "Speech Models",
                description = "Choose & download any offline speech model (no default pre-selected).",
                requiredModels = resolveAsrModelsForLanguage(_asrLanguage.value),
                selectedModelId = settings.value.selectedAsrModelId,
                onSelectModel = ::setSelectedAsrModelId,
                continueLabel = "Continue",
                allowContinueWithoutModel = true,
                skipActionLabel = "Skip Captions",
                onContinue = {
                    createProjectFromStagedMedia(
                        name = name,
                        notes = notes,
                        creationMode = creationMode,
                        aspectRatio = aspectRatio,
                        resolution = resolution,
                        autoEditMode = true,
                        presetId = presetId,
                        depthTypography = depthTypography,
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
                        depthTypography = depthTypography,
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

                // Hydrate full MotionTemplatePreset recipe (custom saved template or built-in preset)
                val customSaved = presetId?.let { pid -> container.customTemplateRepository.findByPresetId(pid) }
                val matchedTemplatePreset = customSaved?.preset
                    ?: presetId?.let { pid -> templatePresets.firstOrNull { it.id == pid } }
                if (matchedTemplatePreset != null) {
                    updated = MotionPresetEngine.hydrateTemplateProject(updated, matchedTemplatePreset)
                }
                if (customSaved != null) {
                    val savedGrade = customSaved.colorGrade
                    updated = updated.copy(
                        subtitleStyle = customSaved.subtitleStyle ?: updated.subtitleStyle,
                        tracks = if (savedGrade != null && savedGrade.enabled) {
                            updated.tracks.map { track ->
                                if (track.type.isVisualTrack) {
                                    track.copy(clips = track.clips.map { clip -> clip.copy(colorGrade = savedGrade) })
                                } else track
                            }
                        } else updated.tracks
                    )
                }
                val resolvedDepthTypography = depthTypography
                    ?: customSaved?.depthTypography?.takeIf { it.enabled }
                if (resolvedDepthTypography != null) {
                    updated = updated.copy(depthTypography = resolvedDepthTypography)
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
                scheduleAudioExtractionAndWaveforms(updated.id)
                enqueueProxyGenerationForProject(updated.id)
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
            } catch (err: Throwable) {
                if (err is CancellationException) throw err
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
            !isSelectedAsrModelInstalled()
        ) {
            _onDemandModelPrompt.value = OnDemandModelPrompt(
                title = "Speech Models",
                description = "Choose & download any offline speech model (no default pre-selected).",
                requiredModels = resolveAsrModelsForLanguage(_asrLanguage.value),
                selectedModelId = settings.value.selectedAsrModelId,
                onSelectModel = ::setSelectedAsrModelId,
                continueLabel = "Continue",
                allowContinueWithoutModel = true,
                skipActionLabel = "Skip Captions",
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
                pruneStaleTimelineSelection(updated)
                container.projectRepository.saveProject(updated)
                _stagedMedia.value = emptyList()
                currentProgress = 1.0f
                ticker.cancel()
                _isImportingMedia.value = false
                _uploadProcessingState.value = UploadProcessingState.Idle
                refreshAssetsAndThumbnails(updated)
                scheduleAudioExtractionAndWaveforms(updated.id)
                enqueueProxyGenerationForProject(updated.id)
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
            } catch (err: Throwable) {
                if (err is CancellationException) throw err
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

    internal fun refreshAssetsAndThumbnails(
        project: EditorProject,
        playheadUs: Long = studioPlayheadUs
    ) {
        thumbnailRefreshJob?.cancel()
        thumbnailRefreshJob = viewModelScope.launch(container.dispatchers.io) {
            runCatching {
                _missingAssetIds.value = container.mediaImportEngine.checkMissingAssets(project.assets)
                // Brief yield so ExoPlayer acquires primary hardware video decoder first without contention
                delay(220L)
                val rankedAssets = container.mediaImportEngine.rankAssetsAroundPlayhead(
                    project = project,
                    playheadUs = playheadUs
                )
                val windowAssets = rankedAssets.take(MAX_SCRUB_CACHE_WINDOW)
                val keepIds = windowAssets.map { it.id }.toSet()
                if (_thumbnailsByAssetId.value.size > MAX_SCRUB_CACHE_WINDOW) {
                    _thumbnailsByAssetId.update { current ->
                        current.filterKeys { it in keepIds }
                    }
                    container.mediaImportEngine.evictThumbnailStripsExcept(keepIds)
                }
                for (asset in windowAssets) {
                    ensureActive()
                    if (_thumbnailsByAssetId.value[asset.id].isNullOrEmpty()) {
                        val paths = runCatching {
                            container.mediaImportEngine.generateThumbnailStrip(asset)
                        }.getOrDefault(emptyList())
                        if (paths.isNotEmpty()) {
                            _thumbnailsByAssetId.update { current ->
                                (current + (asset.id to paths)).filterKeys { it in keepIds }
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Loads cached audio waveforms safely on Dispatchers.IO without automatically extracting
     * audio from video clips (prevents MediaCodec/ExoPlayer contention crashes on upload & reopen).
     * Users can extract audio from any video clip on demand via [extractAudioForSelectedVideoClip].
     */
    internal fun scheduleAudioExtractionAndWaveforms(projectId: String) {
        audioExtractionJob?.cancel()
        audioExtractionJob = viewModelScope.launch(container.dispatchers.io) {
            val initialProject = (_activeProjectState.value as? ProjectLoadState.Ready)
                ?.project
                ?.takeIf { it.id == projectId }
                ?: return@launch

            val assetMap = initialProject.assets.associateBy { it.id }

            // Load cached waveforms (or compute lightweight waveform peaks) ONLY for dedicated audio tracks
            initialProject.tracks
                .filter { it.type.isAudioTrack }
                .flatMap { it.clips }
                .forEach { clip ->
                    ensureActive()
                    val asset = assetMap[clip.assetId] ?: return@forEach
                    val existingKey = clip.waveformCacheKey ?: "wf_${asset.id}"
                    if (_waveformsByKey.value[existingKey].isNullOrEmpty()) {
                        val cached = runCatching {
                            AudioExtractionManager.loadCachedWaveform(container.appContext, existingKey)
                        }.getOrDefault(emptyList())
                        val resolved = if (cached.isNotEmpty()) {
                            existingKey to cached
                        } else {
                            runCatching {
                                AudioExtractionManager.ensureWaveformForAsset(container.appContext, asset)
                            }.getOrNull()
                        }
                        if (resolved != null && resolved.second.isNotEmpty()) {
                            _waveformsByKey.update { cur -> cur + (resolved.first to resolved.second) }
                        }
                    }
                }
        }
    }

    /**
     * Dedicated on-demand "Extract Audio" action triggered explicitly by the user from the Editor dock.
     * Extracts the selected video clip's audio stream onto an editable Audio track cleanly on Dispatchers.IO.
     */
    fun extractAudioForSelectedVideoClip() {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val selectedTrack = current.tracks.firstOrNull { it.id == _selectedTrackId.value }
        val selectedClip = selectedTrack?.clips?.firstOrNull { it.id == _selectedClipId.value }
            ?: current.tracks.firstOrNull { it.type == TrackType.VIDEO }?.clips?.firstOrNull()
        val trackId = selectedTrack?.takeIf { it.type == TrackType.VIDEO }?.id
            ?: current.tracks.firstOrNull { it.type == TrackType.VIDEO }?.id
        if (trackId == null || selectedClip == null) {
            showStudioNotification("Select a video clip first to extract audio.", StudioNotificationType.WARNING)
            return
        }
        if (selectedClip.linkedAudioClipId != null) {
            showStudioNotification("Audio is already extracted for this video clip.", StudioNotificationType.INFO)
            return
        }
        val asset = current.assets.firstOrNull { it.id == selectedClip.assetId }
        if (asset == null || asset.mediaType != MediaType.VIDEO) {
            showStudioNotification("Extract Audio works on video clips.", StudioNotificationType.WARNING)
            return
        }

        showStudioNotification("Extracting audio track…", StudioNotificationType.INFO)
        viewModelScope.launch {
            val outcome = withContext(container.dispatchers.io) {
                runCatching {
                    AudioExtractionManager.extractLinkedAudioForVideo(container.appContext, asset)
                }.getOrElse { err ->
                    AudioExtractionOutcome.Failed(err.localizedMessage ?: "Audio extraction failed")
                }
            }
            when (outcome) {
                is AudioExtractionOutcome.Extracted -> {
                    if (outcome.peaks.isNotEmpty()) {
                        _waveformsByKey.update { cur ->
                            cur + (outcome.waveformCacheKey to outcome.peaks) + ("wf_${outcome.audioAsset.id}" to outcome.peaks)
                        }
                    }
                    val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return@launch
                    val linked = TimelineEngine.linkVideoClipToExtractedAudio(
                        project = latest,
                        videoTrackId = trackId,
                        videoClipId = selectedClip.id,
                        extractedAudioAsset = outcome.audioAsset,
                        waveformCacheKey = outcome.waveformCacheKey
                    )
                    if (linked != latest) {
                        commandStack.pushBeforeEdit(latest)
                        syncUndoRedoFlags()
                        _activeProjectState.value = ProjectLoadState.Ready(linked)
                        container.projectRepository.saveProject(linked)
                    }
                    showStudioNotification("Audio extracted to Audio track.", StudioNotificationType.SUCCESS)
                }
                AudioExtractionOutcome.NoAudioStream -> {
                    showStudioNotification("This video clip has no audio stream.", StudioNotificationType.WARNING)
                }
                is AudioExtractionOutcome.Failed -> {
                    _audioExtractionErrors.update { it + (selectedClip.id to outcome.message) }
                    showStudioNotification(outcome.message, StudioNotificationType.WARNING)
                }
            }
        }
    }

    fun detachSelectedClipAudio(): Boolean {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return false
        val trackId = _selectedTrackId.value ?: return false
        val clipId = _selectedClipId.value ?: return false
        val track = current.tracks.firstOrNull { it.id == trackId } ?: return false
        if (track.locked) {
            showStudioNotification("${track.name} is locked.", StudioNotificationType.WARNING)
            return false
        }
        val updated = TimelineEngine.detachLinkedAudio(current, trackId, clipId)
        if (updated == current) return false
        commandStack.pushBeforeEdit(current)
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        viewModelScope.launch { container.projectRepository.saveProject(updated) }
        showStudioNotification("Audio unlinked from video clip.", StudioNotificationType.INFO)
        return true
    }

    fun relinkOrDetachSelectedClipAudio(): Boolean {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return false
        val trackId = _selectedTrackId.value ?: return false
        val clipId = _selectedClipId.value ?: return false
        val track = current.tracks.firstOrNull { it.id == trackId } ?: return false
        val clip = track.clips.firstOrNull { it.id == clipId } ?: return false
        if (track.locked) {
            showStudioNotification("${track.name} is locked.", StudioNotificationType.WARNING)
            return false
        }

        if ((!clip.audioDetached && clip.linkedAudioClipId != null) || clip.sourceVideoClipId != null) {
            return detachSelectedClipAudio()
        }

        // Try relinking a detached video clip with a matching extracted audio clip
        if (track.type == TrackType.VIDEO) {
            val expectedAudioAssetId = "aud_${clip.assetId}"
            val matchingAudioClip = current.tracks
                .filter { it.type == TrackType.AUDIO }
                .flatMap { it.clips }
                .firstOrNull { it.assetId == expectedAudioAssetId && it.sourceVideoClipId == null }
            if (matchingAudioClip != null) {
                val updated = TimelineEngine.relinkVideoAndAudio(current, clip.id, matchingAudioClip.id)
                if (updated != current) {
                    commandStack.pushBeforeEdit(current)
                    syncUndoRedoFlags()
                    _activeProjectState.value = ProjectLoadState.Ready(updated)
                    viewModelScope.launch { container.projectRepository.saveProject(updated) }
                    showStudioNotification("Linked audio re-attached to video.", StudioNotificationType.SUCCESS)
                    return true
                }
            } else if (clip.audioDetached) {
                val updated = current.copy(
                    tracks = current.tracks.map { t ->
                        if (t.id != trackId) t
                        else t.copy(clips = t.clips.map { c -> if (c.id == clipId) c.copy(audioDetached = false) else c })
                    }
                )
                commandStack.pushBeforeEdit(current)
                syncUndoRedoFlags()
                _activeProjectState.value = ProjectLoadState.Ready(updated)
                viewModelScope.launch { container.projectRepository.saveProject(updated) }
                scheduleAudioExtractionAndWaveforms(updated.id)
                return true
            }
        }
        return false
    }

    // --- M3 Multi-Track Timeline Editing & Undo/Redo ---

    fun selectClip(trackId: String?, clipId: String?) {
        val changed = _selectedClipId.value != clipId || _selectedTrackId.value != trackId
        _selectedTrackId.value = trackId
        _selectedClipId.value = clipId
        if (changed) {
            _keyframeEditModeActive.value = false
        }
    }

    // --- Phase 2: Explicit Project Media Library & Selection Actions ---

    fun toggleMediaAssetSelection(assetId: String) {
        _selectedMediaAssetIds.update { current ->
            if (assetId in current) current - assetId else current + assetId
        }
    }

    fun selectSingleMediaAsset(assetId: String) {
        _selectedMediaAssetIds.value = setOf(assetId)
    }

    fun deselectMediaAsset(assetId: String) {
        _selectedMediaAssetIds.update { it - assetId }
    }

    fun selectAllMediaAssets() {
        val assets = (_activeProjectState.value as? ProjectLoadState.Ready)?.project?.assets.orEmpty()
        _selectedMediaAssetIds.value = assets.map { it.id }.toSet()
    }

    fun clearMediaAssetSelection() {
        _selectedMediaAssetIds.value = emptySet()
    }

    fun previewLibraryAsset(assetId: String?) {
        _previewLibraryAssetId.value = assetId
    }

    fun importPickedUrisToProjectLibrary(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        viewModelScope.launch {
            _isImportingMedia.value = true
            try {
                // Bounded sequential materialization on Dispatchers.IO avoids OOM spikes on bulk imports
                val imported = withContext(container.dispatchers.io) {
                    uris.mapNotNull { uri ->
                        ensureActive()
                        runCatching {
                            val staged = container.mediaImportEngine.inspectUriForStaging(uri)
                                ?: return@runCatching null
                            container.mediaImportEngine.materializeAsset(staged)
                        }.getOrNull()
                    }
                }
                if (imported.isEmpty()) {
                    showStudioNotification(
                        "Unable to import the chosen media files.",
                        StudioNotificationType.WARNING
                    )
                    return@launch
                }
                val mergedAssets = (current.assets + imported).distinctBy { it.id }
                val updated = current.copy(assets = mergedAssets)
                commandStack.pushBeforeEdit(current)
                syncUndoRedoFlags()
                _activeProjectState.value = ProjectLoadState.Ready(updated)
                // Importing media must NOT activate it as editing or library selection.
                pruneStaleTimelineSelection(updated)
                container.projectRepository.saveProject(updated)
                refreshAssetsAndThumbnails(updated)
                enqueueProxyGenerationForProject(updated.id)
                showStudioNotification(
                    "Added ${imported.size} file(s) to Project Media. Select items to preview or add to timeline.",
                    StudioNotificationType.SUCCESS
                )
            } catch (err: Throwable) {
                if (err is CancellationException) throw err
                showStudioNotification(
                    err.localizedMessage ?: "Failed to import selected media.",
                    StudioNotificationType.WARNING
                )
            } finally {
                _isImportingMedia.value = false
            }
        }
    }

    fun addSelectedLibraryAssetsToTimeline(
        assetIds: Set<String> = _selectedMediaAssetIds.value,
        stackAsNewLayer: Boolean = false,
        targetTrackId: String? = null,
        insertAtUs: Long? = null
    ): Boolean {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return false
        val chosenAssets = current.assets.filter { it.id in assetIds }
        if (chosenAssets.isEmpty()) return false
        val currentSettings = settings.value
        val updated = MediaImportEngine.applyImportedAssetsToProject(
            project = current,
            newAssets = chosenAssets,
            autoEditMode = false,
            noiseCleanPreset = currentSettings.defaultNoiseCleanPreset,
            targetTrackId = targetTrackId,
            stackAsNewLayer = stackAsNewLayer,
            insertAtUs = insertAtUs
        )
        commandStack.pushBeforeEdit(current)
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        // Explicit selection: adding media to timeline does not steal user's active clip selection.
        pruneStaleTimelineSelection(updated)
        viewModelScope.launch { container.projectRepository.saveProject(updated) }
        scheduleAudioExtractionAndWaveforms(updated.id)
        showStudioNotification(
            message = if (stackAsNewLayer) {
                "Stacked ${chosenAssets.size} media item(s) onto timeline."
            } else {
                "Added ${chosenAssets.size} media item(s) to timeline."
            },
            type = StudioNotificationType.SUCCESS
        )
        return true
    }

    fun importLocalFileToProjectAndTimeline(
        file: java.io.File,
        displayName: String,
        stackAsOverlay: Boolean,
        playheadUs: Long
    ) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        viewModelScope.launch {
            _isImportingMedia.value = true
            try {
                val importedAsset = withContext(container.dispatchers.io) {
                    val uri = Uri.fromFile(file)
                    val staged = container.mediaImportEngine.inspectUriForStaging(uri)
                        ?: return@withContext null
                    container.mediaImportEngine.materializeAsset(staged)?.copy(displayName = displayName)
                }
                if (importedAsset == null) {
                    showStudioNotification("Could not import downloaded B-Roll clip.", StudioNotificationType.WARNING)
                    return@launch
                }
                val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: current
                val withAsset = latest.copy(assets = (latest.assets + importedAsset).distinctBy { it.id })
                val updated = MediaImportEngine.applyImportedAssetsToProject(
                    project = withAsset,
                    newAssets = listOf(importedAsset),
                    autoEditMode = false,
                    noiseCleanPreset = settings.value.defaultNoiseCleanPreset,
                    targetTrackId = null,
                    stackAsNewLayer = stackAsOverlay,
                    insertAtUs = if (stackAsOverlay) playheadUs else null
                )
                commandStack.pushBeforeEdit(latest)
                syncUndoRedoFlags()
                _activeProjectState.value = ProjectLoadState.Ready(updated)
                pruneStaleTimelineSelection(updated)
                container.projectRepository.saveProject(updated)
                refreshAssetsAndThumbnails(updated)
                scheduleAudioExtractionAndWaveforms(updated.id)
                enqueueProxyGenerationForProject(updated.id)
                showStudioNotification(
                    message = if (stackAsOverlay) "Stacked B-Roll \"$displayName\" onto timeline." else "Added B-Roll \"$displayName\" to timeline.",
                    type = StudioNotificationType.SUCCESS
                )
            } catch (err: Throwable) {
                if (err is CancellationException) throw err
                showStudioNotification(err.localizedMessage ?: "Failed to add Stock B-Roll.", StudioNotificationType.WARNING)
            } finally {
                _isImportingMedia.value = false
            }
        }
    }

    fun replaceSelectedTimelineClipWithLibraryAsset(
        assetId: String,
        targetTrackId: String? = _selectedTrackId.value,
        targetClipId: String? = _selectedClipId.value
    ): Boolean {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return false
        val trackId = targetTrackId ?: return false
        val clipId = targetClipId ?: return false
        val replacement = current.assets.firstOrNull { it.id == assetId } ?: return false
        val track = current.tracks.firstOrNull { it.id == trackId } ?: return false
        if (track.locked) {
            showStudioNotification("${track.name} is locked.", StudioNotificationType.WARNING)
            return false
        }
        val updated = TimelineEngine.replaceClipAsset(current, trackId, clipId, replacement)
        if (updated == current) return false
        commandStack.pushBeforeEdit(current)
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        viewModelScope.launch { container.projectRepository.saveProject(updated) }
        scheduleAudioExtractionAndWaveforms(updated.id)
        showStudioNotification("Replaced clip with ${replacement.displayName}.", StudioNotificationType.SUCCESS)
        return true
    }

    fun removeLibraryAssets(
        assetIds: Set<String> = _selectedMediaAssetIds.value,
        removeLinkedTimelineClips: Boolean = false
    ): Boolean {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return false
        if (assetIds.isEmpty()) return false
        val updated = TimelineEngine.removeAssetsFromLibrary(
            project = current,
            assetIds = assetIds,
            alsoRemoveTimelineClips = removeLinkedTimelineClips
        )
        if (updated == current) {
            showStudioNotification(
                "Selected media is currently used on the timeline. Remove timeline clips first or confirm removal.",
                StudioNotificationType.WARNING
            )
            return false
        }
        commandStack.pushBeforeEdit(current)
        syncUndoRedoFlags()
        val remainingIds = updated.assets.map { it.id }.toSet()
        _selectedMediaAssetIds.update { it.intersect(remainingIds) }
        if (_previewLibraryAssetId.value !in remainingIds) {
            _previewLibraryAssetId.value = null
        }
        pruneStaleTimelineSelection(updated)
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        viewModelScope.launch { container.projectRepository.saveProject(updated) }
        showStudioNotification("Removed unused media from library.", StudioNotificationType.INFO)
        return true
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
        sanitizeCompoundEditPath(restored)
        _activeProjectState.value = ProjectLoadState.Ready(restored)
        pruneStaleTimelineSelection(restored)
        persistProjectImmediately(restored)
        showStudioNotification("Undid last edit.", StudioNotificationType.INFO)
    }

    fun redo() {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val restored = commandStack.redo(current) ?: return
        syncUndoRedoFlags()
        sanitizeCompoundEditPath(restored)
        _activeProjectState.value = ProjectLoadState.Ready(restored)
        pruneStaleTimelineSelection(restored)
        persistProjectImmediately(restored)
        showStudioNotification("Redid edit.", StudioNotificationType.INFO)
    }

    fun restoreHistoryEntry(index: Int) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val restored = commandStack.jumpToHistoryIndex(index, current) ?: return
        syncUndoRedoFlags()
        sanitizeCompoundEditPath(restored)
        _activeProjectState.value = ProjectLoadState.Ready(restored)
        pruneStaleTimelineSelection(restored)
        persistProjectImmediately(restored)
        showStudioNotification("Restored edit checkpoint #${index + 1}.", StudioNotificationType.INFO)
    }

    fun moveClip(
        trackId: String,
        clipId: String,
        newTimelineStartUs: Long,
        playheadUs: Long,
        recordHistory: Boolean = true
    ): Boolean {
        val rootBefore = currentRootProject() ?: return false
        val current = currentScopedProject() ?: return false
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
            commitScopedMutation(
                rootBefore = rootBefore,
                updatedScoped = updated,
                undoLabel = if (recordHistory) "Move Clip" else null,
                immediateSave = true
            )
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
    ): Boolean = moveClipAcrossTracksInternal(
        sourceTrackId = sourceTrackId,
        clipId = clipId,
        targetTrackId = targetTrackId,
        newTimelineStartUs = newTimelineStartUs,
        createNewStackAbove = createNewStackAbove,
        playheadUs = playheadUs,
        applyEngineSnap = true
    )

    fun moveClipAcrossTracksPreSnapped(
        sourceTrackId: String,
        clipId: String,
        targetTrackId: String,
        newTimelineStartUs: Long,
        createNewStackAbove: Boolean,
        playheadUs: Long
    ): Boolean = moveClipAcrossTracksInternal(
        sourceTrackId = sourceTrackId,
        clipId = clipId,
        targetTrackId = targetTrackId,
        newTimelineStartUs = newTimelineStartUs,
        createNewStackAbove = createNewStackAbove,
        playheadUs = playheadUs,
        applyEngineSnap = false
    )

    private fun moveClipAcrossTracksInternal(
        sourceTrackId: String,
        clipId: String,
        targetTrackId: String,
        newTimelineStartUs: Long,
        createNewStackAbove: Boolean,
        playheadUs: Long,
        applyEngineSnap: Boolean
    ): Boolean {
        val rootBefore = currentRootProject() ?: return false
        val current = currentScopedProject() ?: return false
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
            snapEnabled = settings.value.timelineSnapEnabled && applyEngineSnap
        )
        if (updated != current) {
            commitScopedMutation(
                rootBefore = rootBefore,
                updatedScoped = updated,
                undoLabel = "Move Clip",
                immediateSave = true
            )
            _selectedTrackId.value = resolvedTrackId
            _selectedClipId.value = clipId
            if (createNewStackAbove) {
                showStudioNotification("Stacked clip onto a new layer.", StudioNotificationType.SUCCESS)
            } else if (resolvedTrackId != sourceTrackId) {
                val targetName = updated.tracks.firstOrNull { it.id == resolvedTrackId }?.name ?: "layer"
                showStudioNotification("Placed clip on $targetName.", StudioNotificationType.INFO)
            }
        }
        return didSnap
    }

    fun shiftSelectedClipLayerOrder(bringForward: Boolean) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val trackId = _selectedTrackId.value ?: return
        val clipId = _selectedClipId.value ?: return
        val (updated, resolvedTrackId) = TimelineEngine.shiftClipLayerOrder(
            project = current,
            trackId = trackId,
            clipId = clipId,
            bringForward = bringForward
        )
        if (updated != current) {
            commitScopedMutation(
                rootBefore = rootBefore,
                updatedScoped = updated,
                undoLabel = if (bringForward) "Bring Layer Forward" else "Send Layer Back",
                immediateSave = true
            )
            _selectedTrackId.value = resolvedTrackId
            _selectedClipId.value = clipId
            showStudioNotification(
                if (bringForward) "Layer moved up (on top)." else "Layer moved down (behind).",
                StudioNotificationType.INFO
            )
        }
    }

    fun addDynamicStackLayer(type: TrackType, customName: String? = null): String? {
        val rootBefore = currentRootProject() ?: return null
        val current = currentScopedProject() ?: return null
        val (updated, newTrackId) = TimelineEngine.addDynamicStackLayer(current, type, customName)
        commitScopedMutation(
            rootBefore = rootBefore,
            updatedScoped = updated,
            undoLabel = "Add Layer",
            immediateSave = true
        )
        return newTrackId
    }

    fun reorderClipInTrack(trackId: String, fromIndex: Int, toIndex: Int) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val track = current.tracks.firstOrNull { it.id == trackId } ?: return
        if (track.locked) {
            showStudioNotification("${track.name} is locked.", StudioNotificationType.WARNING)
            return
        }
        val updated = TimelineEngine.reorderClipInTrack(current, trackId, fromIndex, toIndex)
        if (updated != current) {
            commitScopedMutation(
                rootBefore = rootBefore,
                updatedScoped = updated,
                undoLabel = "Reorder Clip",
                immediateSave = true
            )
        }
    }

    fun trimClipStart(
        trackId: String,
        clipId: String,
        deltaUs: Long,
        playheadUs: Long
    ) = trimClipStartInternal(trackId, clipId, deltaUs, playheadUs, applyEngineSnap = true)

    fun trimClipStartPreSnapped(
        trackId: String,
        clipId: String,
        deltaUs: Long,
        playheadUs: Long
    ) = trimClipStartInternal(trackId, clipId, deltaUs, playheadUs, applyEngineSnap = false)

    private fun trimClipStartInternal(
        trackId: String,
        clipId: String,
        deltaUs: Long,
        playheadUs: Long,
        applyEngineSnap: Boolean
    ) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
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
            snapEnabled = settings.value.timelineSnapEnabled && applyEngineSnap,
            rippleGap = _timelineRippleEnabled.value
        )
        if (updated != current) {
            commitScopedMutation(
                rootBefore = rootBefore,
                updatedScoped = updated,
                undoLabel = if (_timelineRippleEnabled.value) "Ripple Trim Start" else "Trim Clip Start",
                immediateSave = true
            )
        }
    }

    fun trimClipEnd(
        trackId: String,
        clipId: String,
        deltaUs: Long,
        playheadUs: Long
    ) = trimClipEndInternal(trackId, clipId, deltaUs, playheadUs, applyEngineSnap = true)

    fun trimClipEndPreSnapped(
        trackId: String,
        clipId: String,
        deltaUs: Long,
        playheadUs: Long
    ) = trimClipEndInternal(trackId, clipId, deltaUs, playheadUs, applyEngineSnap = false)

    private fun trimClipEndInternal(
        trackId: String,
        clipId: String,
        deltaUs: Long,
        playheadUs: Long,
        applyEngineSnap: Boolean
    ) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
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
            snapEnabled = settings.value.timelineSnapEnabled && applyEngineSnap,
            rippleGap = _timelineRippleEnabled.value
        )
        if (updated != current) {
            commitScopedMutation(
                rootBefore = rootBefore,
                updatedScoped = updated,
                undoLabel = if (_timelineRippleEnabled.value) "Ripple Trim End" else "Trim Clip End",
                immediateSave = true
            )
        }
    }

    fun splitSelectedOrActiveClipAtPlayhead(playheadUs: Long): Boolean {
        val rootBefore = currentRootProject() ?: return false
        val current = currentScopedProject() ?: return false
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
        val beats = com.kimo.features.studio.collectProjectBeatMarkers(current)
        val snappedBeatUs = if (_beatSnapEnabled.value) {
            com.kimo.features.studio.findNearestBeatUs(beats, playheadUs, toleranceUs = 140_000L)
        } else null
        val effectiveSplitUs = snappedBeatUs ?: playheadUs
        val updated = TimelineEngine.splitClipAtPlayhead(current, trackId, clipId, effectiveSplitUs)
        if (updated == null) {
            showStudioNotification("Move playhead inside the clip before splitting.", StudioNotificationType.WARNING)
            return false
        }
        commitScopedMutation(
            rootBefore = rootBefore,
            updatedScoped = updated,
            undoLabel = if (snappedBeatUs != null) "Split on Beat" else "Split Clip",
            immediateSave = true
        )
        showStudioNotification(
            if (snappedBeatUs != null) "Clip magnetically split on beat drop." else "Clip split at playhead.",
            StudioNotificationType.SUCCESS
        )
        return true
    }

    fun duplicateSelectedClip() {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val trackId = _selectedTrackId.value ?: return
        val clipId = _selectedClipId.value ?: return
        val track = current.tracks.firstOrNull { it.id == trackId }
        if (track?.locked == true) {
            showStudioNotification("${track.name} is locked.", StudioNotificationType.WARNING)
            return
        }
        val updated = TimelineEngine.duplicateClip(current, trackId, clipId) ?: return
        commitScopedMutation(
            rootBefore = rootBefore,
            updatedScoped = updated,
            undoLabel = "Duplicate Clip",
            immediateSave = true
        )
        showStudioNotification("Clip duplicated.", StudioNotificationType.SUCCESS)
    }

    fun deleteSelectedClip() {
        val trackId = _selectedTrackId.value ?: return
        val clipId = _selectedClipId.value ?: return
        deleteClipById(trackId, clipId)
    }

    fun deleteClipById(trackId: String, clipId: String) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val track = current.tracks.firstOrNull { it.id == trackId }
        if (track?.locked == true) {
            showStudioNotification("${track.name} is locked.", StudioNotificationType.WARNING)
            return
        }
        val rippleGap = _timelineRippleEnabled.value
        val updated = TimelineEngine.deleteClip(current, trackId, clipId, rippleGap = rippleGap)
        if (updated != current) {
            _selectedClipId.value = null
            _selectedTrackId.value = null
            commitScopedMutation(
                rootBefore = rootBefore,
                updatedScoped = updated,
                undoLabel = if (rippleGap) "Ripple Delete Clip" else "Delete Clip",
                immediateSave = true
            )
            showStudioNotification(
                if (rippleGap) "Clip removed & gap closed (Undo available)." else "Asset removed (Undo available).",
                StudioNotificationType.INFO
            )
        }
    }

    fun updateSelectedClipLabel(newLabel: String) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val trackId = _selectedTrackId.value ?: return
        val clipId = _selectedClipId.value ?: return
        val updated = TimelineEngine.updateClipLabel(current, trackId, clipId, newLabel)
        if (updated != current) {
            commitScopedMutation(
                rootBefore = rootBefore,
                updatedScoped = updated,
                undoLabel = "Edit Text",
                continuousUndo = true
            )
        }
    }

    fun updateSelectedClipSpeed(newSpeed: Float) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val trackId = _selectedTrackId.value ?: return
        val clipId = _selectedClipId.value ?: return
        val updated = TimelineEngine.updateClipSpeed(current, trackId, clipId, newSpeed)
        if (updated != current) {
            commitScopedMutation(
                rootBefore = rootBefore,
                updatedScoped = updated,
                undoLabel = "Clip Speed",
                continuousUndo = true
            )
            showStudioNotification("Playback speed set to ${String.format("%.2gx", newSpeed)}.", StudioNotificationType.INFO)
        }
    }

    fun updateSelectedClipSpeedRamp(
        presetName: String?,
        points: List<com.kimo.core.model.SpeedRampPoint>,
        opticalBlend: Boolean
    ) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val trackId = _selectedTrackId.value ?: return
        val clipId = _selectedClipId.value ?: return
        val avgSpeed = if (points.isEmpty()) {
            1.0f
        } else {
            points.map { it.speedMultiplier }.average().toFloat().coerceIn(0.25f, 4.0f)
        }
        val speedUpdated = TimelineEngine.updateClipSpeed(current, trackId, clipId, avgSpeed)
        val updated = speedUpdated.copy(
            tracks = speedUpdated.tracks.map { track ->
                if (track.id != trackId) track else track.copy(
                    clips = track.clips.map { clip ->
                        if (clip.id != clipId) clip else clip.copy(
                            speedRampPresetName = presetName,
                            speedRampPoints = points,
                            speedRampOpticalBlend = opticalBlend
                        )
                    }
                )
            }
        )
        commitScopedMutation(
            rootBefore = rootBefore,
            updatedScoped = updated,
            undoLabel = "Speed Curve",
            continuousUndo = true
        )
        val label = presetName ?: "Normal"
        showStudioNotification("Speed curve: $label", StudioNotificationType.INFO)
    }

    fun addTextOverlay(text: String, startUs: Long) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val existingTextTrack = current.tracks.firstOrNull { it.type == TrackType.TEXT }
        if (existingTextTrack?.locked == true && current.tracks.none { it.type == TrackType.TEXT && !it.locked }) {
            showStudioNotification("Text track is locked.", StudioNotificationType.WARNING)
            return
        }
        val (updated, newClipId) = TimelineEngine.addTextOverlayClip(current, text, startUs)
        val resolvedTrackId = updated.tracks.firstOrNull { track ->
            track.clips.any { it.id == newClipId }
        }?.id
        commitScopedMutation(
            rootBefore = rootBefore,
            updatedScoped = updated,
            undoLabel = "Add Text",
            immediateSave = true
        )
        _selectedTrackId.value = resolvedTrackId
        _selectedClipId.value = newClipId
        showStudioNotification("Text overlay added to canvas.", StudioNotificationType.SUCCESS)
    }

    fun updateSelectedClipTextStyle(style: TextOverlayStyleSpec) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val trackId = _selectedTrackId.value ?: return
        val clipId = _selectedClipId.value ?: return
        val updated = TimelineEngine.updateClipTextStyle(current, trackId, clipId, style)
        if (updated != current) {
            commitScopedMutation(
                rootBefore = rootBefore,
                updatedScoped = updated,
                undoLabel = "Text Style",
                continuousUndo = true
            )
        }
    }

    fun previewSelectedClipTransitions(
        inTransition: ClipTransitionSpec,
        outTransition: ClipTransitionSpec
    ) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val targetPair = resolveTargetTrackAndClip(current, studioPlayheadUs) ?: return
        val (trackId, clipId) = targetPair
        val updated = TimelineEngine.updateClipTransitions(current, trackId, clipId, inTransition, outTransition)
        if (updated != current) {
            pushContinuousHistorySnapshot(current, "Clip Transition")
            _activeProjectState.value = ProjectLoadState.Ready(updated)
        }
    }

    fun updateSelectedClipTransitions(
        inTransition: ClipTransitionSpec,
        outTransition: ClipTransitionSpec
    ) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val targetPair = resolveTargetTrackAndClip(current, studioPlayheadUs) ?: return
        val (trackId, clipId) = targetPair
        val updated = TimelineEngine.updateClipTransitions(current, trackId, clipId, inTransition, outTransition)
        if (updated != current) {
            pushContinuousHistorySnapshot(current, "Clip Transition")
            syncUndoRedoFlags()
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            persistProjectImmediately(updated)
            val label = com.kimo.core.motion.TimelineTransitionType.fromId(inTransition.type).label
            showStudioNotification("Transition updated ($label).", StudioNotificationType.SUCCESS)
        }
    }

    fun applyTransitionToAllCuts(typeId: String, durationMs: Long) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val spec = ClipTransitionSpec(type = typeId, durationMs = durationMs.coerceIn(150L, 2000L))
        var changedCount = 0
        val nextTracks = current.tracks.map { track ->
            if (track.type != TrackType.VIDEO || track.clips.isEmpty()) {
                track
            } else {
                val updatedClips = track.clips.mapIndexed { idx, clip ->
                    if (idx == 0 && track.clips.size > 1) {
                        clip
                    } else {
                        changedCount++
                        clip.copy(inTransition = spec)
                    }
                }
                track.copy(clips = updatedClips)
            }
        }
        if (changedCount > 0) {
            val updated = current.copy(tracks = nextTracks, updatedAt = System.currentTimeMillis())
            commandStack.pushBeforeEdit(current, "Apply All Transitions")
            syncUndoRedoFlags()
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            persistProjectImmediately(updated)
            val label = com.kimo.core.motion.TimelineTransitionType.fromId(typeId).label
            showStudioNotification("Applied $label to $changedCount clip cut(s).", StudioNotificationType.SUCCESS)
        }
    }

    fun updateProjectVideoFormat(
        resolution: ExportResolution? = null,
        frameRateFps: Int? = null
    ) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val nextRes = resolution ?: current.targetResolution
        val nextFps = frameRateFps?.coerceIn(24, 60) ?: current.frameRateNumerator
        if (nextRes == current.targetResolution && nextFps == current.frameRateNumerator) return
        val updated = current.copy(
            targetResolution = nextRes,
            frameRateNumerator = nextFps,
            frameRateDenominator = 1,
            updatedAt = System.currentTimeMillis()
        )
        commandStack.pushBeforeEdit(current, "Video Format")
        syncUndoRedoFlags()
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        persistProjectImmediately(updated)
        showStudioNotification("${nextRes.label} • ${nextFps} fps", StudioNotificationType.INFO)
    }

    fun extractAudioFromSelectedVideoClip() {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val selectedTrack = _selectedTrackId.value?.let { tid -> current.tracks.firstOrNull { it.id == tid } }
        val resolvedPair: Pair<EditorTrack, EditorClip>? = if (
            selectedTrack != null && selectedTrack.type == TrackType.VIDEO
        ) {
            selectedTrack.clips.firstOrNull { it.id == _selectedClipId.value }?.let { selectedTrack to it }
        } else {
            current.tracks
                .firstOrNull { it.type == TrackType.VIDEO }
                ?.let { vTrack ->
                    val atPlayhead = vTrack.clips.firstOrNull { c ->
                        val end = c.timelineStartUs + TimelineEngine.clipDurationUs(c)
                        studioPlayheadUs in c.timelineStartUs..end
                    } ?: vTrack.clips.firstOrNull()
                    atPlayhead?.let { vTrack to it }
                }
        }

        if (resolvedPair == null) {
            showStudioNotification("Select a video clip to extract audio.", StudioNotificationType.WARNING)
            return
        }
        val (videoTrack, videoClip) = resolvedPair
        if (videoTrack.locked) {
            showStudioNotification("${videoTrack.name} is locked.", StudioNotificationType.WARNING)
            return
        }
        val asset = current.assets.firstOrNull { it.id == videoClip.assetId }
        if (asset == null || asset.mediaType != MediaType.VIDEO) {
            showStudioNotification("Only video clips support audio extraction.", StudioNotificationType.WARNING)
            return
        }

        // Fast path: if audio is already linked, detach it into a standalone audio clip and mute the video
        if (videoClip.linkedAudioClipId != null) {
            val (updated, createdAudioPair) = TimelineEngine.extractAudioAsStandaloneClip(
                project = current,
                videoTrackId = videoTrack.id,
                videoClipId = videoClip.id,
                extractedAudioAsset = asset,
                waveformCacheKey = videoClip.waveformCacheKey ?: "wf_${asset.id}"
            )
            if (updated != current && createdAudioPair != null) {
                commandStack.pushBeforeEdit(current, "Extract Audio")
                syncUndoRedoFlags()
                _activeProjectState.value = ProjectLoadState.Ready(updated)
                _selectedTrackId.value = createdAudioPair.first
                _selectedClipId.value = createdAudioPair.second
                persistProjectImmediately(updated)
                showStudioNotification("Audio separated onto audio track.", StudioNotificationType.SUCCESS)
                return
            }
        }

        // Async extraction via AudioExtractionManager
        showStudioNotification("Extracting audio track...", StudioNotificationType.INFO)
        viewModelScope.launch {
            when (val outcome = AudioExtractionManager.extractLinkedAudioForVideo(container.appContext, asset)) {
                is AudioExtractionOutcome.Extracted -> {
                    if (outcome.peaks.isNotEmpty()) {
                        _waveformsByKey.update { cur ->
                            cur + (outcome.waveformCacheKey to outcome.peaks) + ("wf_${outcome.audioAsset.id}" to outcome.peaks)
                        }
                    }
                    val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return@launch
                    val (updated, createdAudioPair) = TimelineEngine.extractAudioAsStandaloneClip(
                        project = latest,
                        videoTrackId = videoTrack.id,
                        videoClipId = videoClip.id,
                        extractedAudioAsset = outcome.audioAsset,
                        waveformCacheKey = outcome.waveformCacheKey
                    )
                    if (updated != latest && createdAudioPair != null) {
                        commandStack.pushBeforeEdit(latest, "Extract Audio")
                        syncUndoRedoFlags()
                        _activeProjectState.value = ProjectLoadState.Ready(updated)
                        _selectedTrackId.value = createdAudioPair.first
                        _selectedClipId.value = createdAudioPair.second
                        persistProjectImmediately(updated)
                        showStudioNotification("Audio extracted to timeline.", StudioNotificationType.SUCCESS)
                    }
                }
                AudioExtractionOutcome.NoAudioStream -> {
                    showStudioNotification("This video has no audio track.", StudioNotificationType.WARNING)
                }
                is AudioExtractionOutcome.Failed -> {
                    showStudioNotification(outcome.message, StudioNotificationType.WARNING)
                }
            }
        }
    }

    fun pushTransformUndoSnapshot() {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        commandStack.pushBeforeEdit(current, "Transform Edit")
        syncUndoRedoFlags()
    }

    fun updateSelectedClipTransform(transform: TransformSpec, saveImmediately: Boolean = true) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val trackId = _selectedTrackId.value ?: return
        val clipId = _selectedClipId.value ?: return
        val clip = current.tracks.firstOrNull { it.id == trackId }?.clips?.firstOrNull { it.id == clipId } ?: return
        val hasEnabledKeyframes = clip.keyframes.any { it.enabled }
        val shouldRecordKeyframe = _keyframeEditModeActive.value || hasEnabledKeyframes
        val updated = if (shouldRecordKeyframe) {
            MotionPresetEngine.recordTransformEditAtPlayhead(
                project = current,
                trackId = trackId,
                clipId = clipId,
                playheadUs = studioPlayheadUs,
                newTransform = transform
            )
        } else {
            TimelineEngine.updateClipTransform(current, trackId, clipId, transform)
        }
        if (updated != current) {
            commitScopedMutation(
                rootBefore = rootBefore,
                updatedScoped = updated,
                undoLabel = null,
                immediateSave = saveImmediately
            )
        } else if (saveImmediately) {
            persistProjectImmediately(rootBefore)
        }
    }

    fun resetSelectedClipTransformProperty(propertyKey: String) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val trackId = _selectedTrackId.value ?: return
        val clipId = _selectedClipId.value ?: return
        val clip = current.tracks.firstOrNull { it.id == trackId }?.clips?.firstOrNull { it.id == clipId } ?: return
        val base = clip.transform
        val nextTransform = when (propertyKey) {
            "scale" -> base.copy(scaleX = 1f, scaleY = 1f)
            "rotation" -> base.copy(rotationDegrees = 0f)
            "opacity" -> base.copy(opacity = 1f)
            "position" -> base.copy(translateX = 0f, translateY = 0f)
            "crop" -> base.copy(cropLeft = 0f, cropTop = 0f, cropRight = 0f, cropBottom = 0f)
            "anchor" -> base.copy(anchorX = 0.5f, anchorY = 0.5f)
            else -> TransformSpec()
        }
        val propsToRemove: Set<KeyframeProperty> = when (propertyKey) {
            "scale" -> setOf(KeyframeProperty.SCALE, KeyframeProperty.SCALE_X, KeyframeProperty.SCALE_Y)
            "rotation" -> setOf(KeyframeProperty.ROTATION)
            "opacity" -> setOf(KeyframeProperty.OPACITY)
            "position" -> setOf(KeyframeProperty.TRANSLATE_X, KeyframeProperty.TRANSLATE_Y)
            "crop" -> setOf(
                KeyframeProperty.CROP_LEFT, KeyframeProperty.CROP_TOP,
                KeyframeProperty.CROP_RIGHT, KeyframeProperty.CROP_BOTTOM
            )
            "anchor" -> setOf(KeyframeProperty.ANCHOR_X, KeyframeProperty.ANCHOR_Y)
            else -> emptySet()
        }
        val updated = current.copy(
            tracks = current.tracks.map { t ->
                if (t.id != trackId) t
                else t.copy(
                    clips = t.clips.map { c ->
                        if (c.id != clipId) c
                        else c.copy(
                            transform = nextTransform,
                            keyframes = if (propsToRemove.isEmpty()) emptyList()
                            else c.keyframes.filterNot { it.property in propsToRemove }
                        )
                    }
                )
            }
        )
        commitScopedMutation(
            rootBefore = rootBefore,
            updatedScoped = updated,
            undoLabel = "Reset Transform",
            immediateSave = true
        )
        showStudioNotification("Reset ${propertyKey.replaceFirstChar { it.uppercase() }}.", StudioNotificationType.INFO)
    }

    fun resetSelectedClipTransform() {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val trackId = _selectedTrackId.value ?: return
        val clipId = _selectedClipId.value ?: return
        val clearedKfs = current.copy(
            tracks = current.tracks.map { t ->
                if (t.id != trackId) t
                else t.copy(
                    clips = t.clips.map { c ->
                        if (c.id != clipId) c
                        else c.copy(transform = TransformSpec(), keyframes = emptyList())
                    }
                )
            }
        )
        _keyframeEditModeActive.value = false
        commitScopedMutation(
            rootBefore = rootBefore,
            updatedScoped = clearedKfs,
            undoLabel = "Reset Transform",
            immediateSave = true
        )
        showStudioNotification("Canvas framing & motion reset.", StudioNotificationType.INFO)
    }

    fun toggleTrackLock(trackId: String) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val updated = TimelineEngine.toggleTrackLock(current, trackId)
        commitScopedMutation(rootBefore, updated, undoLabel = "Toggle Track Lock", immediateSave = true)
    }

    fun reorderTrackLayer(trackId: String, moveUp: Boolean) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val updated = TimelineEngine.reorderTrackLayer(current, trackId, moveUp)
        if (updated !== current) {
            commitScopedMutation(
                rootBefore,
                updated,
                undoLabel = if (moveUp) "Move Layer Up" else "Move Layer Down",
                immediateSave = true
            )
        }
    }

    // --- M4 OpenMotion Keyframes, GL Effects & Brand Kit ---

    internal fun resolveTargetVisualClip(
        project: EditorProject,
        playheadUs: Long = studioPlayheadUs
    ): Pair<String, String>? {
        val visualTypes = setOf(
            TrackType.VIDEO,
            TrackType.IMAGE,
            TrackType.OVERLAY,
            TrackType.STICKER,
            TrackType.GRAPHIC,
            TrackType.TEXT
        )
        val selTrackId = _selectedTrackId.value
        val selClipId = _selectedClipId.value
        if (selTrackId != null && selClipId != null) {
            val selTrack = project.tracks.firstOrNull { it.id == selTrackId && it.type in visualTypes }
            val selClip = selTrack?.clips?.firstOrNull { it.id == selClipId }
            if (selTrack != null && selClip != null) {
                return selTrack.id to selClip.id
            }
        }
        // Fallback target lookup at playhead WITHOUT silently hijacking user's explicit selection
        val priorityOrder = listOf(
            TrackType.VIDEO,
            TrackType.OVERLAY,
            TrackType.IMAGE,
            TrackType.GRAPHIC,
            TrackType.STICKER,
            TrackType.TEXT
        )
        for (type in priorityOrder) {
            project.tracks.filter { it.type == type && it.visible }.forEach { track ->
                val active = track.clips.firstOrNull { clip ->
                    val end = clip.timelineStartUs + TimelineEngine.clipDurationUs(clip)
                    playheadUs in clip.timelineStartUs..end
                }
                if (active != null) {
                    return track.id to active.id
                }
            }
        }
        val firstTrack = project.tracks.firstOrNull { it.type in visualTypes && it.clips.isNotEmpty() }
            ?: return null
        val firstClip = firstTrack.clips.firstOrNull() ?: return null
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

    fun applyMotionRecipeToSelectedClip(recipeId: String?) {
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
        val updated = MotionRecipeEngine.applyMotionRecipeToClip(current, trackId, clipId, recipeId)
        if (updated != current) {
            commandStack.pushBeforeEdit(current)
            syncUndoRedoFlags()
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            viewModelScope.launch { container.projectRepository.saveProject(updated) }
            val spec = MotionRecipeCatalog.findById(recipeId)
            showStudioNotification(
                message = if (spec == null) "Cleared motion recipe." else "Applied ${spec.name} motion recipe.",
                type = StudioNotificationType.SUCCESS
            )
        }
    }

    fun previewSelectedClipMotionRecipeParams(intensity: Float, speed: Float) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val (trackId, clipId) = resolveTargetVisualClip(current) ?: return
        val updated = MotionRecipeEngine.updateMotionRecipeParams(current, trackId, clipId, intensity, speed)
        if (updated != current) {
            pushContinuousHistorySnapshot(current, "Motion Recipe")
            _activeProjectState.value = ProjectLoadState.Ready(updated)
        }
    }

    fun updateSelectedClipMotionRecipeParams(intensity: Float, speed: Float) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val (trackId, clipId) = resolveTargetVisualClip(current) ?: return
        val updated = MotionRecipeEngine.updateMotionRecipeParams(current, trackId, clipId, intensity, speed)
        pushContinuousHistorySnapshot(current, "Motion Recipe")
        if (updated != current) {
            _activeProjectState.value = ProjectLoadState.Ready(updated)
        }
        scheduleDebouncedProjectSave(updated, actionLabel = "Motion Recipe")
    }

    private fun resolveTargetKeyframeClip(
        project: EditorProject,
        playheadUs: Long = studioPlayheadUs
    ): Pair<String, String>? {
        val selTrackId = _selectedTrackId.value
        val selClipId = _selectedClipId.value
        if (selTrackId != null && selClipId != null) {
            val selTrack = project.tracks.firstOrNull { it.id == selTrackId }
            val selClip = selTrack?.clips?.firstOrNull { it.id == selClipId }
            if (selTrack != null && selClip != null) {
                return selTrack.id to selClip.id
            }
        }
        return resolveTargetVisualClip(project, playheadUs)
    }

    fun toggleKeyframeAtPlayhead(playheadUs: Long) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val (trackId, clipId) = resolveTargetKeyframeClip(current, playheadUs) ?: return
        val track = current.tracks.firstOrNull { it.id == trackId } ?: return
        if (track.locked) {
            showStudioNotification("${track.name} is locked.", StudioNotificationType.WARNING)
            return
        }
        val clip = track.clips.firstOrNull { it.id == clipId } ?: return
        val state = MotionCurveEvaluator.evaluateKeyframeButtonState(clip, playheadUs)
        if (state == KeyframeButtonState.KEYFRAME_AT_CURRENT_TIME) {
            removeKeyframesNearPlayhead(playheadUs)
            return
        }
        val updated = if (track.type.isAudioTrack) {
            val localUs = (playheadUs - clip.timelineStartUs).coerceAtLeast(0L)
            val vol = MotionCurveEvaluator.evaluateVolumeAt(clip, localUs)
            MotionPresetEngine.upsertKeyframeAtPlayhead(
                project = current,
                trackId = trackId,
                clipId = clipId,
                playheadUs = playheadUs,
                property = KeyframeProperty.VOLUME,
                value = vol,
                easing = EasingSpec()
            )
        } else {
            MotionPresetEngine.snapshotTransformKeyframesAtPlayhead(
                project = current,
                trackId = trackId,
                clipId = clipId,
                playheadUs = playheadUs
            )
        }
        if (updated != current) {
            _keyframeEditModeActive.value = true
            commitScopedMutation(rootBefore, updated, undoLabel = "Toggle Keyframe", immediateSave = true)
            showStudioNotification("Keyframe saved — move playhead & pinch/drag to animate.", StudioNotificationType.SUCCESS)
        }
    }

    fun addKeyframeAtPlayhead(
        playheadUs: Long,
        property: KeyframeProperty,
        value: Float,
        easing: EasingSpec
    ) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val (trackId, clipId) = resolveTargetKeyframeClip(current, playheadUs) ?: return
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
            _keyframeEditModeActive.value = true
            commitScopedMutation(rootBefore, updated, undoLabel = "Add Keyframe", immediateSave = true)
            showStudioNotification("Saved ${property.name.lowercase().replace('_', ' ')} keyframe.", StudioNotificationType.SUCCESS)
        }
    }

    fun removeKeyframesNearPlayhead(playheadUs: Long) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val (trackId, clipId) = resolveTargetKeyframeClip(current, playheadUs) ?: return
        val updated = MotionPresetEngine.removeKeyframesNearPlayhead(current, trackId, clipId, playheadUs)
        if (updated != current) {
            val remainingKfs = updated.tracks.firstOrNull { it.id == trackId }
                ?.clips?.firstOrNull { it.id == clipId }
                ?.keyframes?.any { it.enabled } == true
            if (!remainingKfs) {
                _keyframeEditModeActive.value = false
            }
            commitScopedMutation(rootBefore, updated, undoLabel = "Remove Keyframe", immediateSave = true)
            showStudioNotification("Removed keyframe at playhead.", StudioNotificationType.INFO)
        }
    }

    fun deleteKeyframeById(keyframeId: String) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val (trackId, clipId) = resolveTargetKeyframeClip(current) ?: return
        val updated = MotionPresetEngine.removeKeyframeById(current, trackId, clipId, keyframeId)
        if (updated != current) {
            commitScopedMutation(rootBefore, updated, undoLabel = "Delete Keyframe", immediateSave = true)
            showStudioNotification("Keyframe deleted.", StudioNotificationType.INFO)
        }
    }

    fun copyKeyframesAtPlayhead(playheadUs: Long) {
        val current = currentScopedProject() ?: return
        val (trackId, clipId) = resolveTargetKeyframeClip(current, playheadUs) ?: return
        val clip = current.tracks.firstOrNull { it.id == trackId }?.clips?.firstOrNull { it.id == clipId } ?: return
        val near = MotionCurveEvaluator.keyframesNearPlayhead(clip, playheadUs)
        if (near.isEmpty()) {
            showStudioNotification("Move playhead onto a keyframe to copy.", StudioNotificationType.WARNING)
            return
        }
        _copiedKeyframes.value = near
        showStudioNotification("Copied ${near.size} keyframe value(s).", StudioNotificationType.INFO)
    }

    fun pasteKeyframesAtPlayhead(playheadUs: Long) {
        val copied = _copiedKeyframes.value
        if (copied.isEmpty()) {
            showStudioNotification("Copy a keyframe first.", StudioNotificationType.WARNING)
            return
        }
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val (trackId, clipId) = resolveTargetKeyframeClip(current, playheadUs) ?: return
        val updated = MotionPresetEngine.pasteKeyframesAtPlayhead(current, trackId, clipId, playheadUs, copied)
        if (updated != current) {
            commitScopedMutation(rootBefore, updated, undoLabel = "Paste Keyframes", immediateSave = true)
            showStudioNotification("Pasted ${copied.size} keyframe(s) at playhead.", StudioNotificationType.SUCCESS)
        }
    }

    fun resetKeyframeProperty(property: KeyframeProperty) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val (trackId, clipId) = resolveTargetKeyframeClip(current) ?: return
        val updated = MotionPresetEngine.resetPropertyKeyframes(current, trackId, clipId, property)
        if (updated != current) {
            commitScopedMutation(rootBefore, updated, undoLabel = "Reset Keyframes", immediateSave = true)
            showStudioNotification("Reset ${property.name.lowercase().replace('_', ' ')}.", StudioNotificationType.INFO)
        }
    }

    fun updateSelectedClipEasingCurve(easing: EasingSpec, label: String) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val (trackId, clipId) = resolveTargetKeyframeClip(current) ?: return
        val updated = MotionPresetEngine.updateAllKeyframesEasing(current, trackId, clipId, easing)
        if (updated != current) {
            commitScopedMutation(rootBefore, updated, undoLabel = "Motion Easing", immediateSave = true)
            showStudioNotification("Motion feel set to $label.", StudioNotificationType.INFO)
        }
    }

    fun toggleVisualEffectOnSelectedClip(preset: VisualEffectPresetId) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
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
            commitScopedMutation(rootBefore, updated, undoLabel = "Toggle Filter", immediateSave = true)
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

    fun previewVisualEffectIntensity(effectType: String, intensity: Float) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val (trackId, clipId) = resolveTargetVisualClip(current) ?: return
        val updated = MotionPresetEngine.updateEffectIntensity(current, trackId, clipId, effectType, intensity)
        if (updated != current) {
            commitScopedMutation(rootBefore, updated, undoLabel = "Filter Intensity", continuousUndo = true, persistSave = false)
        }
    }

    fun updateVisualEffectIntensity(effectType: String, intensity: Float) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val (trackId, clipId) = resolveTargetVisualClip(current) ?: return
        val updated = MotionPresetEngine.updateEffectIntensity(current, trackId, clipId, effectType, intensity)
        commitScopedMutation(rootBefore, updated, undoLabel = "Filter Intensity", continuousUndo = true)
    }

    fun resetSelectedClipEffects() {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val (trackId, clipId) = resolveTargetVisualClip(current) ?: return
        val updated = current.copy(
            tracks = current.tracks.map { t ->
                if (t.id != trackId) t
                else t.copy(
                    clips = t.clips.map { c ->
                        if (c.id != clipId) c else c.copy(effects = emptyList())
                    }
                )
            }
        )
        commitScopedMutation(rootBefore, updated, undoLabel = "Reset Filters", immediateSave = true)
        showStudioNotification("All filters cleared on clip.", StudioNotificationType.INFO)
    }

    fun updateSelectedClipColorGrade(grade: com.kimo.core.model.ColorGradeSpec) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val (trackId, clipId) = resolveTargetVisualClip(current) ?: return
        val updated = current.copy(
            tracks = current.tracks.map { t ->
                if (t.id != trackId) t
                else t.copy(
                    clips = t.clips.map { c ->
                        if (c.id != clipId) c else c.copy(colorGrade = grade)
                    }
                )
            }
        )
        if (updated != current) {
            commitScopedMutation(rootBefore, updated, undoLabel = "Color Grade", continuousUndo = true)
        }
    }

    fun applyColorGradeToAllClips(grade: com.kimo.core.model.ColorGradeSpec) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        var appliedCount = 0
        val updated = current.copy(
            tracks = current.tracks.map { track ->
                if (track.type == TrackType.VIDEO || track.type == TrackType.IMAGE || track.type == TrackType.OVERLAY) {
                    track.copy(
                        clips = track.clips.map { clip ->
                            appliedCount++
                            clip.copy(colorGrade = grade)
                        }
                    )
                } else {
                    track
                }
            }
        )
        if (appliedCount == 0) return
        commitScopedMutation(rootBefore, updated, undoLabel = "Color Grade All", immediateSave = true)
        showStudioNotification("Applied color grade to all $appliedCount clips.", StudioNotificationType.SUCCESS)
    }

    fun resetSelectedClipColorGrade() {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val (trackId, clipId) = resolveTargetVisualClip(current) ?: return
        val updated = current.copy(
            tracks = current.tracks.map { t ->
                if (t.id != trackId) t
                else t.copy(
                    clips = t.clips.map { c ->
                        if (c.id != clipId) c else c.copy(colorGrade = com.kimo.core.model.ColorGradeSpec())
                    }
                )
            }
        )
        commitScopedMutation(rootBefore, updated, undoLabel = "Reset Color Grade", immediateSave = true)
        showStudioNotification("Color grading reset on clip.", StudioNotificationType.INFO)
    }

    // --- Meta Edits Parity Actions (Links, Cutouts, Restyle, Slip, Mirror, Beat Sync) ---

    fun addOrUpdateProjectLink(link: ProjectLinkSpec) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val cleanTitle = link.title.trim()
        if (cleanTitle.isBlank()) return
        val normalized = link.copy(
            title = cleanTitle,
            subtitle = link.subtitle.trim(),
            url = link.url.trim()
        )
        commandStack.pushBeforeEdit(current, "Update Link")
        syncUndoRedoFlags()
        val exists = current.links.any { it.id == normalized.id }
        val updatedLinks = if (exists) {
            current.links.map { if (it.id == normalized.id) normalized else it }
        } else {
            current.links + normalized
        }
        val updated = current.copy(links = updatedLinks, updatedAt = System.currentTimeMillis())
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        persistProjectImmediately(updated)
        showStudioNotification(
            message = if (exists) "Updated link \"${normalized.title}\"." else "Added link \"${normalized.title}\".",
            type = StudioNotificationType.SUCCESS
        )
    }

    fun removeProjectLink(linkId: String) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val updatedLinks = current.links.filterNot { it.id == linkId }
        if (updatedLinks.size == current.links.size) return
        commandStack.pushBeforeEdit(current, "Remove Link")
        syncUndoRedoFlags()
        val updated = current.copy(links = updatedLinks, updatedAt = System.currentTimeMillis())
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        persistProjectImmediately(updated)
        showStudioNotification("Removed link from project.", StudioNotificationType.INFO)
    }

    fun toggleProjectLinkCanvasPin(linkId: String) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        commandStack.pushBeforeEdit(current, "Toggle Link Pin")
        syncUndoRedoFlags()
        val updated = current.copy(
            links = current.links.map { if (it.id == linkId) it.copy(showOnCanvas = !it.showOnCanvas) else it },
            updatedAt = System.currentTimeMillis()
        )
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        persistProjectImmediately(updated)
    }

    fun updateSelectedClipCutout(cutout: ClipCutoutSpec) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val (trackId, clipId) = resolveTargetVisualClip(current) ?: run {
            showStudioNotification("Add or select a video/photo clip for Cutout.", StudioNotificationType.WARNING)
            return
        }
        val updated = TimelineEngine.updateClipCutout(current, trackId, clipId, cutout)
        if (updated != current) {
            pushContinuousHistorySnapshot(current, "Cutout")
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            scheduleDebouncedProjectSave(updated, actionLabel = "Cutout")
        }
    }

    fun updateSelectedClipRestyle(presetId: String?, intensity: Float) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val (trackId, clipId) = resolveTargetVisualClip(current) ?: run {
            showStudioNotification("Add or select a video/photo clip to Restyle.", StudioNotificationType.WARNING)
            return
        }
        val updated = TimelineEngine.updateClipRestyle(current, trackId, clipId, presetId, intensity)
        if (updated != current) {
            pushContinuousHistorySnapshot(current, "Restyle")
            _activeProjectState.value = ProjectLoadState.Ready(updated)
            scheduleDebouncedProjectSave(updated, actionLabel = "Restyle")
        }
    }

    fun updateSelectedClipBlendMode(blendMode: ClipBlendMode, opacity: Float? = null) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val (trackId, clipId) = resolveTargetVisualClip(current) ?: run {
            showStudioNotification("Select a video or overlay clip to change Blend Mode.", StudioNotificationType.WARNING)
            return
        }
        val updated = TimelineEngine.updateClipBlendMode(
            project = current,
            trackId = trackId,
            clipId = clipId,
            blendMode = blendMode,
            opacity = opacity
        )
        if (updated != current) {
            commitScopedMutation(rootBefore, updated, undoLabel = "Blend Mode", continuousUndo = true)
        }
    }

    fun updateSelectedClipVideoMask(mask: VideoMaskSpec, playheadUs: Long? = null, recordUndo: Boolean = true) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val (trackId, clipId) = resolveTargetVisualClip(current) ?: run {
            showStudioNotification("Select a video or overlay clip to edit Mask.", StudioNotificationType.WARNING)
            return
        }
        val updated = TimelineEngine.updateClipVideoMask(
            project = current,
            trackId = trackId,
            clipId = clipId,
            mask = mask,
            playheadUs = playheadUs
        )
        if (updated != current) {
            commitScopedMutation(
                rootBefore = rootBefore,
                updatedScoped = updated,
                undoLabel = if (recordUndo) "Video Mask" else null,
                continuousUndo = true,
                persistSave = recordUndo
            )
        }
    }

    fun toggleSelectedClipMaskKeyframe(playheadUs: Long) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val (trackId, clipId) = resolveTargetVisualClip(current) ?: return
        val updated = TimelineEngine.toggleClipMaskKeyframes(
            project = current,
            trackId = trackId,
            clipId = clipId,
            playheadUs = playheadUs
        )
        if (updated != current) {
            commitScopedMutation(rootBefore, updated, undoLabel = "Mask Keyframe")
            val clip = updated.tracks.firstOrNull { it.id == trackId }?.clips?.firstOrNull { it.id == clipId }
            val hasNow = clip != null && MotionCurveEvaluator.hasMaskKeyframeNear(clip, playheadUs)
            showStudioNotification(
                if (hasNow) "Mask keyframe added" else "Mask keyframe removed",
                StudioNotificationType.INFO
            )
        }
    }

    fun updateSelectedClipChromaKey(chromaKey: ChromaKeySpec, recordUndo: Boolean = true) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val (trackId, clipId) = resolveTargetVisualClip(current) ?: run {
            showStudioNotification("Select a video or overlay clip for Chroma Key.", StudioNotificationType.WARNING)
            return
        }
        val updated = TimelineEngine.updateClipChromaKey(
            project = current,
            trackId = trackId,
            clipId = clipId,
            chromaKey = chromaKey
        )
        if (updated != current) {
            commitScopedMutation(
                rootBefore = rootBefore,
                updatedScoped = updated,
                undoLabel = if (recordUndo) "Chroma Key" else null,
                continuousUndo = true,
                persistSave = recordUndo
            )
        }
    }

    fun addAdjustmentLayerAtPlayhead(playheadUs: Long) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val (updated, ids) = TimelineEngine.addAdjustmentLayerClip(
            project = current,
            playheadUs = playheadUs.coerceAtLeast(0L)
        )
        val (trackId, clipId) = ids
        commitScopedMutation(rootBefore, updated, undoLabel = "Add Adjustment Layer")
        _selectedTrackId.value = trackId
        _selectedClipId.value = clipId
        showStudioNotification("Adjustment Layer added — grade all tracks below", StudioNotificationType.SUCCESS)
    }

    fun applyCopycatColorGradeAsAdjustmentLayer(
        grade: com.kimo.core.model.ColorGradeSpec,
        label: String = "Copycat Grade"
    ) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val fullDurationUs = maxOf(
            current.durationUs,
            TimelineEngine.computeProjectDurationUs(current),
            5_000_000L
        )
        val (withAdj, ids) = TimelineEngine.addAdjustmentLayerClip(
            project = current,
            playheadUs = 0L,
            durationUs = fullDurationUs
        )
        val (trackId, clipId) = ids
        val resolvedGrade = grade.copy(
            enabled = true,
            presetId = "copycat",
            intensity = grade.intensity.coerceIn(0f, 1f)
        )
        val cleanLabel = label.trim().ifBlank { "Copycat Grade" }
        val updatedWithGrade = withAdj.copy(
            tracks = withAdj.tracks.map { track ->
                if (track.id == trackId) {
                    track.copy(
                        visible = true,
                        clips = track.clips.map { clip ->
                            if (clip.id == clipId) {
                                clip.copy(
                                    label = cleanLabel,
                                    colorGrade = resolvedGrade
                                )
                            } else clip
                        }
                    )
                } else track
            },
            updatedAt = System.currentTimeMillis()
        )
        commitScopedMutation(
            rootBefore = rootBefore,
            updatedScoped = updatedWithGrade,
            undoLabel = "Copycat Grade",
            immediateSave = true
        )
        _selectedTrackId.value = trackId
        _selectedClipId.value = clipId
        showStudioNotification("Copycat grade applied on top adjustment layer", StudioNotificationType.SUCCESS)
    }

    fun slipSelectedClipSourceWindow(deltaUs: Long) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val targetTrackId = _selectedTrackId.value
        val targetClipId = _selectedClipId.value
        val (trackId, clipId) = if (targetTrackId != null && targetClipId != null) {
            targetTrackId to targetClipId
        } else {
            resolveTargetVisualClip(current) ?: return
        }
        val updated = TimelineEngine.slipClipSourceWindow(current, trackId, clipId, deltaUs)
        if (updated != current) {
            commitScopedMutation(rootBefore, updated, undoLabel = "Slip Clip", continuousUndo = true)
        }
    }

    fun toggleSelectedClipMirror(horizontal: Boolean) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val (trackId, clipId) = resolveTargetVisualClip(current) ?: return
        val updated = TimelineEngine.toggleClipMirror(current, trackId, clipId, horizontal)
        if (updated != current) {
            commitScopedMutation(
                rootBefore = rootBefore,
                updatedScoped = updated,
                undoLabel = if (horizontal) "Mirror Horizontal" else "Mirror Vertical",
                immediateSave = true
            )
        }
    }

    fun detectBeatsForSelectedClip(sensitivity: Float = 0.55f) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val targetPair = run {
            val st = _selectedTrackId.value
            val sc = _selectedClipId.value
            val track = current.tracks.firstOrNull { it.id == st }
            val clip = track?.clips?.firstOrNull { it.id == sc }
            if (track != null && clip != null) Triple(track.id, clip, current.assets.firstOrNull { it.id == clip.assetId })
            else {
                val audioClipPair = current.tracks.firstOrNull { it.type.isAudioTrack && it.clips.isNotEmpty() }
                    ?.let { t -> t.id to t.clips.first() }
                    ?: resolveTargetVisualClip(current)?.let { (tid, cid) ->
                        val t = current.tracks.firstOrNull { it.id == tid }
                        t?.clips?.firstOrNull { it.id == cid }?.let { tid to it }
                    }
                audioClipPair?.let { (tid, c) -> Triple(tid, c, current.assets.firstOrNull { it.id == c.assetId }) }
            }
        }
        if (targetPair == null) {
            showStudioNotification("Select an audio or video clip first.", StudioNotificationType.WARNING)
            return
        }
        val (trackId, clip, asset) = targetPair
        viewModelScope.launch {
            val cacheKey = clip.waveformCacheKey ?: asset?.let { "wf_${it.id}" } ?: ""
            var peaks = _waveformsByKey.value[cacheKey].orEmpty()
            if (peaks.isEmpty() && asset != null) {
                val resolved = withContext(container.dispatchers.io) {
                    runCatching {
                        AudioExtractionManager.ensureWaveformForAsset(container.appContext, asset)
                    }.getOrNull()
                }
                if (resolved != null && resolved.second.isNotEmpty()) {
                    peaks = resolved.second
                    _waveformsByKey.update { cur -> cur + (resolved.first to resolved.second) }
                }
            }
            val clipDurUs = TimelineEngine.clipDurationUs(clip)
            val fallbackPeaks = if (peaks.isNotEmpty()) {
                peaks
            } else {
                // Deterministic fallback cadence grid if asset has no audio stream
                val count = ((clipDurUs / 500_000L).toInt() * 4).coerceIn(12, 96)
                List(count) { idx -> if (idx % 4 == 0) 0.92f else 0.28f }
            }
            val beats = AudioExtractionManager.detectBeatMarkersUs(
                peaks = fallbackPeaks,
                durationUs = clipDurUs,
                sensitivity = sensitivity
            )
            val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return@launch
            val updated = TimelineEngine.updateClipBeatMarkers(latest, trackId, clip.id, beats)
            if (updated != latest) {
                commandStack.pushBeforeEdit(latest, "Beat Sync")
                syncUndoRedoFlags()
                _activeProjectState.value = ProjectLoadState.Ready(updated)
                persistProjectImmediately(updated)
            }
            showStudioNotification(
                message = if (beats.isNotEmpty()) "Detected ${beats.size} beat markers." else "No distinct beats detected — try lower threshold.",
                type = if (beats.isNotEmpty()) StudioNotificationType.SUCCESS else StudioNotificationType.INFO
            )
        }
    }

    fun splitClipAtNextBeat(playheadUs: Long) {
        val current = currentScopedProject() ?: return
        val beatTimestamps = current.tracks.flatMap { t ->
            t.clips.flatMap { c ->
                c.beatMarkersUs.map { offset -> c.timelineStartUs + offset }
            }
        }.sorted()
        val nextBeatUs = beatTimestamps.firstOrNull { it > playheadUs + 60_000L }
        if (nextBeatUs == null) {
            showStudioNotification("Run Detect Beats first to snap-split on beat.", StudioNotificationType.INFO)
            return
        }
        studioPlayheadUs = nextBeatUs
        splitSelectedOrActiveClipAtPlayhead(nextBeatUs)
    }

    fun toggleBeatMarkerAtPlayhead(playheadUs: Long) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val audioOrSelected = current.tracks
            .filter { it.type.isAudioTrack }
            .flatMap { t -> t.clips.map { c -> t.id to c } }
            .firstOrNull { (_, c) ->
                val endUs = c.timelineStartUs + TimelineEngine.clipDurationUs(c)
                playheadUs in c.timelineStartUs..endUs
            }
            ?: current.tracks
                .filter { it.type.isVisualTrack }
                .flatMap { t -> t.clips.map { c -> t.id to c } }
                .firstOrNull { (_, c) ->
                    val endUs = c.timelineStartUs + TimelineEngine.clipDurationUs(c)
                    playheadUs in c.timelineStartUs..endUs
                }
            ?: current.tracks.firstNotNullOfOrNull { t -> t.clips.firstOrNull()?.let { t.id to it } }
        if (audioOrSelected == null) {
            showStudioNotification("Add an audio or video clip before placing beat pins.", StudioNotificationType.INFO)
            return
        }
        val (trackId, clip) = audioOrSelected
        val clipDurUs = TimelineEngine.clipDurationUs(clip).coerceAtLeast(100_000L)
        val offsetUs = (playheadUs - clip.timelineStartUs).coerceIn(0L, clipDurUs)
        val existingNearby = clip.beatMarkersUs.firstOrNull { kotlin.math.abs(it - offsetUs) <= 120_000L }
        val nextBeats = if (existingNearby != null) {
            clip.beatMarkersUs.filterNot { it == existingNearby }
        } else {
            (clip.beatMarkersUs + offsetUs).distinct().sorted()
        }
        val updated = TimelineEngine.updateClipBeatMarkers(current, trackId, clip.id, nextBeats)
        if (updated != current) {
            commitScopedMutation(
                rootBefore = rootBefore,
                updatedScoped = updated,
                undoLabel = if (existingNearby != null) "Remove Beat Pin" else "Add Beat Pin",
                immediateSave = true
            )
            showStudioNotification(
                if (existingNearby != null) "Removed beat marker." else "Dropped beat pin at playhead.",
                StudioNotificationType.SUCCESS
            )
        }
    }

    fun moveBeatMarker(trackId: String, clipId: String, beatIndex: Int, newOffsetUs: Long) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val clip = current.tracks.firstOrNull { it.id == trackId }?.clips?.firstOrNull { it.id == clipId } ?: return
        if (beatIndex !in clip.beatMarkersUs.indices) return
        val clipDurUs = TimelineEngine.clipDurationUs(clip).coerceAtLeast(100_000L)
        val mutable = clip.beatMarkersUs.toMutableList()
        mutable[beatIndex] = newOffsetUs.coerceIn(0L, clipDurUs)
        val updated = TimelineEngine.updateClipBeatMarkers(current, trackId, clipId, mutable.distinct().sorted())
        if (updated != current) {
            commitScopedMutation(
                rootBefore = rootBefore,
                updatedScoped = updated,
                undoLabel = "Fine-Tune Beat Pin",
                immediateSave = true
            )
        }
    }

    fun saveCustomColorPreset(name: String, grade: com.kimo.core.model.ColorGradeSpec) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val id = "custom_grade_${UUID.randomUUID().toString().take(8)}"
        val preset = com.kimo.core.model.CustomColorPreset(
            id = id,
            name = name,
            grade = grade.copy(enabled = true, presetId = id)
        )
        updateActiveProject(recordHistory = true) { project ->
            project.copy(customColorPresets = project.customColorPresets + preset)
        }
        showStudioNotification("Saved custom color preset \"$name\".", StudioNotificationType.SUCCESS)
    }

    fun importCubeLutToSelectedClip(uri: Uri) {
        viewModelScope.launch {
            val lut = withContext(container.dispatchers.io) {
                com.kimo.core.color.ColorGradingEngine.importCubeLut(container.appContext, uri)
            }
            if (lut == null) {
                showStudioNotification("Could not parse .cube LUT file.", StudioNotificationType.WARNING)
                return@launch
            }
            val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return@launch
            val (trackId, clipId) = resolveTargetVisualClip(current) ?: return@launch
            val targetClip = current.tracks.firstOrNull { it.id == trackId }?.clips?.firstOrNull { it.id == clipId } ?: return@launch
            commandStack.pushBeforeEdit(current)
            syncUndoRedoFlags()
            val updatedGrade = targetClip.colorGrade.copy(
                enabled = true,
                lutPath = lut.filePath,
                lutName = lut.displayName,
                lutRedGain = lut.redGain,
                lutGreenGain = lut.greenGain,
                lutBlueGain = lut.blueGain
            )
            updateSelectedClipColorGrade(updatedGrade)
            showStudioNotification("Applied 3D LUT \"${lut.displayName}\".", StudioNotificationType.SUCCESS)
        }
    }

    fun saveBrandProfile(brandKit: BrandKitSpec, createNew: Boolean) {
        viewModelScope.launch {
            val saved = container.brandKitRepository.saveBrandProfile(brandKit, createNew = createNew)
            showStudioNotification(
                if (createNew) "Saved new Brand Kit \"${saved.brandName}\"." else "Updated Brand Kit \"${saved.brandName}\".",
                StudioNotificationType.SUCCESS
            )
        }
    }

    fun deleteBrandProfile(profileId: String) {
        viewModelScope.launch {
            container.brandKitRepository.deleteBrandProfile(profileId)
            showStudioNotification("Brand Kit profile removed.", StudioNotificationType.INFO)
        }
    }

    fun applyBrandKit(
        brandKit: BrandKitSpec,
        saveAsDefault: Boolean,
        stampBrandCallout: Boolean,
        playheadUs: Long,
        syncToProjectTextAndSubs: Boolean = true
    ) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        commandStack.pushBeforeEdit(current, "Apply Brand Kit")
        syncUndoRedoFlags()

        var nextProject = current.copy(brandKit = brandKit)

        // Sync Brand Font & Primary/Secondary accents across subtitles and existing text overlays
        if (syncToProjectTextAndSubs) {
            val syncedSubStyle = nextProject.subtitleStyle.copy(
                fontKey = brandKit.fontKey,
                accentColorHex = brandKit.primaryColorHex,
                glowColorHex = brandKit.secondaryColorHex
            )
            val syncedTracks = nextProject.tracks.map { track ->
                if (track.type != TrackType.TEXT) {
                    track
                } else {
                    track.copy(
                        clips = track.clips.map { clip ->
                            val existingStyle = clip.textStyle ?: TextOverlayStyleSpec()
                            clip.copy(
                                textStyle = existingStyle.copy(
                                    fontKey = brandKit.fontKey,
                                    accentColorHex = brandKit.primaryColorHex,
                                    activeColorHex = brandKit.secondaryColorHex
                                )
                            )
                        }
                    )
                }
            }
            nextProject = nextProject.copy(
                subtitleStyle = syncedSubStyle,
                tracks = syncedTracks
            )
        }

        if (stampBrandCallout && brandKit.brandName.isNotBlank()) {
            val brandTextStyle = TextOverlayStyleSpec(
                fontKey = brandKit.fontKey,
                textColorHex = 0xFFFFFFFFL,
                accentColorHex = brandKit.primaryColorHex,
                activeColorHex = brandKit.secondaryColorHex,
                backgroundColorHex = 0xFF0B0E14L,
                backgroundAlpha = 0.78f
            )
            val calloutLabel = if (brandKit.tagline.isNotBlank()) {
                "${brandKit.brandName.trim()} • ${brandKit.tagline.trim()}"
            } else {
                brandKit.brandName.trim()
            }
            val (withCallout, newClipId) = TimelineEngine.addTextOverlayClip(
                project = nextProject,
                text = calloutLabel,
                startUs = playheadUs,
                style = brandTextStyle
            )
            nextProject = withCallout
            val resolvedTrackId = withCallout.tracks.firstOrNull { t -> t.clips.any { it.id == newClipId } }?.id
            if (resolvedTrackId != null) {
                _selectedTrackId.value = resolvedTrackId
                _selectedClipId.value = newClipId
            }
        }
        _activeProjectState.value = ProjectLoadState.Ready(nextProject)
        viewModelScope.launch {
            if (saveAsDefault) {
                container.brandKitRepository.saveDefaultBrandKit(brandKit)
            }
            container.projectRepository.saveProject(nextProject)
        }
        val msg = if (syncToProjectTextAndSubs) {
            "Brand Kit applied & synced to titles and subtitles."
        } else {
            "Brand Kit applied to project."
        }
        showStudioNotification(msg, StudioNotificationType.SUCCESS)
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

    fun updateActiveProjectFrame(customization: com.kimo.feature.camera.domain.model.CameraFrameCustomization?) {
        updateActiveProject(recordHistory = true) { project ->
            project.copy(activeFrame = customization?.takeIf { it.isActive })
        }
    }

    fun updateActiveProjectSplitCollage(split: com.kimo.feature.camera.domain.model.MultiPanelState?) {
        updateActiveProject(recordHistory = true) { project ->
            project.copy(splitCollage = split)
        }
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
                            voiceIsolationLevel = preset.voiceIsolation,
                            deReverbStrength = preset.deReverbStrength,
                            deClickSmoothEnabled = enabled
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
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val updated = current.copy(
            tracks = current.tracks.map { track ->
                if (track.id == trackId) track.copy(visible = !track.visible) else track
            }
        )
        commitScopedMutation(rootBefore, updated, undoLabel = "Toggle Track Visibility", immediateSave = true)
    }

    fun toggleTrackMute(trackId: String) {
        val rootBefore = currentRootProject() ?: return
        val current = currentScopedProject() ?: return
        val updated = current.copy(
            tracks = current.tracks.map { track ->
                if (track.id == trackId) track.copy(muted = !track.muted) else track
            }
        )
        commitScopedMutation(rootBefore, updated, undoLabel = "Toggle Track Mute", immediateSave = true)
    }

    internal inline fun updateActiveProject(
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
        val updated = current.copy(
            targetResolution = profile.resolution,
            frameRateNumerator = profile.fps.coerceIn(24, 120),
            exportSettings = profile.toProjectExportSettings()
        )
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        persistProjectImmediately(updated)
        container.basicMediaExporter.startExport(
            project = updated,
            missingAssetIds = _missingAssetIds.value,
            scope = viewModelScope,
            subtitleDisplayMode = _subtitleDisplayMode.value,
            profile = profile
        )
    }

    fun updateProjectExportSettings(profile: ExportRenderProfile) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val updated = current.copy(exportSettings = profile.toProjectExportSettings())
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        persistProjectImmediately(updated)
    }

    fun saveExportCopyToSafUri(filePath: String, destinationUri: Uri) {
        viewModelScope.launch {
            val ok = container.basicMediaExporter.copyExportToSafUri(filePath, destinationUri)
            if (ok) {
                showStudioNotification("Saved MP4 copy to chosen folder.", StudioNotificationType.SUCCESS)
            } else {
                showStudioNotification("Could not save MP4 to selected folder.", StudioNotificationType.WARNING)
            }
        }
    }

    val batchExportState: StateFlow<com.kimo.core.export.BatchExportState> =
        container.batchAspectAdaptExporter.state

    fun startBatchMp4Export(
        ratios: List<AspectRatioPreset>,
        baseProfile: ExportRenderProfile = ExportRenderProfile()
    ) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val updated = current.copy(
            targetResolution = baseProfile.resolution,
            frameRateNumerator = baseProfile.fps.coerceIn(24, 120),
            exportSettings = baseProfile.toProjectExportSettings()
        )
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        persistProjectImmediately(updated)
        container.batchAspectAdaptExporter.startBatchExport(
            project = updated,
            ratios = ratios,
            baseProfile = baseProfile,
            missingAssetIds = _missingAssetIds.value,
            subtitleDisplayMode = _subtitleDisplayMode.value,
            scope = viewModelScope,
            onCompleteAll = { outputs ->
                showStudioNotification(
                    "Batch exported ${outputs.size} aspect-adapted MP4s!",
                    StudioNotificationType.SUCCESS
                )
            }
        )
    }

    fun cancelBatchMp4Export() {
        container.batchAspectAdaptExporter.cancelBatchExport()
    }

    fun cancelMp4Export() {
        container.basicMediaExporter.cancelExport()
        container.batchAspectAdaptExporter.cancelBatchExport()
    }

    fun resetExportState() {
        container.basicMediaExporter.resetState()
        container.batchAspectAdaptExporter.resetState()
    }

    fun generateAiCutoutCover(customHeadline: String? = null, saveToGallery: Boolean = false) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        activeCanvasAiJob?.cancel()
        activeCanvasAiJob = viewModelScope.launch {
            _canvasAiOverlayState.value = com.kimo.features.studio.CanvasAiOverlayState(
                isWorking = true,
                title = "AI Cutout Cover Studio",
                statusHint = "Scanning sharpest expressive frames…",
                canCancel = true
            )
            try {
                val result = container.aiThumbnailGenerator.generateCover(
                    project = current,
                    customHeadline = customHeadline,
                    useGeminiHeadline = true,
                    saveToGallery = saveToGallery,
                    onStatusUpdate = { status ->
                        _canvasAiOverlayState.value = _canvasAiOverlayState.value.copy(statusHint = status)
                    }
                )
                if (result == null) {
                    showStudioNotification(
                        "Add at least one video or image clip before generating an AI cover.",
                        StudioNotificationType.WARNING
                    )
                    return@launch
                }
                container.projectRepository.updateProjectThumbnail(current.id, result.filePath, isExportThumbnail = true)
                container.projectRepository.updateProjectThumbnail(current.id, result.filePath, isExportThumbnail = false)
                val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: current
                val updated = latest.copy(
                    exportThumbnailPath = result.filePath,
                    projectThumbnailPath = result.filePath,
                    coverTitle = result.headline,
                    coverFrameUs = result.bestFrameUs
                )
                _activeProjectState.value = ProjectLoadState.Ready(updated)
                persistProjectImmediately(updated)
                container.cloudSyncCoordinator.pushProjectSummary(updated)
                val galleryNote = if (result.savedToGallery) " • Saved to Gallery" else ""
                showStudioNotification(
                    "AI Cutout Cover ready • ${result.scoreSummary}$galleryNote",
                    StudioNotificationType.SUCCESS
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showStudioNotification(
                    e.localizedMessage ?: "Could not generate AI cutout cover.",
                    StudioNotificationType.WARNING
                )
            } finally {
                _canvasAiOverlayState.value = com.kimo.features.studio.CanvasAiOverlayState()
            }
        }
    }

    fun saveLastExportToGallery(filePath: String) {
        val project = (_activeProjectState.value as? ProjectLoadState.Ready)?.project
        val displayName = (project?.name ?: "kimo_export").replace(Regex("[^A-Za-z0-9_-]"), "_")
        viewModelScope.launch {
            val savedUri = container.basicMediaExporter.saveExportToGallery(filePath, displayName)
            if (savedUri != null) {
                if (project != null) {
                    container.projectRepository.markExported(project.id)
                    val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project
                    if (latest != null && latest.id == project.id) {
                        _activeProjectState.value = ProjectLoadState.Ready(
                            latest.copy(status = com.kimo.core.model.ProjectStatus.EXPORTED)
                        )
                    }
                }
                showStudioNotification("Saved MP4 to Movies/Kimo Editor.", StudioNotificationType.SUCCESS)
            } else {
                showStudioNotification("Could not save MP4 to device gallery.", StudioNotificationType.WARNING)
            }
        }
    }

    fun buildShareExportIntent(filePath: String): Intent? {
        return container.basicMediaExporter.buildShareIntent(filePath)
    }

    fun toggleProjectFavorite(projectId: String) {
        viewModelScope.launch {
            val nextFav = container.projectRepository.toggleFavorite(projectId)
            val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project
            if (current != null && current.id == projectId) {
                _activeProjectState.value = ProjectLoadState.Ready(current.copy(isFavorite = nextFav))
            }
        }
    }

    fun saveThumbnailForProject(projectId: String, filePath: String, isExportThumbnail: Boolean) {
        viewModelScope.launch {
            container.projectRepository.updateProjectThumbnail(
                projectId = projectId,
                thumbnailFilePath = filePath,
                isExportThumbnail = isExportThumbnail
            )
            val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project
            if (current != null && current.id == projectId) {
                val next = if (isExportThumbnail) {
                    current.copy(exportThumbnailPath = filePath)
                } else {
                    current.copy(projectThumbnailPath = filePath)
                }
                _activeProjectState.value = ProjectLoadState.Ready(next)
            }
            showStudioNotification(
                if (isExportThumbnail) "Saved Video Export Cover!" else "Updated Project Card Thumbnail!",
                StudioNotificationType.SUCCESS
            )
        }
    }

    suspend fun captureTimelineFrameForThumbnail(project: EditorProject, playheadUs: Long): String? {
        return com.kimo.core.thumbnail.ThumbnailStudioEngine.captureTimelineFrameToFile(
            context = container.appContext,
            project = project,
            playheadUs = playheadUs
        )
    }

    fun captureAndSetProjectCover(playheadUs: Long) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        viewModelScope.launch {
            val capturedPath = withContext(Dispatchers.IO) {
                com.kimo.core.thumbnail.ThumbnailStudioEngine.captureTimelineFrameToFile(
                    context = container.appContext,
                    project = current,
                    playheadUs = playheadUs
                )
            }
            if (capturedPath.isNullOrBlank()) {
                showStudioNotification("Could not capture frame.", StudioNotificationType.WARNING)
                return@launch
            }
            container.projectRepository.updateProjectThumbnail(current.id, capturedPath, isExportThumbnail = true)
            container.projectRepository.updateProjectThumbnail(current.id, capturedPath, isExportThumbnail = false)
            val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project
            if (latest != null && latest.id == current.id) {
                val updated = latest.copy(
                    exportThumbnailPath = capturedPath,
                    projectThumbnailPath = capturedPath,
                    updatedAt = System.currentTimeMillis()
                )
                _activeProjectState.value = ProjectLoadState.Ready(updated)
            }
            showStudioNotification("Cover updated", StudioNotificationType.SUCCESS)
        }
    }

    fun importGalleryImageAsProjectCover(uri: Uri) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        viewModelScope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(container.appContext.filesDir, "thumbnails").apply { mkdirs() }
                    val dest = File(dir, "cover_${current.id}_${System.currentTimeMillis()}.jpg")
                    container.appContext.contentResolver.openInputStream(uri)?.use { input ->
                        dest.outputStream().use { output -> input.copyTo(output) }
                    }
                    if (dest.exists() && dest.length() > 0L) dest.absolutePath else null
                }.getOrNull()
            }
            if (savedPath.isNullOrBlank()) {
                showStudioNotification("Could not load cover photo.", StudioNotificationType.WARNING)
                return@launch
            }
            container.projectRepository.updateProjectThumbnail(current.id, savedPath, isExportThumbnail = true)
            container.projectRepository.updateProjectThumbnail(current.id, savedPath, isExportThumbnail = false)
            val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project
            if (latest != null && latest.id == current.id) {
                val updated = latest.copy(
                    exportThumbnailPath = savedPath,
                    projectThumbnailPath = savedPath,
                    updatedAt = System.currentTimeMillis()
                )
                _activeProjectState.value = ProjectLoadState.Ready(updated)
            }
            showStudioNotification("Cover updated", StudioNotificationType.SUCCESS)
        }
    }

    fun updateProjectCoverMetadata(
        title: String,
        styleId: String,
        accentColorHex: Long,
        frameUs: Long
    ) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val updated = current.copy(
            coverTitle = title.trim(),
            coverStyleId = styleId.ifBlank { "minimal" },
            coverAccentColorHex = accentColorHex,
            coverFrameUs = frameUs.coerceAtLeast(0L),
            updatedAt = System.currentTimeMillis()
        )
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        viewModelScope.launch {
            container.projectRepository.saveProject(updated)
        }
    }

    fun bakeAndSaveStyledCover(
        title: String,
        styleId: String,
        accentColorHex: Long,
        frameUs: Long,
        useScrubbedVideoFrame: Boolean,
        includeBrandLogo: Boolean,
        alsoSaveToGallery: Boolean
    ) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        val activeBrand = if (current.brandKit == BrandKitSpec()) {
            container.brandKitRepository.defaultBrandKit.value
        } else {
            current.brandKit
        }
        val autoAspect = com.kimo.core.thumbnail.ThumbnailStudioEngine.resolveVideoAutoAspect(current)

        viewModelScope.launch {
            // Preserve custom gallery photo unless user explicitly scrubbed/tapped a video frame
            val existingCover = listOfNotNull(current.exportThumbnailPath, current.projectThumbnailPath)
                .firstOrNull { path -> path.isNotBlank() && File(path).exists() }

            val baseSourcePath = if (!useScrubbedVideoFrame && existingCover != null) {
                existingCover
            } else {
                withContext(Dispatchers.IO) {
                    com.kimo.core.thumbnail.ThumbnailStudioEngine.captureTimelineFrameToFile(
                        context = container.appContext,
                        project = current,
                        playheadUs = frameUs.coerceAtLeast(0L)
                    )
                } ?: existingCover
            }

            if (baseSourcePath.isNullOrBlank()) {
                showStudioNotification("Could not prepare a cover frame for this project.", StudioNotificationType.WARNING)
                return@launch
            }

            val trimmedTitle = title.trim()
            val normalizedStyle = styleId.ifBlank { "minimal" }
            val bakedPath = com.kimo.core.thumbnail.ThumbnailStudioEngine.renderStyledCoverFromSource(
                context = container.appContext,
                projectId = current.id,
                sourceImagePath = baseSourcePath,
                width = autoAspect.width,
                height = autoAspect.height,
                title = trimmedTitle,
                styleId = normalizedStyle,
                accentColorHex = accentColorHex,
                fontKey = activeBrand.fontKey,
                brandKit = activeBrand,
                includeBrandLogo = includeBrandLogo,
                alsoSaveToGallery = alsoSaveToGallery
            ) ?: baseSourcePath

            container.projectRepository.updateProjectThumbnail(current.id, bakedPath, isExportThumbnail = true)
            container.projectRepository.updateProjectThumbnail(current.id, bakedPath, isExportThumbnail = false)
            val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project
            if (latest != null && latest.id == current.id) {
                val updated = latest.copy(
                    exportThumbnailPath = bakedPath,
                    projectThumbnailPath = bakedPath,
                    coverTitle = trimmedTitle,
                    coverStyleId = normalizedStyle,
                    coverAccentColorHex = accentColorHex,
                    coverFrameUs = frameUs.coerceAtLeast(0L),
                    updatedAt = System.currentTimeMillis()
                )
                _activeProjectState.value = ProjectLoadState.Ready(updated)
                container.projectRepository.saveProject(updated)
            }
            val msg = if (alsoSaveToGallery) {
                "Cover saved (${autoAspect.aspectLabel}) & exported to Gallery!"
            } else {
                "Styled cover saved (${autoAspect.aspectLabel})!"
            }
            showStudioNotification(msg, StudioNotificationType.SUCCESS)
        }
    }

    suspend fun suggestCoverHooksForProject(project: EditorProject): List<String> {
        val transcript = project.subtitles
            .take(12)
            .joinToString(" ") { it.originalText.trim() }
            .ifBlank { project.notes.trim() }
        val activeBrand = if (project.brandKit == BrandKitSpec()) {
            container.brandKitRepository.defaultBrandKit.value
        } else {
            project.brandKit
        }
        return container.kimoGeminiGateway.suggestCoverHeadlines(
            projectName = project.name,
            transcriptExcerpt = transcript,
            brandName = activeBrand.brandName
        )
    }

    fun addOrUpdateDoodleClip(
        doodleSpec: com.kimo.core.model.DoodleLayerSpec,
        playheadUs: Long,
        targetClipId: String? = null
    ) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        if (doodleSpec.strokes.isEmpty()) return
        commandStack.pushBeforeEdit(current, "Animated Doodle")
        syncUndoRedoFlags()

        val existingGraphicTrack = current.tracks.firstOrNull { it.type == TrackType.GRAPHIC }
        val doodleTrackId = existingGraphicTrack?.id ?: "track_doodle_${UUID.randomUUID().toString().take(6)}"
        val defaultDurationUs = 4_000_000L

        val updatedTracks = if (targetClipId != null && current.tracks.any { t -> t.clips.any { it.id == targetClipId } }) {
            current.tracks.map { track ->
                track.copy(
                    clips = track.clips.map { clip ->
                        if (clip.id == targetClipId) {
                            clip.copy(
                                label = "Doodle • ${doodleSpec.animation.label}",
                                doodleSpec = doodleSpec
                            )
                        } else clip
                    }
                )
            }
        } else {
            val newClipId = "clip_doodle_${UUID.randomUUID().toString().take(8)}"
            val newClip = EditorClip(
                id = newClipId,
                assetId = "doodle_inline_$newClipId",
                label = "Doodle • ${doodleSpec.animation.label}",
                timelineStartUs = playheadUs.coerceAtLeast(0L),
                sourceStartUs = 0L,
                sourceEndUs = defaultDurationUs,
                doodleSpec = doodleSpec
            )
            if (existingGraphicTrack != null) {
                current.tracks.map { track ->
                    if (track.id == existingGraphicTrack.id) {
                        track.copy(clips = (track.clips + newClip).sortedBy { it.timelineStartUs })
                    } else track
                }
            } else {
                current.tracks + EditorTrack(
                    id = doodleTrackId,
                    name = "Doodles",
                    type = TrackType.GRAPHIC,
                    clips = listOf(newClip)
                )
            }
        }

        val resolvedDurationUs = updatedTracks
            .flatMap { it.clips }
            .maxOfOrNull { it.timelineStartUs + TimelineEngine.clipDurationUs(it) }
            ?.coerceAtLeast(current.durationUs) ?: current.durationUs

        val updated = current.copy(
            tracks = updatedTracks,
            durationUs = resolvedDurationUs,
            updatedAt = System.currentTimeMillis()
        )
        _activeProjectState.value = ProjectLoadState.Ready(updated)
        val createdOrUpdatedClip = updated.tracks
            .firstOrNull { it.id == doodleTrackId }
            ?.clips?.lastOrNull()
        if (createdOrUpdatedClip != null) {
            selectClip(doodleTrackId, createdOrUpdatedClip.id)
        }
        viewModelScope.launch {
            container.projectRepository.saveProject(updated)
        }
        showStudioNotification("Animated doodle added (${doodleSpec.animation.label})", StudioNotificationType.SUCCESS)
    }

    fun insertFreezeFrameAtPlayhead(playheadUs: Long, durationUs: Long = 2_500_000L) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        viewModelScope.launch {
            val capturedPath = withContext(Dispatchers.IO) {
                com.kimo.core.thumbnail.ThumbnailStudioEngine.captureTimelineFrameToFile(
                    context = container.appContext,
                    project = current,
                    playheadUs = playheadUs
                )
            }
            if (capturedPath.isNullOrBlank()) {
                showStudioNotification("No video frame to freeze.", StudioNotificationType.WARNING)
                return@launch
            }
            val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return@launch
            val videoTrack = latest.tracks.firstOrNull { it.type == TrackType.VIDEO } ?: return@launch
            if (videoTrack.locked) {
                showStudioNotification("Unlock video track first.", StudioNotificationType.WARNING)
                return@launch
            }
            commandStack.pushBeforeEdit(latest, "Freeze Frame")
            syncUndoRedoFlags()

            val freezeAssetId = "freeze_${UUID.randomUUID().toString().take(8)}"
            val freezeClipId = "clip_freeze_${UUID.randomUUID().toString().take(8)}"
            val freezeFile = File(capturedPath)
            val freezeAsset = MediaAsset(
                id = freezeAssetId,
                uri = Uri.fromFile(freezeFile).toString(),
                displayName = "Freeze",
                mediaType = MediaType.IMAGE,
                durationUs = durationUs,
                width = latest.width,
                height = latest.height,
                localPath = freezeFile.absolutePath
            )

            val insertAt = playheadUs.coerceAtLeast(0L)
            val updatedClips = mutableListOf<EditorClip>()
            val freezeClip = EditorClip(
                id = freezeClipId,
                assetId = freezeAssetId,
                label = "Freeze",
                timelineStartUs = insertAt,
                sourceStartUs = 0L,
                sourceEndUs = durationUs,
                speed = 1f,
                isFreezeFrame = true
            )

            var inserted = false
            videoTrack.clips.sortedBy { it.timelineStartUs }.forEach { clip ->
                val clipDur = TimelineEngine.clipDurationUs(clip)
                val clipEnd = clip.timelineStartUs + clipDur
                when {
                    clipEnd <= insertAt -> {
                        updatedClips.add(clip)
                    }
                    insertAt > clip.timelineStartUs + 150_000L && insertAt < clipEnd - 150_000L -> {
                        val splitOffsetSrc = ((insertAt - clip.timelineStartUs) * clip.speed).toLong()
                        val leftClip = clip.copy(
                            sourceEndUs = (clip.sourceStartUs + splitOffsetSrc).coerceAtLeast(clip.sourceStartUs + 100_000L)
                        )
                        val rightClip = clip.copy(
                            id = "clip_${UUID.randomUUID().toString().take(8)}",
                            timelineStartUs = insertAt + durationUs,
                            sourceStartUs = leftClip.sourceEndUs
                        )
                        updatedClips.add(leftClip)
                        if (!inserted) {
                            updatedClips.add(freezeClip)
                            inserted = true
                        }
                        updatedClips.add(rightClip)
                    }
                    else -> {
                        if (!inserted) {
                            updatedClips.add(freezeClip)
                            inserted = true
                        }
                        updatedClips.add(clip.copy(timelineStartUs = clip.timelineStartUs + durationUs))
                    }
                }
            }
            if (!inserted) {
                updatedClips.add(freezeClip)
            }

            val updatedTracks = latest.tracks.map { track ->
                if (track.id == videoTrack.id) {
                    track.copy(clips = updatedClips.sortedBy { it.timelineStartUs })
                } else {
                    track
                }
            }
            val baseNext = latest.copy(
                assets = latest.assets + freezeAsset,
                tracks = updatedTracks,
                updatedAt = System.currentTimeMillis()
            )
            val next = baseNext.copy(durationUs = TimelineEngine.computeProjectDurationUs(baseNext))
            _activeProjectState.value = ProjectLoadState.Ready(next)
            _selectedTrackId.value = videoTrack.id
            _selectedClipId.value = freezeClipId
            _thumbnailsByAssetId.update { it + (freezeAssetId to listOf(freezeFile.absolutePath)) }
            persistProjectImmediately(next)
            showStudioNotification("Freeze frame added", StudioNotificationType.SUCCESS)
        }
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

    fun branchProjectCutB(projectId: String) {
        viewModelScope.launch {
            val orig = container.projectRepository.loadProject(projectId)
            val copy = container.projectRepository.duplicateProject(projectId)
            if (copy != null && orig != null) {
                val baseName = orig.name.removeSuffix(" — Cut B").removeSuffix(" (Copy)").trim()
                container.projectRepository.renameProject(copy.id, "$baseName — Cut B")
                showStudioNotification("Created branch \"$baseName — Cut B\".", StudioNotificationType.SUCCESS)
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            val existing = container.projectRepository.loadProject(projectId)
            val assetPaths = existing?.assets?.mapNotNull { it.localPath }.orEmpty()
            val projectName = existing?.name.orEmpty()
            container.projectRepository.deleteProject(projectId)
            container.cameraStudioRepository.purgeForDeletedProject(
                projectId = projectId,
                assetPaths = assetPaths,
                projectName = projectName
            )
            val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project
            if (current != null && current.id == projectId) {
                _activeProjectState.value = ProjectLoadState.Idle
            }
            showStudioNotification("Project deleted and synced.", StudioNotificationType.INFO)
        }
    }

    fun deleteProjects(projectIds: Set<String>) {
        if (projectIds.isEmpty()) return
        viewModelScope.launch {
            val activeId = (_activeProjectState.value as? ProjectLoadState.Ready)?.project?.id
            projectIds.forEach { projectId ->
                val existing = container.projectRepository.loadProject(projectId)
                val assetPaths = existing?.assets?.mapNotNull { it.localPath }.orEmpty()
                val projectName = existing?.name.orEmpty()
                container.projectRepository.deleteProject(projectId)
                container.cameraStudioRepository.purgeForDeletedProject(
                    projectId = projectId,
                    assetPaths = assetPaths,
                    projectName = projectName
                )
            }
            if (activeId != null && activeId in projectIds) {
                _activeProjectState.value = ProjectLoadState.Idle
            }
            showStudioNotification(
                "Deleted ${projectIds.size} project${if (projectIds.size == 1) "" else "s"}.",
                StudioNotificationType.INFO
            )
        }
    }

    fun duplicateProjects(projectIds: Set<String>) {
        if (projectIds.isEmpty()) return
        viewModelScope.launch {
            projectIds.forEach { projectId ->
                container.projectRepository.duplicateProject(projectId)
            }
            showStudioNotification(
                "Duplicated ${projectIds.size} project${if (projectIds.size == 1) "" else "s"}.",
                StudioNotificationType.SUCCESS
            )
        }
    }

    fun toggleFavoriteProjects(projectIds: Set<String>) {
        if (projectIds.isEmpty()) return
        viewModelScope.launch {
            val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project
            projectIds.forEach { projectId ->
                val nextFav = container.projectRepository.toggleFavorite(projectId)
                if (current != null && current.id == projectId) {
                    _activeProjectState.value = ProjectLoadState.Ready(current.copy(isFavorite = nextFav))
                }
            }
            showStudioNotification(
                "Updated pin state for ${projectIds.size} project${if (projectIds.size == 1) "" else "s"}.",
                StudioNotificationType.SUCCESS
            )
        }
    }

    fun setProjectFolder(projectId: String, folderName: String) {
        viewModelScope.launch {
            container.projectRepository.setProjectFolder(projectId, folderName)
            val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project
            if (current != null && current.id == projectId) {
                _activeProjectState.value = ProjectLoadState.Ready(current.copy(folderName = folderName.trim()))
            }
            val label = folderName.trim().ifBlank { "All Projects" }
            showStudioNotification("Moved to $label.", StudioNotificationType.SUCCESS)
        }
    }

    fun saveProjectCheckpoint(label: String) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        viewModelScope.launch {
            val saved = container.projectRecoveryManager.saveCheckpoint(current, label)
            _projectCheckpoints.value = container.projectRecoveryManager.listCheckpoints(current.id)
            showStudioNotification("Saved checkpoint \"${saved.label}\".", StudioNotificationType.SUCCESS)
        }
    }

    fun restoreProjectCheckpoint(checkpointId: String) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        viewModelScope.launch {
            val checkpoint = container.projectRecoveryManager.restoreCheckpoint(current.id, checkpointId)
                ?: return@launch
            commandStack.pushBeforeEdit(current, "Before Restore: ${checkpoint.label}")
            syncUndoRedoFlags()
            val restored = container.projectRepository.migrateIfNeeded(checkpoint.project)
            _activeProjectState.value = ProjectLoadState.Ready(restored)
            pruneStaleTimelineSelection(restored)
            refreshAssetsAndThumbnails(restored)
            scheduleAudioExtractionAndWaveforms(restored.id)
            persistProjectImmediately(restored)
            showStudioNotification("Restored \"${checkpoint.label}\".", StudioNotificationType.SUCCESS)
        }
    }

    fun deleteProjectCheckpoint(checkpointId: String) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        viewModelScope.launch {
            container.projectRecoveryManager.deleteCheckpoint(current.id, checkpointId)
            _projectCheckpoints.value = container.projectRecoveryManager.listCheckpoints(current.id)
        }
    }

    fun forkProjectFromCheckpoint(
        checkpointId: String,
        onForked: (String) -> Unit = {}
    ) {
        val current = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: return
        viewModelScope.launch {
            val checkpoint = container.projectRecoveryManager.restoreCheckpoint(current.id, checkpointId)
                ?: return@launch
            val forked = container.projectRepository.forkProjectFromSnapshot(
                snapshot = checkpoint.project,
                forkLabel = checkpoint.label
            )
            showStudioNotification("Branched \"${forked.name}\".", StudioNotificationType.SUCCESS)
            onForked(forked.id)
        }
    }

    fun exportProjectBackupToUri(projectId: String, destinationUri: Uri) {
        viewModelScope.launch {
            val backupJson = container.projectRepository.exportProjectBackupJson(projectId)
            if (backupJson == null) {
                showStudioNotification("Unable to read project for backup.", StudioNotificationType.WARNING)
                return@launch
            }
            val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    container.appContext.contentResolver.openOutputStream(destinationUri)?.use { out ->
                        out.write(backupJson.toByteArray(Charsets.UTF_8))
                        true
                    } ?: false
                }.getOrDefault(false)
            }
            if (ok) {
                showStudioNotification("Project backup saved (.kimo.json).", StudioNotificationType.SUCCESS)
            } else {
                showStudioNotification("Could not write project backup file.", StudioNotificationType.WARNING)
            }
        }
    }

    fun importProjectBackupFromUri(sourceUri: Uri, onImported: (String) -> Unit = {}) {
        viewModelScope.launch {
            val rawJson = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    container.appContext.contentResolver.openInputStream(sourceUri)?.bufferedReader()?.use {
                        it.readText()
                    }
                }.getOrNull()
            }
            if (rawJson.isNullOrBlank()) {
                showStudioNotification("Selected backup file could not be read.", StudioNotificationType.WARNING)
                return@launch
            }
            val imported = container.projectRepository.importProjectBackupJson(rawJson)
            if (imported != null) {
                showStudioNotification("Imported \"${imported.name}\".", StudioNotificationType.SUCCESS)
                onImported(imported.id)
            } else {
                showStudioNotification("Invalid or unsupported project backup file.", StudioNotificationType.WARNING)
            }
        }
    }

    suspend fun refreshWorkspaceData() {
        refreshModelStorageStats()
        kotlinx.coroutines.delay(260L)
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
            if (success && spec.category == ModelCategory.SPEECH_TO_TEXT) {
                setSelectedAsrModelId(spec.id)
            } else if (success && spec.category == ModelCategory.VISION && settings.value.selectedVisionModelId == null) {
                setSelectedVisionModelId(spec.id)
            }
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

    private fun isModelPresentOnDisk(modelId: String): Boolean {
        val spec = modelCatalog.firstOrNull { it.id == modelId }
        if (spec != null) {
            if (container.modelDownloadManager.getInstalledModelDir(spec) != null) return true
            val dir = java.io.File(container.storageLayout.modelsDir, spec.id)
            if (spec.category == ModelCategory.SPEECH_TO_TEXT &&
                com.kimo.core.asr.OnnxWhisperAsrRuntime.hasPartialEncoderWithoutCompanions(dir)
            ) {
                return true
            }
            return false
        }
        return container.modelDownloadManager.getInstalledModelDirById(modelId) != null
    }

    fun isModelInstalled(modelId: String): Boolean {
        val installedInDb = modelStates.value.any {
            it.id == modelId && it.installStatus == ModelInstallStatus.INSTALLED.name
        }
        return installedInDb || isModelPresentOnDisk(modelId)
    }

    fun selectedAsrModelSpec(): LocalModelSpec? {
        val id = settings.value.selectedAsrModelId
        if (!id.isNullOrBlank()) {
            val explicitlySelected = modelCatalog.firstOrNull { it.id == id && it.category == ModelCategory.SPEECH_TO_TEXT }
            if (explicitlySelected != null && isModelInstalled(explicitlySelected.id)) {
                return explicitlySelected
            }
        }
        val speechSpecs = modelCatalog.filter { it.category == ModelCategory.SPEECH_TO_TEXT }
        val preferredOrder = listOf(
            "oriserve_hinglish_apex_onnx",
            "oriserve_hinglish_swift_onnx",
            "whisper_small_multi_onnx",
            "whisper_tiny_multi_onnx",
            "whisper_tiny_en_onnx"
        )
        val ordered = preferredOrder.mapNotNull { pid -> speechSpecs.firstOrNull { it.id == pid } } +
            speechSpecs.filter { it.id !in preferredOrder }
        val installedFallback = ordered.firstOrNull { isModelInstalled(it.id) }
        if (installedFallback != null) return installedFallback
        return id?.let { selId -> speechSpecs.firstOrNull { it.id == selId } }
    }

    fun selectedVisionModelSpec(): LocalModelSpec? = selectedVisionModelSpecImpl()

    fun isSelectedAsrModelInstalled(): Boolean = isSelectedAsrModelInstalledImpl()

    fun isSelectedVisionModelInstalled(): Boolean = isSelectedVisionModelInstalledImpl()

    fun hasAnyAsrModelInstalled(): Boolean = hasAnyAsrModelInstalledImpl()

    fun hasTranslationModelInstalled(): Boolean = hasTranslationModelInstalledImpl()

    fun resolveAsrModelsForLanguage(language: AsrLanguage): List<LocalModelSpec> = resolveAsrModelsForLanguageImpl(language)

    fun openOnDemandModelPromptForAsr() = openOnDemandModelPromptForAsrImpl()

    fun openOnDemandModelPromptForVision() = openOnDemandModelPromptForVisionImpl()

    fun openOnDemandModelPromptForTranslation() = openOnDemandModelPromptForTranslationImpl()

    fun dismissOnDemandModelPrompt() = dismissOnDemandModelPromptImpl()

    fun verifyModel(spec: LocalModelSpec) = verifyModelImpl(spec)

    // --- M5 Hybrid Media Analysis (Local Offline + Optional Gemini 3.8 Flash Fallback) ---

    fun setAiAnalysisMode(mode: AiAnalysisMode) = setAiAnalysisModeImpl(mode)

    fun clearAiAnalysis() = clearAiAnalysisImpl()

    fun analyzeSelectedOrFirstAsset(forceRefresh: Boolean = false) = analyzeSelectedOrFirstAssetImpl(forceRefresh)

    fun cancelCanvasAiJob() = cancelCanvasAiJobImpl()

    fun updateProjectDepthTypography(spec: com.kimo.core.model.DepthTypographySpec) = updateProjectDepthTypographyImpl(spec)

    fun disableProjectDepthTypographyItems(ids: Set<String>) = disableProjectDepthTypographyItemsImpl(ids)

    fun addProjectDepthTypography(spec: com.kimo.core.model.DepthTypographySpec): String? = addProjectDepthTypographyImpl(spec)

    fun removeProjectDepthTypography(id: String) = removeProjectDepthTypographyImpl(id)

    fun updateProjectVisualElements(
        elements: List<com.kimo.core.visualelements.VisualElement>,
        label: String = "Updated props"
    ) = updateProjectVisualElementsImpl(elements, label)

    internal val _lastAutonomousAiReport = MutableStateFlow<com.kimo.core.ai.AutonomousAiEditReport?>(null)
    val lastAutonomousAiReport: StateFlow<com.kimo.core.ai.AutonomousAiEditReport?> = _lastAutonomousAiReport.asStateFlow()

    fun runAutonomousAiEditPipeline(options: com.kimo.core.ai.AiAutoEditOptions) = runAutonomousAiEditPipelineImpl(options)

    fun runCanvasAiEditDirector(prompt: String) = runCanvasAiEditDirectorImpl(prompt)

    fun aiStyleDepthTypography() = aiStyleDepthTypographyImpl()

    /**
     * AI Beat-Sync & Auto-Pacing: extracts real audio beat peaks, asks Gemini to plan beat-aligned
     * transitions, speed ramp accents, motion preset, and behind-subject reveal timing, and commits
     * everything in one undoable snapshot while showing the Gemini Dotted-Sheet Shimmer overlay.
     */
    fun runAiBeatSyncAutoPace() = runAiBeatSyncAutoPaceImpl()

    /**
     * Smart AI B-Roll & Punch-In Director: reads timed subtitles/notes and unused media library
     * assets, streams a Gemini retention plan, and inserts smooth zoom punch-in keyframes,
     * editorial text callout overlays, and B-roll cutaways in a single undoable snapshot.
     */
    fun runAiBrollAndPunchInDirector() = runAiBrollAndPunchInDirectorImpl()

    /**
     * Saves the active project's behind-subject typography, color grade, motion look, and subtitle
     * style as a reusable custom template in the 9:16 stacked Templates carousel.
     */
    fun saveActiveProjectAsCustomTemplate(name: String) = saveActiveProjectAsCustomTemplateImpl(name)

    fun deleteCustomTemplate(presetId: String) = deleteCustomTemplateImpl(presetId)

    fun aiPolishCaptions() = aiPolishCaptionsImpl()

    fun generateScriptFromStickyNotes(
        notes: List<String>,
        onDone: (String?) -> Unit
    ) = generateScriptFromStickyNotesImpl(notes, onDone)

    internal fun extractCanvasPreviewBitmaps(project: EditorProject, maxFrames: Int): List<android.graphics.Bitmap> = extractCanvasPreviewBitmapsImpl(project, maxFrames)

    internal fun scaleBitmapForGemini(src: android.graphics.Bitmap, maxEdge: Int = 512): android.graphics.Bitmap = scaleBitmapForGeminiImpl(src, maxEdge)

    private fun parseHexColorOrDefault(hex: String, fallback: Long): Long {
        val clean = hex.trim().removePrefix("#")
        return runCatching {
            when (clean.length) {
                6 -> (0xFF000000L or clean.toLong(16))
                8 -> clean.toLong(16)
                else -> fallback
            }
        }.getOrDefault(fallback)
    }

    internal fun mapSuggestionToDepthTypographySpec(
        s: com.kimo.core.ai.DepthTypographySuggestion
    ): com.kimo.core.model.DepthTypographySpec {
        val anim = runCatching {
            com.kimo.core.model.DepthRevealAnimation.valueOf(s.revealStyle)
        }.getOrDefault(com.kimo.core.model.DepthRevealAnimation.RISE_BEHIND)
        return com.kimo.core.model.DepthTypographySpec(
            enabled = true,
            headline = s.headline.trim().ifBlank { "MAKE IT COUNT" }.uppercase(),
            kicker = s.kicker.trim().uppercase(),
            fontId = s.fontId.trim().lowercase().ifBlank { "anton" },
            revealAnimation = anim,
            primaryColorHex = parseHexColorOrDefault(s.primaryColorHex, 0xFFFFFFFFL),
            accentColorHex = parseHexColorOrDefault(s.accentColorHex, 0xFF60A5FAL),
            verticalBias = s.verticalBias.toFloat().coerceIn(0.14f, 0.72f),
            scaleFactor = s.scaleFactor.toFloat().coerceIn(0.75f, 1.45f),
            letterSpacingEm = s.letterSpacingEm.toFloat().coerceIn(-0.04f, 0.16f)
        )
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

    internal fun resolveSelectedOrFirstVisualClip(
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

    fun updateCaptionConfig(config: com.kimo.core.asr.CaptionGenerationConfig) {
        _captionConfig.value = config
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

        val config = _captionConfig.value
        val resolvedSources = when (
            val resolution = com.kimo.core.asr.MultiSourceCaptionEngine.resolveSources(
                project = current,
                selectedTrackId = _selectedTrackId.value,
                selectedClipId = _selectedClipId.value,
                target = config.sourceTarget
            )
        ) {
            is com.kimo.core.asr.CaptionSourceResolution.Empty -> {
                _asrUiState.value = AsrUiState.Error(resolution.reason)
                showStudioNotification(resolution.reason, StudioNotificationType.WARNING)
                return
            }
            is com.kimo.core.asr.CaptionSourceResolution.Resolved -> resolution.sources
        }

        val mode = _asrMode.value
        val language = _asrLanguage.value
        val resolvedAsrSpec = selectedAsrModelSpec()
        val selectedAsrId = resolvedAsrSpec?.id ?: settings.value.selectedAsrModelId
        val shrutiInstalled = isSelectedAsrModelInstalled()
        if (mode == AsrEngineMode.LOCAL_OFFLINE && !shrutiInstalled && current.notes.isBlank()) {
            val required = resolveAsrModelsForLanguage(language)
            val msg = if (selectedAsrId == null) {
                "No speech model selected. Pick Oriserve Hinglish, Whisper, or Indic ASR to generate captions."
            } else {
                "Download the selected offline speech model to generate captions."
            }
            _asrUiState.value = AsrUiState.ModelRequired(
                requiredModels = required,
                message = msg
            )
            _onDemandModelPrompt.value = OnDemandModelPrompt(
                title = "Speech Models",
                description = msg,
                requiredModels = required,
                selectedModelId = selectedAsrId,
                onSelectModel = ::setSelectedAsrModelId,
                continueLabel = "Generate",
                allowContinueWithoutModel = false,
                onContinue = { generateAutoSubtitles(forceRefresh = true) }
            )
            return
        }

        if (resolvedAsrSpec != null && settings.value.selectedAsrModelId != resolvedAsrSpec.id && isModelInstalled(resolvedAsrSpec.id)) {
            setSelectedAsrModelId(resolvedAsrSpec.id)
        }

        activeCanvasAiJob?.cancel()
        activeCanvasAiJob = viewModelScope.launch {
            _canvasAiOverlayState.value = com.kimo.features.studio.CanvasAiOverlayState(
                isWorking = true,
                title = if (mode == AsrEngineMode.GEMINI_ASSIST_WITH_LOCAL_FALLBACK) "Gemini Captions" else "Auto Captions",
                statusHint = "Transcribing speech & syncing cues…",
                canCancel = true
            )
            if (resolvedAsrSpec != null && resolvedAsrSpec.companionFiles.isNotEmpty()) {
                val packDir = java.io.File(container.storageLayout.modelsDir, resolvedAsrSpec.id)
                if (com.kimo.core.asr.OnnxWhisperAsrRuntime.hasPartialEncoderWithoutCompanions(packDir)) {
                    _asrUiState.value = AsrUiState.Transcribing(
                        "Completing ${resolvedAsrSpec.name} decoder & tokenizer files…"
                    )
                    container.modelDownloadManager.ensureMissingCompanionsInstalled(resolvedAsrSpec)
                }
            }
            _asrUiState.value = AsrUiState.Transcribing(
                if (mode == AsrEngineMode.GEMINI_ASSIST_WITH_LOCAL_FALLBACK) {
                    "Transcribing ${resolvedSources.size} clip(s) from ${config.sourceTarget.label} with Gemini Assist…"
                } else {
                    "Transcribing ${resolvedSources.size} clip(s) from ${config.sourceTarget.label} (${language.label}) offline…"
                }
            )
            try {
                val result = com.kimo.core.asr.MultiSourceCaptionEngine.generateMultiSourceCaptions(
                    context = container.appContext,
                    hybridAsrEngine = container.hybridAsrEngine,
                    sources = resolvedSources,
                    mode = mode,
                    language = language,
                    config = config,
                    scriptNotes = current.notes,
                    shrutiModelInstalled = shrutiInstalled,
                    preferredModelId = selectedAsrId,
                    forceRefresh = forceRefresh
                )
                val latest = (_activeProjectState.value as? ProjectLoadState.Ready)?.project ?: current
                val updated = SubtitleFormatter.syncSubtitlesToProject(latest, result.cues)
                commandStack.pushBeforeEdit(latest)
                syncUndoRedoFlags()
                _activeProjectState.value = ProjectLoadState.Ready(updated)
                persistProjectImmediately(updated)
                _asrUiState.value = AsrUiState.Ready(result)
                showStudioNotification(
                    message = if (result.cues.isEmpty()) {
                        result.notice ?: "No caption lines found for ${config.sourceTarget.label}. Add script notes or switch to Gemini Assist."
                    } else {
                        "Added ${result.cues.size} synced caption cues from ${config.sourceTarget.label}."
                    },
                    type = if (result.cues.isEmpty()) StudioNotificationType.INFO else StudioNotificationType.SUCCESS
                )
            } catch (e: CancellationException) {
                _asrUiState.value = AsrUiState.Idle
                throw e
            } catch (e: Exception) {
                _asrUiState.value = AsrUiState.Error(
                    e.localizedMessage ?: "Auto subtitle generation failed."
                )
            } finally {
                _canvasAiOverlayState.value = com.kimo.features.studio.CanvasAiOverlayState()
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

    fun importSubtitleCues(imported: List<SubtitleCue>) = importSubtitleCuesImpl(imported)

    fun updateSubtitleCue(cueId: String, newText: String, startUs: Long, endUs: Long) = updateSubtitleCueImpl(cueId, newText, startUs, endUs)

    fun deleteSubtitleCue(cueId: String) = deleteSubtitleCueImpl(cueId)

    fun autoCutSilenceGaps(gaps: List<com.kimo.core.audio.SilenceGapInterval>) = autoCutSilenceGapsImpl(gaps)

    fun applySmartProjectEdit(updated: EditorProject, label: String) = applySmartProjectEditImpl(updated, label)

    fun replaceClipWithPickedUri(trackId: String?, clipId: String, uri: Uri) = replaceClipWithPickedUriImpl(trackId, clipId, uri)

    fun applyAutoEmojiToSubtitles(enable: Boolean) = applyAutoEmojiToSubtitlesImpl(enable)

    /**
     * Text-Based Video Editing: deleting a transcript sentence splits & ripple-removes that
     * exact [startUs, endUs] video & audio segment from the timeline and re-syncs all captions.
     */
    fun cutVideoSegmentBySubtitleCue(cueId: String) = cutVideoSegmentBySubtitleCueImpl(cueId)

    /**
     * Text-Based Video Editing: moving a sentence Up/Down reorders its video clip segment
     * with the neighboring sentence on the primary video track and updates cue timestamps cleanly.
     */
    fun reorderVideoSegmentBySubtitleCue(cueId: String, moveUp: Boolean) = reorderVideoSegmentBySubtitleCueImpl(cueId, moveUp)

    // --- M7 Offline Translation & Bilingual Subtitle Sync ---

    fun setTranslationMode(mode: TranslationEngineMode) = setTranslationModeImpl(mode)

    fun setTargetTranslationLanguage(language: TranslationLanguage) = setTargetTranslationLanguageImpl(language)

    fun setSubtitleDisplayMode(mode: SubtitleDisplayMode) = setSubtitleDisplayModeImpl(mode)

    fun translateProjectSubtitles(forceRefresh: Boolean = false) = translateProjectSubtitlesImpl(forceRefresh)

    fun updateSubtitleCueTranslation(cueId: String, translatedText: String?) = updateSubtitleCueTranslationImpl(cueId, translatedText)

    fun clearSubtitleTranslations() = clearSubtitleTranslationsImpl()

    // --- M8 Subtitle Studio Styling & Burn-in ---

    fun updateSubtitleStyle(style: SubtitleStyleSpec) = updateSubtitleStyleImpl(style)

    fun applySubtitlePreset(preset: SubtitleTemplatePreset) = applySubtitlePresetImpl(preset)

    // --- M9 Auto Noise Clean DSP, Multi-Track Audio Mixer & Offline TTS Voiceover ---

    fun updateActiveProjectAudioEnhancement(
        spec: AudioEnhancementSpec,
        applyOnlyToSelectedClip: Boolean = true
    ) = updateActiveProjectAudioEnhancementImpl(spec, applyOnlyToSelectedClip)

    fun startLiveVoiceoverRecording() = startLiveVoiceoverRecordingImpl()

    fun pauseLiveVoiceoverRecording() = pauseLiveVoiceoverRecordingImpl()

    fun resumeLiveVoiceoverRecording() = resumeLiveVoiceoverRecordingImpl()

    fun stopLiveVoiceoverRecording() = stopLiveVoiceoverRecordingImpl()

    fun toggleLiveVoiceoverPreview() = toggleLiveVoiceoverPreviewImpl()

    fun discardLiveVoiceoverRecording() = discardLiveVoiceoverRecordingImpl()

    fun saveRecordedVoiceoverToTimeline(
        startUs: Long,
        autoDuckBackground: Boolean,
        enhancements: AudioEnhancementSpec
    ) = saveRecordedVoiceoverToTimelineImpl(startUs, autoDuckBackground, enhancements)

    fun captureNoiseProfileForActiveAudio() = captureNoiseProfileForActiveAudioImpl()

    fun resetAudioDenoiseSpec() = resetAudioDenoiseSpecImpl()

    fun updateTrackVolume(trackId: String, volume: Float) = updateTrackVolumeImpl(trackId, volume)

    fun generateOfflineVoiceover(
        scriptText: String,
        language: VoiceoverLanguage,
        speechRate: Float,
        pitch: Float,
        startUs: Long,
        autoDuckBackground: Boolean,
        voiceProfile: VoiceCharacterPreset = VoiceCharacterPreset.NATURAL
    ) = generateOfflineVoiceoverImpl(scriptText, language, speechRate, pitch, startUs, autoDuckBackground, voiceProfile)

    fun analyzeFillersForProject(
        sourceTarget: com.kimo.core.asr.CaptionSourceTarget,
        mode: com.kimo.core.asr.FillerRemovalMode,
        customWordsRaw: String,
        minPauseMs: Long
    ) = analyzeFillersForProjectImpl(sourceTarget, mode, customWordsRaw, minPauseMs)

    fun toggleFillerCandidateAccepted(candidateId: String) = toggleFillerCandidateAcceptedImpl(candidateId)

    fun setAllFillerCandidatesAccepted(accepted: Boolean) = setAllFillerCandidatesAcceptedImpl(accepted)

    fun setPreserveMusicAndVoiceoverForFillers(preserve: Boolean) = setPreserveMusicAndVoiceoverForFillersImpl(preserve)

    fun applyAcceptedFillerCuts() = applyAcceptedFillerCutsImpl()

    fun undoAllFillerCuts() = undoAllFillerCutsImpl()

    fun addSoundLibraryItemToTimeline(
        item: com.kimo.core.audio.SoundLibraryItem,
        startUs: Long,
        replaceClipId: String? = null
    ) = addSoundLibraryItemToTimelineImpl(item, startUs, replaceClipId)

    fun updateSelectedClipImageDurationUs(newDurationUs: Long) = updateSelectedClipImageDurationUsImpl(newDurationUs)

    fun updateSelectedClipImageStyle(
        maskShape: ImageMaskShape,
        borderWidthDp: Float,
        borderColorHex: Long,
        backgroundColorHex: Long?,
        blendTintHex: Long?
    ) = updateSelectedClipImageStyleImpl(maskShape, borderWidthDp, borderColorHex, backgroundColorHex, blendTintHex)

    fun applyKenBurnsPresetToSelectedClip(preset: KenBurnsPreset) = applyKenBurnsPresetToSelectedClipImpl(preset)

    fun addStickerGraphicToTimeline(specId: String, insertAtUs: Long) = addStickerGraphicToTimelineImpl(specId, insertAtUs)

    fun addStudioAssetToTimeline(
        item: com.kimo.core.assets.StudioAssetItem,
        customization: com.kimo.core.assets.AssetStyleCustomization,
        insertAtUs: Long
    ) = addStudioAssetToTimelineImpl(item, customization, insertAtUs)

    // Settings updates
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { container.settingsRepository.setThemeMode(mode) }
    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setDynamicColorEnabled(enabled) }
    fun setAccentPalette(palette: AccentPalette) = viewModelScope.launch { container.settingsRepository.setAccentPalette(palette) }
    fun setCustomAccentArgb(argb: Long?) = viewModelScope.launch { container.settingsRepository.setCustomAccentArgb(argb) }
    fun setSelectedAsrModelId(modelId: String?) = setSelectedAsrModelIdImpl(modelId)
    fun setSelectedVisionModelId(modelId: String?) = setSelectedVisionModelIdImpl(modelId)
    fun setDefaultAspectRatio(aspect: AspectRatioPreset) = viewModelScope.launch { container.settingsRepository.setDefaultAspectRatio(aspect) }
    fun setDefaultResolution(res: ExportResolution) = viewModelScope.launch { container.settingsRepository.setDefaultResolution(res) }
    fun setDefaultFps(fps: Int) = viewModelScope.launch { container.settingsRepository.setDefaultFps(fps) }
    fun setDefaultNoiseCleanEnabled(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setDefaultNoiseCleanEnabled(enabled) }
    fun setDefaultNoiseCleanPreset(preset: NoiseCleanPreset) = viewModelScope.launch { container.settingsRepository.setDefaultNoiseCleanPreset(preset) }
    fun setTimelineSnapEnabled(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setTimelineSnapEnabled(enabled) }
    fun setTimelineHeightFraction(fraction: Float) = viewModelScope.launch { container.settingsRepository.setTimelineHeightFraction(fraction) }
    fun setHapticsEnabled(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setHapticsEnabled(enabled) }
    fun setReducedMotion(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setReducedMotion(enabled) }
    fun setWifiOnlyDownloads(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setWifiOnlyDownloads(enabled) }
    fun setCameraSoundsEnabled(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setCameraSoundsEnabled(enabled) }
    fun setCameraZoomSoundEnabled(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setCameraZoomSoundEnabled(enabled) }
    fun setCameraShutterSoundEnabled(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setCameraShutterSoundEnabled(enabled) }
    fun setCameraRecordSoundEnabled(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setCameraRecordSoundEnabled(enabled) }
    fun setCameraCountdownSoundEnabled(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setCameraCountdownSoundEnabled(enabled) }
    fun setOptimizeForFasterEditing(enabled: Boolean) = setOptimizeForFasterEditingImpl(enabled)
    fun setAutoSaveExportsToGallery(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setAutoSaveExportsToGallery(enabled) }
    fun setShowTimelineWaveforms(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setShowTimelineWaveforms(enabled) }
    fun setPreviewFrameRateCap(fps: Int) = viewModelScope.launch { container.settingsRepository.setPreviewFrameRateCap(fps) }
    fun setSimpleStudioMode(enabled: Boolean) = setSimpleStudioModeImpl(enabled)
    fun setStudioCoachmarkCompleted(completed: Boolean) = viewModelScope.launch {
        container.settingsRepository.setStudioCoachmarkCompleted(completed)
    }

    fun enqueueProxyGenerationForProject(projectId: String) = enqueueProxyGenerationForProjectImpl(projectId)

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

    fun exportSettingsAndPresetsToUri(uri: android.net.Uri) = viewModelScope.launch(Dispatchers.IO) {
        runCatching {
            val curSettings = settings.value
            val camPrefs = container.cameraStudioRepository.preferencesFlow.first()
            val root = org.json.JSONObject().apply {
                put("schemaVersion", 1)
                put("exportedAtMs", System.currentTimeMillis())
                put("settings", org.json.JSONObject().apply {
                    put("themeMode", curSettings.themeMode.name)
                    put("dynamicColorEnabled", curSettings.dynamicColorEnabled)
                    put("accentPalette", curSettings.accentPalette.name)
                    put("defaultAspectRatio", curSettings.defaultAspectRatio.name)
                    put("defaultResolution", curSettings.defaultResolution.name)
                    put("defaultFps", curSettings.defaultFps)
                    put("defaultNoiseCleanEnabled", curSettings.defaultNoiseCleanEnabled)
                    put("timelineSnapEnabled", curSettings.timelineSnapEnabled)
                    put("hapticsEnabled", curSettings.hapticsEnabled)
                    put("reducedMotion", curSettings.reducedMotion)
                    put("optimizeForFasterEditing", curSettings.optimizeForFasterEditing)
                    put("autoSaveExportsToGallery", curSettings.autoSaveExportsToGallery)
                    put("showTimelineWaveforms", curSettings.showTimelineWaveforms)
                    put("previewFrameRateCap", curSettings.previewFrameRateCap)
                    put("cacheLimitMb", curSettings.cacheLimitMb)
                })
                val presetsJson = org.json.JSONObject()
                camPrefs.savedProPresets.forEach { (slot, preset) ->
                    presetsJson.put(slot.name, org.json.JSONObject().apply {
                        put("label", preset.label)
                        put("proSubModeVideo", preset.proSubModeVideo)
                        if (preset.iso != null) put("iso", preset.iso)
                        if (preset.shutterSpeedNs != null) put("shutterSpeedNs", preset.shutterSpeedNs)
                        if (preset.focusDistanceDiopters != null) put("focusDistanceDiopters", preset.focusDistanceDiopters.toDouble())
                        if (preset.whiteBalanceKelvin != null) put("whiteBalanceKelvin", preset.whiteBalanceKelvin)
                        put("cineMist", preset.cineMistStrength.name)
                        put("shutter180", preset.shutterAngle180Locked)
                        put("anamorphic", preset.anamorphicDeSqueeze.name)
                        put("frameGuide", preset.cinemaFrameGuide.name)
                        put("activeFilterId", preset.activeFilterId)
                        put("filterIntensity", preset.filterIntensity.toDouble())
                        put("styleTone", preset.styleTone.toDouble())
                        put("styleColor", preset.styleColor.toDouble())
                        put("styleSkinProtect", preset.styleSkinProtect.toDouble())
                    })
                }
                put("proPresets", presetsJson)
            }
            container.appContext.contentResolver.openOutputStream(uri)?.use { os ->
                os.write(root.toString(2).toByteArray(Charsets.UTF_8))
            }
            showStudioNotification("Settings & Pro C1–C3 presets exported.", StudioNotificationType.SUCCESS)
        }.onFailure {
            showStudioNotification("Could not export backup: ${it.message ?: "I/O error"}", StudioNotificationType.WARNING)
        }
    }

    fun importSettingsAndPresetsFromUri(uri: android.net.Uri) = viewModelScope.launch(Dispatchers.IO) {
        runCatching {
            val raw = container.appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?.takeIf { it.isNotBlank() } ?: error("Empty backup file")
            val root = org.json.JSONObject(raw)
            root.optJSONObject("settings")?.let { s ->
                s.optString("themeMode").takeIf { it.isNotBlank() }?.let { n ->
                    runCatching { com.kimo.core.database.ThemeMode.valueOf(n) }.getOrNull()?.let { setThemeMode(it) }
                }
                if (s.has("dynamicColorEnabled")) setDynamicColor(s.optBoolean("dynamicColorEnabled"))
                s.optString("accentPalette").takeIf { it.isNotBlank() }?.let { n ->
                    runCatching { com.kimo.core.database.AccentPalette.valueOf(n) }.getOrNull()?.let { setAccentPalette(it) }
                }
                s.optString("defaultAspectRatio").takeIf { it.isNotBlank() }?.let { n ->
                    runCatching { com.kimo.core.model.AspectRatioPreset.valueOf(n) }.getOrNull()?.let { setDefaultAspectRatio(it) }
                }
                s.optString("defaultResolution").takeIf { it.isNotBlank() }?.let { n ->
                    runCatching { com.kimo.core.model.ExportResolution.valueOf(n) }.getOrNull()?.let { setDefaultResolution(it) }
                }
                if (s.has("defaultFps")) setDefaultFps(s.optInt("defaultFps", 30))
                if (s.has("defaultNoiseCleanEnabled")) setDefaultNoiseCleanEnabled(s.optBoolean("defaultNoiseCleanEnabled"))
                if (s.has("timelineSnapEnabled")) setTimelineSnapEnabled(s.optBoolean("timelineSnapEnabled"))
                if (s.has("hapticsEnabled")) setHapticsEnabled(s.optBoolean("hapticsEnabled"))
                if (s.has("reducedMotion")) setReducedMotion(s.optBoolean("reducedMotion"))
                if (s.has("optimizeForFasterEditing")) setOptimizeForFasterEditing(s.optBoolean("optimizeForFasterEditing"))
                if (s.has("autoSaveExportsToGallery")) setAutoSaveExportsToGallery(s.optBoolean("autoSaveExportsToGallery"))
                if (s.has("showTimelineWaveforms")) setShowTimelineWaveforms(s.optBoolean("showTimelineWaveforms"))
                if (s.has("previewFrameRateCap")) setPreviewFrameRateCap(s.optInt("previewFrameRateCap", 60))
                if (s.has("cacheLimitMb")) setCacheLimitMb(s.optInt("cacheLimitMb", 512))
            }
            root.optJSONObject("proPresets")?.let { pObj ->
                val restored = mutableMapOf<com.kimo.feature.camera.domain.model.ProPresetSlot, com.kimo.feature.camera.domain.model.SavedProPreset>()
                com.kimo.feature.camera.domain.model.ProPresetSlot.entries.forEach { slot ->
                    val entry = pObj.optJSONObject(slot.name) ?: return@forEach
                    val mist = runCatching {
                        com.kimo.feature.camera.domain.model.CineMistStrength.valueOf(entry.optString("cineMist", "OFF"))
                    }.getOrDefault(com.kimo.feature.camera.domain.model.CineMistStrength.OFF)
                    val anam = runCatching {
                        com.kimo.feature.camera.domain.model.AnamorphicDeSqueeze.valueOf(entry.optString("anamorphic", "OFF"))
                    }.getOrDefault(com.kimo.feature.camera.domain.model.AnamorphicDeSqueeze.OFF)
                    val guide = runCatching {
                        com.kimo.feature.camera.domain.model.CinemaFrameGuide.valueOf(entry.optString("frameGuide", "OFF"))
                    }.getOrDefault(com.kimo.feature.camera.domain.model.CinemaFrameGuide.OFF)
                    restored[slot] = com.kimo.feature.camera.domain.model.SavedProPreset(
                        slot = slot,
                        label = entry.optString("label", slot.label),
                        proSubModeVideo = entry.optBoolean("proSubModeVideo", false),
                        iso = if (entry.has("iso")) entry.optInt("iso") else null,
                        shutterSpeedNs = if (entry.has("shutterSpeedNs")) entry.optLong("shutterSpeedNs") else null,
                        shutterAngle180Locked = entry.optBoolean("shutter180", false),
                        focusDistanceDiopters = if (entry.has("focusDistanceDiopters")) entry.optDouble("focusDistanceDiopters").toFloat() else null,
                        whiteBalanceKelvin = if (entry.has("whiteBalanceKelvin")) entry.optInt("whiteBalanceKelvin") else null,
                        cineMistStrength = mist,
                        anamorphicDeSqueeze = anam,
                        cinemaFrameGuide = guide,
                        activeFilterId = entry.optString("activeFilterId", "none"),
                        filterIntensity = entry.optDouble("filterIntensity", 0.85).toFloat(),
                        styleTone = entry.optDouble("styleTone", 0.0).toFloat(),
                        styleColor = entry.optDouble("styleColor", 0.0).toFloat(),
                        styleSkinProtect = entry.optDouble("styleSkinProtect", 0.8).toFloat()
                    )
                }
                if (restored.isNotEmpty()) {
                    container.cameraStudioRepository.saveProPresets(restored)
                }
            }
            showStudioNotification("Settings & Pro C1–C3 presets restored.", StudioNotificationType.SUCCESS)
        }.onFailure {
            showStudioNotification("Backup import failed: ${it.message ?: "Invalid JSON"}", StudioNotificationType.WARNING)
        }
    }

    // =========================================================================
    // Phase 2: Non-Destructive Hardware Reverse Clip, Markers & Smart Audio
    // =========================================================================

    fun toggleReverseSelectedClip() = toggleReverseSelectedClipImpl()

    fun addTimelineMarkerAt(timeUs: Long) = addTimelineMarkerAtImpl(timeUs)

    fun updateTimelineMarker(
        markerId: String,
        label: String,
        colorHex: Long,
        type: com.kimo.core.model.TimelineMarkerType
    ) = updateTimelineMarkerImpl(markerId, label, colorHex, type)

    fun deleteTimelineMarker(markerId: String) = deleteTimelineMarkerImpl(markerId)

    fun upsertClipVolumeEnvelopePoint(
        trackId: String,
        clipId: String,
        pointId: String?,
        timeOffsetUs: Long,
        gainLinear: Float,
        recordUndo: Boolean
    ) = upsertClipVolumeEnvelopePointImpl(trackId, clipId, pointId, timeOffsetUs, gainLinear, recordUndo)

    fun deleteClipVolumeEnvelopePoint(trackId: String, clipId: String, pointId: String) = deleteClipVolumeEnvelopePointImpl(trackId, clipId, pointId)

    fun applyAutoDuckingEnvelopeToSelectedClip(duckDepthDb: Float) = applyAutoDuckingEnvelopeToSelectedClipImpl(duckDepthDb)

    fun clearSelectedClipVolumeEnvelope() = clearSelectedClipVolumeEnvelopeImpl()

    fun updateProjectCanvasBackground(background: com.kimo.core.model.CanvasBackgroundSpec) = updateProjectCanvasBackgroundImpl(background)

    fun matchCanvasBackgroundToDominantFrameColor(playheadUs: Long) = matchCanvasBackgroundToDominantFrameColorImpl(playheadUs)

    fun copySelectedClipAttributes() = copySelectedClipAttributesImpl()

    fun pasteClipAttributes(
        categories: Set<com.kimo.core.model.ClipAttributeCategory>,
        applyToAllClips: Boolean
    ) = pasteClipAttributesImpl(categories, applyToAllClips)

    // -------------------------------------------------------------------------
    // Phase 4: 2D Motion Tracking, 1-Tap Auto-Reframe & Tracked Privacy Blur
    // -------------------------------------------------------------------------

    fun autoDetectTrackingTargetBox(
        targetType: com.kimo.core.model.TrackingTargetType,
        playheadUs: Long,
        onDetected: (com.kimo.domain.analysis.NormalizedRect) -> Unit
    ) = autoDetectTrackingTargetBoxImpl(targetType, playheadUs, onDetected)

    fun trackTargetFromTrackingTool(
        draft: com.kimo.features.studio.TrackingReticleDraft,
        playheadUs: Long
    ) = trackTargetFromTrackingToolImpl(draft, playheadUs)

    fun trackOverlayToVideoTarget(draft: com.kimo.features.studio.TrackingReticleDraft) = trackOverlayToVideoTargetImpl(draft)

    fun updateMotionTrackSmoothness(smoothness: Float) = updateMotionTrackSmoothnessImpl(smoothness)

    fun clearClipMotionTrack() = clearClipMotionTrackImpl()

    fun runAutoReframeOnSelectedClip(pacing: com.kimo.core.model.AutoReframePacing) = runAutoReframeOnSelectedClipImpl(pacing)

    fun addPrivacyBlurBox(): String? = addPrivacyBlurBoxImpl()

    fun updatePrivacyBlurRegion(region: com.kimo.core.model.PrivacyBlurRegion, recordUndo: Boolean) = updatePrivacyBlurRegionImpl(region, recordUndo)

    fun removePrivacyBlurRegion(regionId: String) = removePrivacyBlurRegionImpl(regionId)

    fun autoDetectAndBlurFaces() = autoDetectAndBlurFacesImpl()

    fun trackPrivacyBlurRegion(region: com.kimo.core.model.PrivacyBlurRegion) = trackPrivacyBlurRegionImpl(region)

    // =========================================================================
    // Phase 5: Compound / Nested Clips & Slip / Slide Precision Trimming
    // =========================================================================

    fun setTimelineTrimMode(mode: com.kimo.core.model.TimelineTrimMode) = setTimelineTrimModeImpl(mode)

    fun setCompoundMultiSelectMode(enabled: Boolean) = setCompoundMultiSelectModeImpl(enabled)

    fun toggleMultiSelectClipId(clipId: String) = toggleMultiSelectClipIdImpl(clipId)

    fun createCompoundFromMultiSelection(name: String? = null) = createCompoundFromMultiSelectionImpl(name)

    fun enterCompoundClip(trackId: String, clipId: String) = enterCompoundClipImpl(trackId, clipId)

    fun popCompoundEditPath() = popCompoundEditPathImpl()

    fun jumpToCompoundLevel(levelIndex: Int) = jumpToCompoundLevelImpl(levelIndex)

    fun ungroupCompoundClip(trackId: String, clipId: String) = ungroupCompoundClipImpl(trackId, clipId)

    fun ungroupActiveCompoundScope() = ungroupActiveCompoundScopeImpl()

    fun previewSlipClipWindow(trackId: String, clipId: String, deltaUs: Long) = previewSlipClipWindowImpl(trackId, clipId, deltaUs)

    fun commitSlipClipWindow(trackId: String, clipId: String, deltaUs: Long) = commitSlipClipWindowImpl(trackId, clipId, deltaUs)

    fun clearSlipPreview() = clearSlipPreviewImpl()

    fun previewSlideClipBetweenNeighbors(trackId: String, clipId: String, deltaUs: Long) = previewSlideClipBetweenNeighborsImpl(trackId, clipId, deltaUs)

    fun commitSlideClipBetweenNeighbors(trackId: String, clipId: String, deltaUs: Long) = commitSlideClipBetweenNeighborsImpl(trackId, clipId, deltaUs)

    fun clearSlidePreview() = clearSlidePreviewImpl()

    fun resetSelectedClipMotion() = resetSelectedClipMotionImpl()

    fun updateProjectScreenDemo(spec: ScreenDemoSpec, commitUndo: Boolean = true) = updateProjectScreenDemoImpl(spec, commitUndo)

    fun autoGenerateScreenDemoZooms() = autoGenerateScreenDemoZoomsImpl()

    fun addScreenDemoZoomAtPlayhead(
        playheadUs: Long,
        focusX: Float = 0.5f,
        focusY: Float = 0.5f
    ) = addScreenDemoZoomAtPlayheadImpl(playheadUs, focusX, focusY)

    fun addScreenDemoTapAtPlayhead(
        playheadUs: Long,
        x: Float = 0.5f,
        y: Float = 0.5f
    ) = addScreenDemoTapAtPlayheadImpl(playheadUs, x, y)

    fun pickScreenDemoFocusAtPlayhead(
        playheadUs: Long,
        focusX: Float,
        focusY: Float
    ) = pickScreenDemoFocusAtPlayheadImpl(playheadUs, focusX, focusY)

    fun importRecordedScreenDemo(
        filePath: String,
        width: Int,
        height: Int,
        durationMs: Long,
        applyDemoFraming: Boolean,
        onOpened: (String) -> Unit
    ) = importRecordedScreenDemoImpl(filePath, width, height, durationMs, applyDemoFraming, onOpened)

    internal val _copilotState = MutableStateFlow(com.kimo.features.studio.StudioCopilotUiState())
    val copilotState: StateFlow<com.kimo.features.studio.StudioCopilotUiState> = _copilotState.asStateFlow()
    internal var activeCopilotJob: Job? = null

    fun sendCopilotPrompt(prompt: String) = sendCopilotPromptImpl(prompt)

    fun applyBarsolEditorialTemplate() = applyBarsolEditorialTemplateImpl()

    fun runCopilotSelfGradeLoop() = runCopilotSelfGradeLoopImpl()

    fun revertLastCopilotSnapshot() = revertLastCopilotSnapshotImpl()

    companion object {
        private const val MAX_SCRUB_CACHE_WINDOW = 16
        private const val AUTO_CHECKPOINT_EDIT_THRESHOLD = 6
        private const val AUTO_CHECKPOINT_INTERVAL_MS = 60_000L

        fun factory(container: KimoContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MainViewModel(container) as T
                }
            }
    }
}
