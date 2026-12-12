package com.kimo.feature.clipstudio

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kimo.application.KimoContainer
import com.kimo.domain.analysis.AssetIntelligenceBundle
import com.kimo.domain.clipping.ClipCandidate
import com.kimo.domain.clipping.ClipScore
import com.kimo.domain.clipping.ClipScoringPreset
import com.kimo.domain.clipping.EditPlan
import com.kimo.domain.clipping.EditPlanClipInstruction
import com.kimo.domain.clipping.MontageStrategy
import com.kimo.domain.clipping.TargetClipDuration
import com.kimo.domain.common.OperationResult
import com.kimo.domain.media.AnalysisPipelineStage
import com.kimo.domain.media.AssetAnalysisStatus
import com.kimo.domain.media.ClipAnalysisSession
import com.kimo.domain.media.StudioMediaAsset
import com.kimo.domain.repository.ProcessingPriority
import com.kimo.engine.clipping.ClipDeduplicator
import com.kimo.engine.clipranking.MultiVideoRankerAndMontageBuilder
import com.kimo.engine.clipranking.RankedClipEntry
import com.kimo.engine.promptedit.EditPlanToProjectBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class ClipStudioUiState(
    val sessionId: String? = null,
    val assets: List<StudioMediaAsset> = emptyList(),
    val importProgress: MultiVideoImportProgress = MultiVideoImportProgress(),
    val isAnalyzing: Boolean = false,
    val activeStage: AnalysisPipelineStage = AnalysisPipelineStage.IMPORTING,
    val currentAssetName: String = "",
    val completedAssetCount: Int = 0,
    val totalAssetCount: Int = 0,
    val overallProgress: Float = 0f,
    val bundlesByAssetId: Map<String, AssetIntelligenceBundle> = emptyMap(),
    val rankedEntries: List<RankedClipEntry> = emptyList(),
    val selectedCandidateIds: Set<String> = emptySet(),
    val scoringPreset: ClipScoringPreset = ClipScoringPreset.BALANCED,
    val targetDuration: TargetClipDuration = TargetClipDuration.SEC_30,
    val montageStrategy: MontageStrategy = MontageStrategy.BEST_OVERALL,
    val promptText: String = "",
    val generatedPlan: EditPlan? = null,
    val canResumeSession: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class ClipStudioViewModel(
    private val container: KimoContainer
) : ViewModel() {

    private val _uiState = MutableStateFlow(ClipStudioUiState())
    val uiState: StateFlow<ClipStudioUiState> = _uiState.asStateFlow()

    private var activeAnalysisJob: Job? = null
    private var assetsObserverJob: Job? = null

    init {
        viewModelScope.launch {
            container.multiVideoImportCoordinator.progress.collect { prog ->
                _uiState.update { it.copy(importProgress = prog) }
            }
        }
        restoreLatestSessionIfAny()
    }

    private fun restoreLatestSessionIfAny() {
        viewModelScope.launch {
            container.mediaSessionRepository.observeAllSessions().collect { sessions ->
                val currentId = _uiState.value.sessionId
                if (currentId == null && sessions.isNotEmpty()) {
                    attachSession(sessions.first().id)
                }
            }
        }
    }

    private fun attachSession(sessionId: String) {
        if (_uiState.value.sessionId == sessionId) return
        _uiState.update { it.copy(sessionId = sessionId) }

        assetsObserverJob?.cancel()
        assetsObserverJob = viewModelScope.launch {
            container.mediaSessionRepository.observeAssetsForSession(sessionId).collect { assets ->
                val completedCheckpoints = container.analysisRepository.getCompletedAssetIdsFromCheckpoints(sessionId)
                val pendingResumable = assets.isNotEmpty() &&
                    completedCheckpoints.isNotEmpty() &&
                    completedCheckpoints.size < assets.size
                _uiState.update {
                    it.copy(
                        assets = assets,
                        totalAssetCount = assets.size,
                        completedAssetCount = completedCheckpoints.size.coerceAtMost(assets.size),
                        canResumeSession = pendingResumable
                    )
                }
            }
        }

        viewModelScope.launch {
            val savedBundles = container.analysisRepository.getBundlesForSession(sessionId)
                .associateBy { it.assetId }
            val savedPlan = container.analysisRepository.getLatestEditPlan(sessionId)
            val (savedCands, savedScores) = container.analysisRepository.getCandidatesAndScores(sessionId)
            if (savedBundles.isNotEmpty()) {
                val assetsMap = _uiState.value.assets.associateBy { it.id }
                val ranked = MultiVideoRankerAndMontageBuilder.buildGlobalIndex(
                    candidates = savedCands,
                    scores = savedScores,
                    assetsById = assetsMap
                )
                _uiState.update {
                    it.copy(
                        bundlesByAssetId = savedBundles,
                        rankedEntries = ranked,
                        generatedPlan = savedPlan
                    )
                }
            }
        }
    }

    fun importVideos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val existingSessionId = _uiState.value.sessionId
            val session = if (existingSessionId == null) {
                container.multiVideoImportCoordinator.ensureSession(null, "Smart Clip Session")
            } else {
                ClipAnalysisSession(id = existingSessionId, title = "Smart Clip Session")
            }
            attachSession(session.id)
            val added = container.multiVideoImportCoordinator.importUrisIntoSession(session.id, uris)
            val warningText = container.multiVideoImportCoordinator.progress.value.warnings.firstOrNull()
            _uiState.update {
                it.copy(
                    statusMessage = if (added.isNotEmpty()) {
                        "Added ${added.size} video${if (added.size == 1) "" else "s"} ready for offline analysis."
                    } else {
                        warningText ?: "No new videos were added."
                    },
                    errorMessage = null
                )
            }
        }
    }

    fun removeAsset(assetId: String) {
        val sessionId = _uiState.value.sessionId ?: return
        viewModelScope.launch {
            container.multiVideoImportCoordinator.removeAsset(sessionId, assetId)
            _uiState.update { state ->
                val remainingBundles = state.bundlesByAssetId - assetId
                val remainingRanked = state.rankedEntries.filterNot { it.candidate.sourceAssetId == assetId }
                state.copy(
                    bundlesByAssetId = remainingBundles,
                    rankedEntries = remainingRanked,
                    selectedCandidateIds = state.selectedCandidateIds.filter { id ->
                        remainingRanked.any { it.candidate.id == id }
                    }.toSet()
                )
            }
        }
    }

    fun moveAsset(assetId: String, delta: Int) {
        val sessionId = _uiState.value.sessionId ?: return
        val current = _uiState.value.assets.toMutableList()
        val idx = current.indexOfFirst { it.id == assetId }
        val target = idx + delta
        if (idx < 0 || target !in current.indices) return
        val moved = current.removeAt(idx)
        current.add(target, moved)
        viewModelScope.launch {
            container.multiVideoImportCoordinator.reorderAssets(sessionId, current.map { it.id })
        }
    }

    fun startOrResumeOfflineAnalysis(detailedMode: Boolean = false) {
        val state = _uiState.value
        val sessionId = state.sessionId ?: return
        val analyzableAssets = state.assets.filter {
            it.analysisStatus != AssetAnalysisStatus.UNSUPPORTED_CODEC
        }
        if (analyzableAssets.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Add at least one supported video first.") }
            return
        }

        // Preflight RAM & storage verification via Phase 15 ResourceCoordinator
        when (val check = container.resourceCoordinator.verifyPreflightResources()) {
            is OperationResult.Failure -> {
                _uiState.update { it.copy(errorMessage = check.error.message) }
                return
            }
            is OperationResult.Success -> Unit
        }

        activeAnalysisJob?.cancel()
        activeAnalysisJob = viewModelScope.launch {
            val completedIds = container.analysisRepository
                .getCompletedAssetIdsFromCheckpoints(sessionId)
                .toMutableSet()
            val accumulatedBundles = _uiState.value.bundlesByAssetId.toMutableMap()

            _uiState.update {
                it.copy(
                    isAnalyzing = true,
                    errorMessage = null,
                    statusMessage = "Analyzing ${analyzableAssets.size} video${if (analyzableAssets.size == 1) "" else "s"} offline…",
                    totalAssetCount = analyzableAssets.size,
                    completedAssetCount = completedIds.count { cid -> analyzableAssets.any { a -> a.id == cid } }
                )
            }

            try {
                analyzableAssets.forEachIndexed { index, asset ->
                    // Resume support: skip assets already persisted in Room checkpoint
                    if (asset.id in completedIds && accumulatedBundles.containsKey(asset.id)) {
                        return@forEachIndexed
                    }

                    container.mediaSessionRepository.updateAsset(
                        asset.copy(analysisStatus = AssetAnalysisStatus.ANALYZING, failureReason = null)
                    )

                    val result = container.resourceCoordinator.schedule(
                        priority = ProcessingPriority.BACKGROUND_ANALYSIS,
                        taskTag = "bg_analyze_${asset.id}"
                    ) {
                        container.localMediaIntelligenceOrchestrator.analyzeAsset(
                            asset = asset,
                            languageHint = "auto",
                            detailedMode = detailedMode,
                            onStageChanged = { stage ->
                                kotlinx.coroutines.withContext(container.dispatchers.io) {
                                    container.analysisRepository.saveCheckpoint(sessionId, asset.id, stage)
                                }
                                // Map per-asset extraction stages (1..6) cleanly across 0.02..0.76
                                val assetSlice = 0.74f / analyzableAssets.size.toFloat()
                                val stageRatio = (stage.stepIndex.coerceAtMost(6).toFloat() / 6f)
                                val smoothProgress = (0.02f + (index * assetSlice) + (stageRatio * assetSlice))
                                    .coerceIn(0.02f, 0.76f)
                                _uiState.update {
                                    it.copy(
                                        activeStage = stage,
                                        currentAssetName = asset.displayName,
                                        overallProgress = maxOf(it.overallProgress, smoothProgress)
                                    )
                                }
                            }
                        )
                    }

                    when (result) {
                        is OperationResult.Success -> {
                            accumulatedBundles[asset.id] = result.data
                            completedIds.add(asset.id)
                            kotlinx.coroutines.withContext(container.dispatchers.io) {
                                container.analysisRepository.saveAssetBundle(sessionId, result.data)
                                container.analysisRepository.saveCheckpoint(
                                    sessionId,
                                    asset.id,
                                    AnalysisPipelineStage.GENERATING_CANDIDATES
                                )
                                container.mediaSessionRepository.updateAsset(
                                    asset.copy(analysisStatus = AssetAnalysisStatus.COMPLETED, failureReason = null)
                                )
                            }
                            // Only run partial recompute off-main-thread when multiple assets exist
                            if (analyzableAssets.size > 1) {
                                recomputeCandidatesAndScores(
                                    sessionId = sessionId,
                                    bundles = accumulatedBundles.toMap(),
                                    reportStages = false
                                )
                            }
                            _uiState.update {
                                it.copy(
                                    bundlesByAssetId = accumulatedBundles.toMap(),
                                    completedAssetCount = completedIds.count { cid -> analyzableAssets.any { a -> a.id == cid } }
                                )
                            }
                        }
                        is OperationResult.Failure -> {
                            kotlinx.coroutines.withContext(container.dispatchers.io) {
                                container.mediaSessionRepository.updateAsset(
                                    asset.copy(
                                        analysisStatus = AssetAnalysisStatus.FAILED,
                                        failureReason = result.error.message
                                    )
                                )
                            }
                        }
                    }
                }

                // Final global ranking & montage preparation across all completed videos
                recomputeCandidatesAndScores(
                    sessionId = sessionId,
                    bundles = accumulatedBundles,
                    reportStages = true
                )

                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        activeStage = AnalysisPipelineStage.PREPARING_RESULTS,
                        overallProgress = 1f,
                        canResumeSession = false,
                        statusMessage = "Found ${it.rankedEntries.size} highlight moments across ${accumulatedBundles.size} video${if (accumulatedBundles.size == 1) "" else "s"}."
                    )
                }
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        canResumeSession = completedIds.isNotEmpty() && completedIds.size < analyzableAssets.size,
                        statusMessage = "Analysis paused. Finished videos are saved so you can resume anytime."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        errorMessage = e.message ?: "Could not finish offline analysis."
                    )
                }
            }
        }
    }

    fun cancelAnalysis() {
        activeAnalysisJob?.cancel()
        container.resourceCoordinator.cancelAllBackgroundTasks()
    }

    fun updateScoringPreset(preset: ClipScoringPreset) {
        _uiState.update { it.copy(scoringPreset = preset) }
        val sessionId = _uiState.value.sessionId ?: return
        val bundles = _uiState.value.bundlesByAssetId
        if (bundles.isNotEmpty()) {
            viewModelScope.launch {
                recomputeCandidatesAndScores(sessionId, bundles, reportStages = false)
            }
        }
    }

    fun updateTargetDuration(duration: TargetClipDuration) {
        _uiState.update { it.copy(targetDuration = duration) }
        val sessionId = _uiState.value.sessionId ?: return
        val bundles = _uiState.value.bundlesByAssetId
        if (bundles.isNotEmpty()) {
            viewModelScope.launch {
                recomputeCandidatesAndScores(sessionId, bundles, reportStages = false)
            }
        }
    }

    fun updateMontageStrategy(strategy: MontageStrategy) {
        _uiState.update { it.copy(montageStrategy = strategy) }
    }

    fun updatePromptText(text: String) {
        _uiState.update { it.copy(promptText = text) }
    }

    fun toggleClipSelection(candidateId: String) {
        _uiState.update { state ->
            val updated = if (candidateId in state.selectedCandidateIds) {
                state.selectedCandidateIds - candidateId
            } else {
                state.selectedCandidateIds + candidateId
            }
            state.copy(selectedCandidateIds = updated)
        }
    }

    fun adjustCandidateRange(candidateId: String, deltaStartMs: Long, deltaEndMs: Long) {
        _uiState.update { state ->
            val updated = state.rankedEntries.map { entry ->
                if (entry.candidate.id != candidateId) return@map entry
                val maxDur = state.bundlesByAssetId[entry.candidate.sourceAssetId]?.probe?.durationMs
                    ?: entry.candidate.endTimeMs
                val newStart = (entry.candidate.startTimeMs + deltaStartMs)
                    .coerceIn(0L, (entry.candidate.endTimeMs - 1_500L).coerceAtLeast(0L))
                val newEnd = (entry.candidate.endTimeMs + deltaEndMs)
                    .coerceIn(newStart + 1_500L, maxDur.coerceAtLeast(newStart + 1_500L))
                entry.copy(
                    candidate = entry.candidate.copy(startTimeMs = newStart, endTimeMs = newEnd),
                    score = entry.score.copy(startTimeMs = newStart, endTimeMs = newEnd)
                )
            }
            state.copy(rankedEntries = updated)
        }
    }

    fun generatePromptPlan() {
        val state = _uiState.value
        val sessionId = state.sessionId ?: return
        val bundles = state.bundlesByAssetId.values.toList()
        if (bundles.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Analyze your videos first so we can plan the montage.") }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    statusMessage = "Gemini AI is planning your highlight montage…",
                    errorMessage = null
                )
            }
            val result = kotlinx.coroutines.withContext(container.dispatchers.default) {
                container.promptToEditPlanner.generateEditPlan(
                    prompt = state.promptText.ifBlank { "Create a 30s vertical highlight reel with bold captions" },
                    bundles = bundles,
                    rankedScores = state.rankedEntries.map { it.score },
                    allowCloudAssist = true
                )
            }
            when (result) {
                is OperationResult.Success -> {
                    kotlinx.coroutines.withContext(container.dispatchers.io) {
                        container.analysisRepository.saveEditPlan(sessionId, result.data)
                    }
                    _uiState.update {
                        it.copy(
                            generatedPlan = result.data,
                            statusMessage = "${result.data.plannerSource}: ${result.data.summary}",
                            errorMessage = null
                        )
                    }
                }
                is OperationResult.Failure -> {
                    _uiState.update { it.copy(errorMessage = result.error.message) }
                }
            }
        }
    }

    fun openMontageInStudio(onProjectReady: (String) -> Unit) {
        val state = _uiState.value
        if (state.rankedEntries.isEmpty() && state.generatedPlan == null) {
            _uiState.update { it.copy(errorMessage = "Run offline analysis first to find highlight clips.") }
            return
        }
        viewModelScope.launch {
            val assetsById = state.assets.associateBy { it.id }
            val planToUse = state.generatedPlan ?: buildMontageEditPlan(state)
            val project = EditPlanToProjectBuilder.buildProject(
                plan = planToUse,
                assetsById = assetsById,
                bundlesByAssetId = state.bundlesByAssetId,
                projectName = "Smart Montage",
                autoReframeEngine = container.autoReframeEngine
            )
            container.projectRepository.saveProject(project)
            onProjectReady(project.id)
        }
    }

    fun dismissMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    private fun buildMontageEditPlan(state: ClipStudioUiState): EditPlan {
        val chosenEntries = if (state.selectedCandidateIds.isNotEmpty()) {
            state.rankedEntries.filter { it.candidate.id in state.selectedCandidateIds }
        } else {
            MultiVideoRankerAndMontageBuilder.buildMontage(
                globalEntries = state.rankedEntries,
                strategy = state.montageStrategy,
                maxClips = 6,
                maxTotalDurationMs = (state.targetDuration.targetSeconds * 3L * 1_000L).coerceIn(30_000L, 120_000L)
            ).selectedClips
        }
        val clips = chosenEntries.mapIndexed { idx, entry ->
            EditPlanClipInstruction(
                sourceAssetId = entry.candidate.sourceAssetId,
                startTimeMs = entry.candidate.startTimeMs,
                endTimeMs = entry.candidate.endTimeMs,
                timelineOrder = idx,
                motionPresetId = "KEN_BURNS",
                transitionType = "CROSS_DISSOLVE",
                transitionDurationMs = 350L,
                reframeTarget = "ACTIVE_SPEAKER",
                reason = entry.score.explanation
            )
        }
        return EditPlan(
            id = "montage_${UUID.randomUUID().toString().take(8)}",
            prompt = state.montageStrategy.label,
            targetDurationSec = (clips.sumOf { it.endTimeMs - it.startTimeMs } / 1000L).toInt().coerceAtLeast(10),
            aspectRatioLabel = "9:16",
            clips = clips,
            summary = "${clips.size} clips combined using ${state.montageStrategy.label}."
        )
    }

    private suspend fun recomputeCandidatesAndScores(
        sessionId: String,
        bundles: Map<String, AssetIntelligenceBundle>,
        reportStages: Boolean
    ) {
        val state = _uiState.value
        val assetsSnapshot = state.assets.associateBy { it.id }

        if (reportStages) {
            _uiState.update {
                it.copy(
                    activeStage = AnalysisPipelineStage.GENERATING_CANDIDATES,
                    overallProgress = maxOf(it.overallProgress, 0.80f),
                    statusMessage = "Finding top highlight moments…"
                )
            }
        }

        val allCandidates = kotlinx.coroutines.withContext(container.dispatchers.default) {
            val generated = mutableListOf<ClipCandidate>()
            for (bundle in bundles.values) {
                val topics = bundle.transcript?.let {
                    container.transcriptSegmentationEngine.segmentTopics(it)
                }.orEmpty()
                val raw = container.clipCandidateGenerator.generateCandidates(
                    bundle = bundle,
                    topics = topics,
                    targetDuration = state.targetDuration
                )
                generated.addAll(ClipDeduplicator.deduplicateSameAsset(raw))
            }
            generated
        }

        if (reportStages) {
            _uiState.update {
                it.copy(
                    activeStage = AnalysisPipelineStage.SCORING,
                    overallProgress = maxOf(it.overallProgress, 0.89f),
                    statusMessage = "Scoring pacing, framing & energy…"
                )
            }
        }

        val (scores, ranked) = kotlinx.coroutines.withContext(container.dispatchers.default) {
            val scored = container.clipScoringEngine.scoreCandidates(
                candidates = allCandidates,
                bundlesByAssetId = bundles,
                preset = state.scoringPreset
            )
            val indexed = MultiVideoRankerAndMontageBuilder.buildGlobalIndex(
                candidates = allCandidates,
                scores = scored,
                assetsById = assetsSnapshot
            )
            scored to indexed
        }

        if (reportStages) {
            _uiState.update {
                it.copy(
                    activeStage = AnalysisPipelineStage.PREPARING_RESULTS,
                    overallProgress = maxOf(it.overallProgress, 0.96f),
                    statusMessage = "Preparing highlight cards…"
                )
            }
        }

        kotlinx.coroutines.withContext(container.dispatchers.io) {
            container.analysisRepository.saveCandidatesAndScores(sessionId, allCandidates, scores)
            bundles.keys.forEach { assetId ->
                container.analysisRepository.saveCheckpoint(
                    sessionId,
                    assetId,
                    AnalysisPipelineStage.PREPARING_RESULTS
                )
            }
        }

        _uiState.update {
            it.copy(
                rankedEntries = ranked,
                selectedCandidateIds = it.selectedCandidateIds.ifEmpty {
                    ranked.take(3).map { entry -> entry.candidate.id }.toSet()
                }
            )
        }
    }

    companion object {
        fun factory(container: KimoContainer): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ClipStudioViewModel(container) as T
            }
        }
    }
}
