package com.kimo.application

import android.content.Context
import com.kimo.core.ai.FirebaseGeminiMediaAnalyzer
import com.kimo.core.ai.HybridMediaAnalyzer
import com.kimo.core.ai.LocalMediaAnalyzer
import com.kimo.core.ai.ModelDownloadManager
import com.kimo.core.asr.AsrLanguage
import com.kimo.core.asr.FirebaseGeminiSubtitleTranscriber
import com.kimo.core.asr.HybridAsrEngine
import com.kimo.core.asr.LocalShrutiAsrEngine
import com.kimo.core.asr.OnnxWhisperAsrRuntime
import com.kimo.core.asr.WhisperModelFiles
import com.kimo.core.audio.OfflineTtsVoiceoverEngine
import com.kimo.core.database.KimoDatabase
import com.kimo.core.database.SettingsRepository
import com.kimo.core.dispatchers.DefaultDispatcherProvider
import com.kimo.core.dispatchers.DispatcherProvider
import com.kimo.core.export.BasicMediaExporter
import com.kimo.core.filesystem.AppPrivateStorageLayout
import com.kimo.core.logging.AndroidKimoLogger
import com.kimo.core.logging.KimoLogger
import com.kimo.core.media.MediaImportEngine
import com.kimo.core.storage.BrandKitRepository
import com.kimo.core.storage.ModelRegistryRepository
import com.kimo.core.storage.ProjectRecoveryManager
import com.kimo.core.storage.ProjectRepository
import com.kimo.core.translation.FirebaseGeminiSubtitleTranslator
import com.kimo.core.translation.HybridSubtitleTranslationEngine
import com.kimo.core.translation.LocalOfflineSubtitleTranslator

class KimoContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val dispatchers: DispatcherProvider by lazy { DefaultDispatcherProvider() }
    val logger: KimoLogger by lazy { AndroidKimoLogger() }
    val storageLayout: AppPrivateStorageLayout by lazy { AppPrivateStorageLayout(appContext) }
    val database: KimoDatabase by lazy { KimoDatabase.getInstance(appContext) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(appContext) }
    val projectRecoveryManager: ProjectRecoveryManager by lazy {
        ProjectRecoveryManager(appContext)
    }
    val projectRepository: ProjectRepository by lazy {
        ProjectRepository(appContext, database.projectDao(), projectRecoveryManager)
    }
    val modelRegistryRepository: ModelRegistryRepository by lazy {
        ModelRegistryRepository(database.modelRegistryDao())
    }
    val brandKitRepository: BrandKitRepository by lazy {
        BrandKitRepository(appContext)
    }
    val customTemplateRepository: com.kimo.core.storage.CustomTemplateRepository by lazy {
        com.kimo.core.storage.CustomTemplateRepository(appContext)
    }
    val cloudSyncRepository: com.kimo.core.cloud.CloudSyncRepository by lazy {
        com.kimo.core.cloud.CloudSyncRepository(appContext)
    }
    val cloudSyncCoordinator: com.kimo.core.cloud.CloudSyncCoordinator by lazy {
        com.kimo.core.cloud.CloudSyncCoordinator(
            cloudRepo = cloudSyncRepository,
            customTemplateRepository = customTemplateRepository,
            brandKitRepository = brandKitRepository,
            projectRepository = projectRepository,
            creatorIdeaDao = database.creatorIdeaDao()
        )
    }
    val fontCatalogRepository: com.kimo.core.fonts.FontCatalogRepository by lazy {
        com.kimo.core.fonts.FontCatalogRepository(appContext)
    }
    val mediaImportEngine: MediaImportEngine by lazy {
        MediaImportEngine(appContext)
    }
    val proxyMediaManager: com.kimo.core.media.ProxyMediaManager by lazy {
        com.kimo.core.media.ProxyMediaManager(appContext)
    }
    val basicMediaExporter: BasicMediaExporter by lazy {
        BasicMediaExporter(appContext)
    }
    val batchAspectAdaptExporter: com.kimo.core.export.BatchAspectAdaptExporter by lazy {
        com.kimo.core.export.BatchAspectAdaptExporter(basicMediaExporter)
    }
    val modelDownloadManager: ModelDownloadManager by lazy {
        ModelDownloadManager(appContext, database.modelRegistryDao())
    }
    val onnxWhisperAsrRuntime: OnnxWhisperAsrRuntime by lazy {
        OnnxWhisperAsrRuntime()
    }
    val mediaPipeNeuralVisionRuntime: com.kimo.engine.vision.MediaPipeNeuralVisionRuntime by lazy {
        com.kimo.engine.vision.MediaPipeNeuralVisionRuntime(
            context = appContext,
            resolveModelFile = { modelId ->
                val spec = modelRegistryRepository.catalog.firstOrNull { it.id == modelId }
                if (spec != null) {
                    modelDownloadManager.getInstalledModelFile(spec)
                } else {
                    modelDownloadManager.getInstalledModelFileById(modelId)
                }
            }
        )
    }
    fun resolveInstalledWhisperModelFiles(
        language: AsrLanguage,
        preferredModelId: String? = null
    ): WhisperModelFiles? {
        val speechSpecs = modelRegistryRepository.catalog.filter {
            it.category == com.kimo.core.model.ModelCategory.SPEECH_TO_TEXT
        }
        val orderedCandidates = buildList {
            preferredModelId?.takeIf { it.isNotBlank() }?.let { id ->
                speechSpecs.firstOrNull { it.id == id }?.let { add(it) }
            }
            val langCode = language.code
            val langMatched = speechSpecs.filter { spec ->
                spec.id != preferredModelId && (langCode == "auto" || langCode in spec.languages || "auto" in spec.languages)
            }
            addAll(langMatched)
            speechSpecs.filter { it !in this }.forEach { add(it) }
        }
        for (spec in orderedCandidates) {
            val dir = modelDownloadManager.getInstalledModelDir(spec)
                ?: modelDownloadManager.getInstalledModelDirById(spec.id)
                ?: continue
            val resolved = OnnxWhisperAsrRuntime.resolveModelFiles(spec.id, spec.name, dir)
            if (resolved != null) return resolved
        }
        // Also scan any model directory under modelsDir (handles custom or Marketplace-imported ONNX Whisper folders)
        val modelsRoot = storageLayout.modelsDir
        if (modelsRoot.exists() && modelsRoot.isDirectory) {
            modelsRoot.listFiles()
                ?.filter { it.isDirectory }
                ?.sortedByDescending { it.lastModified() }
                ?.forEach { subDir ->
                    val matchedSpec = speechSpecs.firstOrNull { it.id == subDir.name }
                    val resolved = OnnxWhisperAsrRuntime.resolveModelFiles(
                        modelId = matchedSpec?.id ?: subDir.name,
                        displayName = matchedSpec?.name ?: "Offline Whisper ONNX (${subDir.name})",
                        packDir = subDir
                    )
                    if (resolved != null) return resolved
                }
        }
        return null
    }
    val localMediaAnalyzer: LocalMediaAnalyzer by lazy {
        LocalMediaAnalyzer(
            context = appContext,
            aiCacheDao = database.aiCacheDao(),
            neuralVisionRuntime = mediaPipeNeuralVisionRuntime
        )
    }
    val kimoGeminiGateway: com.kimo.core.ai.KimoGeminiGateway by lazy {
        com.kimo.core.ai.KimoGeminiGateway(appContext)
    }
    val subjectCutoutMaskEngine: com.kimo.core.rendering.SubjectCutoutMaskEngine by lazy {
        com.kimo.core.rendering.SubjectCutoutMaskEngine(appContext)
    }
    val aiThumbnailGenerator: com.kimo.core.rendering.AiThumbnailGenerator by lazy {
        com.kimo.core.rendering.AiThumbnailGenerator(
            context = appContext,
            cutoutMaskEngine = subjectCutoutMaskEngine,
            geminiGateway = kimoGeminiGateway
        )
    }
    val firebaseGeminiMediaAnalyzer: FirebaseGeminiMediaAnalyzer by lazy {
        FirebaseGeminiMediaAnalyzer(appContext, kimoGeminiGateway)
    }
    val hybridMediaAnalyzer: HybridMediaAnalyzer by lazy {
        HybridMediaAnalyzer(
            localMediaAnalyzer = localMediaAnalyzer,
            cloudGeminiAnalyzer = firebaseGeminiMediaAnalyzer
        )
    }
    val localShrutiAsrEngine: LocalShrutiAsrEngine by lazy {
        LocalShrutiAsrEngine(
            context = appContext,
            aiCacheDao = database.aiCacheDao(),
            onnxWhisperRuntime = onnxWhisperAsrRuntime,
            resolveWhisperModelFiles = ::resolveInstalledWhisperModelFiles
        )
    }
    val firebaseGeminiSubtitleTranscriber: FirebaseGeminiSubtitleTranscriber by lazy {
        FirebaseGeminiSubtitleTranscriber(appContext, kimoGeminiGateway)
    }
    val hybridAsrEngine: HybridAsrEngine by lazy {
        HybridAsrEngine(
            context = appContext,
            localAsrEngine = localShrutiAsrEngine,
            cloudTranscriber = firebaseGeminiSubtitleTranscriber
        )
    }
    val localOfflineSubtitleTranslator: LocalOfflineSubtitleTranslator by lazy {
        LocalOfflineSubtitleTranslator(database.aiCacheDao())
    }
    val firebaseGeminiSubtitleTranslator: FirebaseGeminiSubtitleTranslator by lazy {
        FirebaseGeminiSubtitleTranslator(appContext, kimoGeminiGateway)
    }
    val hybridSubtitleTranslationEngine: HybridSubtitleTranslationEngine by lazy {
        HybridSubtitleTranslationEngine(
            localTranslator = localOfflineSubtitleTranslator,
            cloudTranslator = firebaseGeminiSubtitleTranslator
        )
    }
    val offlineTtsVoiceoverEngine: OfflineTtsVoiceoverEngine by lazy {
        OfflineTtsVoiceoverEngine(appContext)
    }
    val liveVoiceoverRecorder: com.kimo.core.audio.LiveVoiceoverRecorder by lazy {
        com.kimo.core.audio.LiveVoiceoverRecorder(appContext)
    }
    val openSourceMusicRepository: com.kimo.core.audio.OpenSourceMusicRepository by lazy {
        com.kimo.core.audio.OpenSourceMusicRepository(appContext)
    }
    val videoInspectorEngine: com.kimo.ai.inspector.VideoInspectorEngine by lazy {
        com.kimo.ai.inspector.VideoInspectorEngine(
            context = appContext,
            localMediaAnalyzer = localMediaAnalyzer
        )
    }
    val styleMemoryStore: com.kimo.ai.tools.StyleMemoryStore by lazy {
        com.kimo.ai.tools.StyleMemoryStore(appContext)
    }
    val timelineSnapshotManager: com.kimo.ai.tools.TimelineSnapshotManager by lazy {
        com.kimo.ai.tools.TimelineSnapshotManager()
    }
    val timelineToolExecutor: com.kimo.ai.tools.TimelineToolExecutor by lazy {
        com.kimo.ai.tools.TimelineToolExecutor(
            snapshotManager = timelineSnapshotManager,
            styleMemoryStore = styleMemoryStore,
            videoInspectorEngine = videoInspectorEngine
        )
    }
    val kimoCopilotOrchestrator: com.kimo.ai.tools.KimoCopilotOrchestrator by lazy {
        com.kimo.ai.tools.KimoCopilotOrchestrator(
            geminiGateway = kimoGeminiGateway,
            toolExecutor = timelineToolExecutor,
            styleMemoryStore = styleMemoryStore,
            snapshotManager = timelineSnapshotManager,
            videoInspectorEngine = videoInspectorEngine
        )
    }
    val selfGradingLoopController: com.kimo.ai.critic.SelfGradingLoopController by lazy {
        com.kimo.ai.critic.SelfGradingLoopController(
            context = appContext,
            geminiGateway = kimoGeminiGateway,
            toolExecutor = timelineToolExecutor,
            snapshotManager = timelineSnapshotManager,
            styleMemoryStore = styleMemoryStore,
            videoInspectorEngine = videoInspectorEngine
        )
    }
    val autonomousAiEditPipeline: com.kimo.core.ai.AutonomousAiEditPipeline by lazy {
        com.kimo.core.ai.AutonomousAiEditPipeline(
            context = appContext,
            geminiGateway = kimoGeminiGateway,
            localMediaAnalyzer = localMediaAnalyzer,
            musicRepository = openSourceMusicRepository,
            videoInspectorEngine = videoInspectorEngine
        )
    }
    val mediaSessionRepository: com.kimo.domain.repository.MediaSessionRepository by lazy {
        com.kimo.data.repositories.MediaSessionRepositoryImpl(
            sessionDao = database.clipSessionDao(),
            assetDao = database.mediaAssetDao()
        )
    }
    val androidMediaProbeEngine: com.kimo.engine.mediaprobe.AndroidMediaProbeEngine by lazy {
        com.kimo.engine.mediaprobe.AndroidMediaProbeEngine(
            context = appContext,
            storageLayout = storageLayout,
            dispatchers = dispatchers
        )
    }
    val multiVideoImportCoordinator: com.kimo.feature.clipstudio.MultiVideoImportCoordinator by lazy {
        com.kimo.feature.clipstudio.MultiVideoImportCoordinator(
            context = appContext,
            mediaSessionRepository = mediaSessionRepository,
            probeEngine = androidMediaProbeEngine,
            dispatchers = dispatchers
        )
    }
    val sceneDetectionEngine: com.kimo.engine.SceneDetectionEngine by lazy {
        com.kimo.engine.scenedetection.AdaptiveSceneDetector(appContext, dispatchers)
    }
    val audioAnalysisEngine: com.kimo.engine.AudioAnalysisEngine by lazy {
        com.kimo.engine.audioanalysis.LocalAudioIntelligenceEngine(appContext, dispatchers)
    }
    val unifiedSpeechTranscriptionEngine: com.kimo.engine.SpeechTranscriptionEngine by lazy {
        com.kimo.engine.transcription.UnifiedSpeechTranscriptionEngine(
            localShrutiAsrEngine = localShrutiAsrEngine,
            isShrutiInstalled = {
                modelRegistryRepository.catalog.any { spec ->
                    spec.category == com.kimo.core.model.ModelCategory.SPEECH_TO_TEXT &&
                        modelDownloadManager.getInstalledModelFile(spec) != null
                }
            }
        )
    }
    val visionIntelligenceEngine: com.kimo.engine.VisionIntelligenceEngine by lazy {
        com.kimo.engine.vision.LocalVisionIntelligenceEngine(
            context = appContext,
            dispatchers = dispatchers,
            isMiragePackReady = {
                mediaPipeNeuralVisionRuntime.hasAnyInstalledVisionModel() ||
                    modelRegistryRepository.catalog
                        .firstOrNull { it.id == "mirage_v1" }
                        ?.let { modelDownloadManager.getInstalledModelFile(it) != null } == true
            },
            neuralVisionRuntime = mediaPipeNeuralVisionRuntime
        )
    }
    val temporalTracker: com.kimo.engine.TemporalTracker by lazy {
        com.kimo.engine.facetracking.TemporalObjectTracker()
    }
    val localMediaIntelligenceOrchestrator: com.kimo.engine.analysis.LocalMediaIntelligenceOrchestrator by lazy {
        com.kimo.engine.analysis.LocalMediaIntelligenceOrchestrator(
            probeEngine = androidMediaProbeEngine,
            audioEngine = audioAnalysisEngine,
            sceneEngine = sceneDetectionEngine,
            speechEngine = unifiedSpeechTranscriptionEngine,
            visionEngine = visionIntelligenceEngine,
            temporalTracker = temporalTracker
        )
    }
    val transcriptSegmentationEngine: com.kimo.engine.TranscriptSegmentationEngine by lazy {
        com.kimo.engine.semanticanalysis.TextTilingSegmenter()
    }
    val clipCandidateGenerator: com.kimo.engine.ClipCandidateGeneratorPort by lazy {
        com.kimo.engine.clipping.ClipCandidateGenerator()
    }
    val clipScoringEngine: com.kimo.engine.ClipScoringEnginePort by lazy {
        com.kimo.engine.clipranking.ClipScoringEngine()
    }
    val modelMarketplaceRepository: com.kimo.data.modelcatalog.ModelMarketplaceRepositoryImpl by lazy {
        com.kimo.data.modelcatalog.ModelMarketplaceRepositoryImpl(
            context = appContext,
            modelRegistryDao = database.modelRegistryDao(),
            aiCacheDao = database.aiCacheDao(),
            storageLayout = storageLayout
        )
    }
    val modelLifecycleManager: com.kimo.data.modeldownload.ModelLifecycleManager by lazy {
        com.kimo.data.modeldownload.ModelLifecycleManager(
            marketplaceRepository = modelMarketplaceRepository,
            availableMemoryMbProvider = { modelMarketplaceRepository.probeDeviceCapabilityProfile().availableRamMb }
        )
    }
    val modelDownloadCoordinator: com.kimo.data.modeldownload.ModelDownloadCoordinator by lazy {
        com.kimo.data.modeldownload.ModelDownloadCoordinator(
            context = appContext,
            marketplaceRepository = modelMarketplaceRepository,
            lifecycleManager = modelLifecycleManager,
            storageLayout = storageLayout
        )
    }
    val autoReframeEngine: com.kimo.engine.autoreframe.AutoReframeEngine by lazy {
        com.kimo.engine.autoreframe.AutoReframeEngine()
    }
    val promptToEditPlanner: com.kimo.engine.promptedit.PromptToEditPlanner by lazy {
        com.kimo.engine.promptedit.PromptToEditPlanner(kimoGeminiGateway)
    }
    val resourceCoordinator: com.kimo.core.resourcemanager.ResourceCoordinator by lazy {
        com.kimo.core.resourcemanager.ResourceCoordinator.createAndroid(appContext)
    }
    val analysisRepository: com.kimo.data.repositories.AnalysisRepositoryImpl by lazy {
        com.kimo.data.repositories.AnalysisRepositoryImpl(
            bundleDao = database.analysisBundleDao(),
            candidateDao = database.clipCandidateDao(),
            editPlanDao = database.editPlanDao(),
            exportHistoryDao = database.exportHistoryDao(),
            checkpointDao = database.analysisCheckpointDao()
        )
    }
    val cameraPreferencesDataStore: com.kimo.core.database.CameraPreferencesDataStore by lazy {
        com.kimo.core.database.CameraPreferencesDataStore(appContext)
    }
    val cameraStudioRepository: com.kimo.feature.camera.data.repository.CameraStudioRepository by lazy {
        com.kimo.feature.camera.data.repository.CameraStudioRepository(
            context = appContext,
            scriptDao = database.teleprompterScriptDao(),
            recordingDao = database.cameraRecordingDao(),
            storyboardDao = database.storyboardSceneDao(),
            ideaDao = database.creatorIdeaDao(),
            prefsDataStore = cameraPreferencesDataStore
        )
    }
    val cameraRecordingProcessor: com.kimo.feature.camera.data.recording.CameraRecordingProcessor by lazy {
        com.kimo.feature.camera.data.recording.CameraRecordingProcessor(
            context = appContext,
            storageLayout = storageLayout,
            projectRepository = projectRepository
        )
    }
}
