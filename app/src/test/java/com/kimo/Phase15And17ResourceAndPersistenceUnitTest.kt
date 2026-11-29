package com.kimo

import com.kimo.core.database.AnalysisBundleDao
import com.kimo.core.database.AnalysisBundleEntity
import com.kimo.core.database.AnalysisCheckpointDao
import com.kimo.core.database.AnalysisCheckpointEntity
import com.kimo.core.database.ClipCandidateDao
import com.kimo.core.database.ClipCandidateEntity
import com.kimo.core.database.EditPlanDao
import com.kimo.core.database.EditPlanEntity
import com.kimo.core.database.ExportHistoryDao
import com.kimo.core.database.ExportHistoryEntity
import com.kimo.core.resourcemanager.ResourceCoordinator
import com.kimo.data.repositories.AnalysisRepositoryImpl
import com.kimo.domain.analysis.AssetIntelligenceBundle
import com.kimo.domain.analysis.MediaProbeReport
import com.kimo.domain.analysis.VisualQualitySummary
import com.kimo.domain.clipping.ClipCandidate
import com.kimo.domain.clipping.ClipScore
import com.kimo.domain.clipping.EditPlan
import com.kimo.domain.clipping.EditPlanClipInstruction
import com.kimo.domain.common.DomainErrorCode
import com.kimo.domain.common.OperationResult
import com.kimo.domain.media.AnalysisPipelineStage
import com.kimo.domain.repository.ProcessingPriority
import com.kimo.domain.repository.ResourceSnapshot
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class Phase15And17ResourceAndPersistenceUnitTest {

    @Test
    fun phase15_resourceCoordinatorThrottlesUnderThermalAndLowMemoryAndBlocksLowStorage() = runBlocking {
        var currentSnap = ResourceSnapshot(
            availableMemoryMb = 300,
            totalMemoryMb = 4096,
            isLowMemory = true,
            thermalStatusCode = 3,
            isThermalThrottled = true,
            availableStorageMb = 80L,
            batteryPercent = 12,
            isCharging = false,
            isAppForeground = true
        )
        val coordinator = ResourceCoordinator(metricsProvider = { currentSnap })

        // Thermal/low-memory caps concurrency strictly to 1
        assertEquals(1, coordinator.recommendedConcurrency(ProcessingPriority.BACKGROUND_ANALYSIS))

        // Low storage fails preflight cleanly
        val lowStorageCheck = coordinator.verifyPreflightResources(requiredStorageMb = 120L, requiredRamMb = 250)
        assertTrue(lowStorageCheck is OperationResult.Failure)
        assertEquals(DomainErrorCode.INSUFFICIENT_STORAGE, (lowStorageCheck as OperationResult.Failure).error.code)

        // Low RAM fails preflight cleanly
        currentSnap = currentSnap.copy(availableStorageMb = 2_000L, availableMemoryMb = 180)
        val lowRamCheck = coordinator.verifyPreflightResources(requiredStorageMb = 120L, requiredRamMb = 250)
        assertTrue(lowRamCheck is OperationResult.Failure)
        assertEquals(DomainErrorCode.LOW_MEMORY, (lowRamCheck as OperationResult.Failure).error.code)

        // Healthy device allows bounded parallel work while single-decode mode stays bounded
        val maxObserved = AtomicInteger(0)
        val inFlight = AtomicInteger(0)
        currentSnap = currentSnap.copy(
            availableMemoryMb = 2_400,
            totalMemoryMb = 4_096,
            isLowMemory = false,
            thermalStatusCode = 0,
            isThermalThrottled = false,
            batteryPercent = 85
        )
        coordinator.refreshSnapshot()
        assertEquals(1, coordinator.recommendedConcurrency(ProcessingPriority.BACKGROUND_ANALYSIS))

        (1..4).map { idx ->
            async {
                coordinator.schedule(ProcessingPriority.BACKGROUND_ANALYSIS, "bg_asset_$idx") {
                    val now = inFlight.incrementAndGet()
                    maxObserved.updateAndGet { prev -> maxOf(prev, now) }
                    delay(20)
                    inFlight.decrementAndGet()
                    idx
                }
            }
        }.awaitAll()

        assertEquals(1, maxObserved.get())
    }

    @Test
    fun phase17_analysisRepositoryPersistsBundlesScoresEditPlansAndCheckpoints() = runBlocking {
        val repo = AnalysisRepositoryImpl(
            bundleDao = InMemoryBundleDao(),
            candidateDao = InMemoryCandidateDao(),
            editPlanDao = InMemoryEditPlanDao(),
            exportHistoryDao = InMemoryExportHistoryDao(),
            checkpointDao = InMemoryCheckpointDao()
        )
        val sessionId = "sess_offline_1"
        val bundle = AssetIntelligenceBundle(
            assetId = "vid_1",
            probe = MediaProbeReport("vid_1", 15_000L, 1920, 1080, 30f, false, "video/avc", "audio/mp4a-latm", true, 0, 16f / 9f, 4_000_000L),
            scenes = emptyList(),
            audio = null,
            transcript = null,
            tracks = emptyList(),
            visualQuality = VisualQualitySummary("vid_1", 0.8f, 0.8f, 0.8f, 0.8f, 0.3f, 0.2f),
            analyzedAtMs = 1_000L
        )
        repo.saveAssetBundle(sessionId, bundle)
        repo.saveCheckpoint(sessionId, "vid_1", AnalysisPipelineStage.PREPARING_RESULTS)
        repo.saveCheckpoint(sessionId, "vid_2", AnalysisPipelineStage.DETECTING_SCENES)

        val restoredBundle = repo.getAssetBundle("vid_1")
        assertNotNull(restoredBundle)
        assertEquals(15_000L, restoredBundle!!.probe.durationMs)

        // Only vid_1 finished all stages; vid_2 must resume after process death
        val completed = repo.getCompletedAssetIdsFromCheckpoints(sessionId)
        assertEquals(setOf("vid_1"), completed)

        val cand = ClipCandidate("c1", "vid_1", 1_000L, 8_000L, "Highlight")
        val score = ClipScore("c1", 86f, mapOf("visualQuality" to 86f), 0.9f, listOf("Sharp"), emptyList(), 1_000L, 8_000L, "vid_1", "Strong")
        repo.saveCandidatesAndScores(sessionId, listOf(cand), listOf(score))
        assertEquals(1, repo.observeScoresForSession(sessionId).first().size)

        val plan = EditPlan(
            id = "plan_1",
            prompt = "30s highlight",
            targetDurationSec = 30,
            clips = listOf(EditPlanClipInstruction("vid_1", 1_000L, 8_000L, 0, "KEN_BURNS"))
        )
        repo.saveEditPlan(sessionId, plan)
        assertEquals("plan_1", repo.getLatestEditPlan(sessionId)?.id)

        repo.recordExportHistory("proj_1", "Demo", "content://exports/demo.mp4", "1080p", 7_000L, true)
        assertEquals(1, repo.observeExportHistory().first().size)
    }

    private class InMemoryBundleDao : AnalysisBundleDao {
        private val flow = MutableStateFlow<List<AnalysisBundleEntity>>(emptyList())
        override fun observeForSession(sessionId: String): Flow<List<AnalysisBundleEntity>> =
            flow.map { list -> list.filter { it.sessionId == sessionId } }
        override suspend fun getForSession(sessionId: String) = flow.value.filter { it.sessionId == sessionId }
        override suspend fun getByAssetId(assetId: String) = flow.value.firstOrNull { it.assetId == assetId }
        override suspend fun upsert(entity: AnalysisBundleEntity) {
            flow.value = flow.value.filterNot { it.assetId == entity.assetId } + entity
        }
        override suspend fun deleteForSession(sessionId: String) {
            flow.value = flow.value.filterNot { it.sessionId == sessionId }
        }
    }

    private class InMemoryCandidateDao : ClipCandidateDao {
        private val flow = MutableStateFlow<List<ClipCandidateEntity>>(emptyList())
        override fun observeForSession(sessionId: String) =
            flow.map { list -> list.filter { it.sessionId == sessionId }.sortedByDescending { it.overallScore } }
        override suspend fun getForSession(sessionId: String) =
            flow.value.filter { it.sessionId == sessionId }.sortedByDescending { it.overallScore }
        override suspend fun upsertAll(entities: List<ClipCandidateEntity>) {
            val ids = entities.map { it.id }.toSet()
            flow.value = flow.value.filterNot { it.id in ids } + entities
        }
        override suspend fun deleteForSession(sessionId: String) {
            flow.value = flow.value.filterNot { it.sessionId == sessionId }
        }
    }

    private class InMemoryEditPlanDao : EditPlanDao {
        private val items = mutableListOf<EditPlanEntity>()
        override suspend fun getLatestForSession(sessionId: String) =
            items.filter { it.sessionId == sessionId }.maxByOrNull { it.createdAtMs }
        override suspend fun upsert(entity: EditPlanEntity) {
            items.removeAll { it.id == entity.id }
            items.add(entity)
        }
        override suspend fun deleteForSession(sessionId: String) {
            items.removeAll { it.sessionId == sessionId }
        }
    }

    private class InMemoryExportHistoryDao : ExportHistoryDao {
        private val flow = MutableStateFlow<List<ExportHistoryEntity>>(emptyList())
        override fun observeHistory(): Flow<List<ExportHistoryEntity>> = flow
        override suspend fun insert(entity: ExportHistoryEntity) {
            flow.value = listOf(entity) + flow.value
        }
    }

    private class InMemoryCheckpointDao : AnalysisCheckpointDao {
        private val items = mutableListOf<AnalysisCheckpointEntity>()
        override suspend fun getCheckpoints(sessionId: String) = items.filter { it.sessionId == sessionId }
        override suspend fun getCheckpoint(sessionId: String, assetId: String) =
            items.firstOrNull { it.sessionId == sessionId && it.assetId == assetId }
        override suspend fun upsert(entity: AnalysisCheckpointEntity) {
            items.removeAll { it.sessionId == entity.sessionId && it.assetId == entity.assetId }
            items.add(entity)
        }
        override suspend fun clearSession(sessionId: String) {
            items.removeAll { it.sessionId == sessionId }
        }
    }
}
