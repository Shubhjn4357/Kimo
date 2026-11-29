package com.kimo.domain.repository

import com.kimo.domain.analysis.AssetIntelligenceBundle
import com.kimo.domain.clipping.ClipCandidate
import com.kimo.domain.clipping.ClipScore
import com.kimo.domain.clipping.EditPlan
import com.kimo.domain.media.ClipAnalysisSession
import com.kimo.domain.media.StudioMediaAsset
import com.kimo.domain.model.DeviceCapabilityProfile
import com.kimo.domain.model.MarketplaceModelSpec
import com.kimo.domain.model.ModelLifecycleState
import com.kimo.domain.model.ModelRecommendation
import com.kimo.domain.model.ModelTask
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface MediaSessionRepository {
    fun observeAllSessions(): Flow<List<ClipAnalysisSession>>
    fun observeAssetsForSession(sessionId: String): Flow<List<StudioMediaAsset>>
    suspend fun createOrUpdateSession(session: ClipAnalysisSession, assets: List<StudioMediaAsset>)
    suspend fun addAssetsToSession(sessionId: String, assets: List<StudioMediaAsset>): List<StudioMediaAsset>
    suspend fun removeAssetFromSession(sessionId: String, assetId: String)
    suspend fun reorderSessionAssets(sessionId: String, orderedAssetIds: List<String>)
    suspend fun updateAsset(asset: StudioMediaAsset)
    suspend fun findByChecksum(checksum: String): StudioMediaAsset?
}

interface AnalysisRepository {
    fun observeBundlesForSession(sessionId: String): Flow<List<AssetIntelligenceBundle>>
    suspend fun saveAssetBundle(sessionId: String, bundle: AssetIntelligenceBundle)
    suspend fun getAssetBundle(assetId: String): AssetIntelligenceBundle?
    suspend fun saveCandidatesAndScores(
        sessionId: String,
        candidates: List<ClipCandidate>,
        scores: List<ClipScore>
    )
    fun observeScoresForSession(sessionId: String): Flow<List<ClipScore>>
    suspend fun saveEditPlan(sessionId: String, plan: EditPlan)
    suspend fun getLatestEditPlan(sessionId: String): EditPlan?
}

interface ModelMarketplaceRepository {
    val catalog: List<MarketplaceModelSpec>
    val lifecycleStates: StateFlow<Map<String, ModelLifecycleState>>
    fun recommendModelsForTask(
        task: ModelTask,
        device: DeviceCapabilityProfile,
        languageCode: String? = null
    ): List<ModelRecommendation>
    suspend fun updateModelState(modelId: String, state: ModelLifecycleState)
}

enum class ProcessingPriority(val rank: Int) {
    INTERACTIVE_PLAYBACK(1),
    INTERACTIVE_EDITING(2),
    USER_REQUESTED_INFERENCE(3),
    BACKGROUND_ANALYSIS(4),
    THUMBNAIL_GENERATION(5),
    CACHE_MAINTENANCE(6)
}

data class ResourceSnapshot(
    val availableMemoryMb: Int,
    val totalMemoryMb: Int,
    val isLowMemory: Boolean,
    val thermalStatusCode: Int,
    val isThermalThrottled: Boolean,
    val availableStorageMb: Long,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val isAppForeground: Boolean
)

interface ResourceCoordinatorPort {
    val snapshot: StateFlow<ResourceSnapshot>
    suspend fun <T> schedule(
        priority: ProcessingPriority,
        taskTag: String,
        block: suspend () -> T
    ): T
    fun recommendedConcurrency(priority: ProcessingPriority): Int
    fun refreshSnapshot()
}
