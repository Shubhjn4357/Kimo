package com.kimo.data.repositories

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
import com.kimo.domain.analysis.AssetIntelligenceBundle
import com.kimo.domain.clipping.ClipCandidate
import com.kimo.domain.clipping.ClipScore
import com.kimo.domain.clipping.EditPlan
import com.kimo.domain.media.AnalysisPipelineStage
import com.kimo.domain.repository.AnalysisRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * Phase 17 Room-backed persistence repository for multi-video intelligence bundles,
 * ranked clip candidates, edit plans, export history, and process-death analysis checkpoints.
 */
class AnalysisRepositoryImpl(
    private val bundleDao: AnalysisBundleDao,
    private val candidateDao: ClipCandidateDao,
    private val editPlanDao: EditPlanDao,
    private val exportHistoryDao: ExportHistoryDao,
    private val checkpointDao: AnalysisCheckpointDao
) : AnalysisRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override fun observeBundlesForSession(sessionId: String): Flow<List<AssetIntelligenceBundle>> {
        return bundleDao.observeForSession(sessionId).map { rows ->
            rows.mapNotNull { row ->
                runCatching { json.decodeFromString<AssetIntelligenceBundle>(row.bundleJson) }.getOrNull()
            }
        }
    }

    suspend fun getBundlesForSession(sessionId: String): List<AssetIntelligenceBundle> {
        return bundleDao.getForSession(sessionId).mapNotNull { row ->
            runCatching { json.decodeFromString<AssetIntelligenceBundle>(row.bundleJson) }.getOrNull()
        }
    }

    override suspend fun saveAssetBundle(sessionId: String, bundle: AssetIntelligenceBundle) {
        bundleDao.upsert(
            AnalysisBundleEntity(
                assetId = bundle.assetId,
                sessionId = sessionId,
                bundleJson = json.encodeToString(bundle),
                detailedModeUsed = bundle.detailedModeUsed,
                analyzedAtMs = bundle.analyzedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis()
            )
        )
    }

    override suspend fun getAssetBundle(assetId: String): AssetIntelligenceBundle? {
        val row = bundleDao.getByAssetId(assetId) ?: return null
        return runCatching { json.decodeFromString<AssetIntelligenceBundle>(row.bundleJson) }.getOrNull()
    }

    override suspend fun saveCandidatesAndScores(
        sessionId: String,
        candidates: List<ClipCandidate>,
        scores: List<ClipScore>
    ) {
        val scoreMap = scores.associateBy { it.candidateId }
        val entities = candidates.mapNotNull { cand ->
            val score = scoreMap[cand.id] ?: return@mapNotNull null
            ClipCandidateEntity(
                id = cand.id,
                sessionId = sessionId,
                sourceAssetId = cand.sourceAssetId,
                startTimeMs = cand.startTimeMs,
                endTimeMs = cand.endTimeMs,
                overallScore = score.overallScore,
                candidateJson = json.encodeToString(cand),
                scoreJson = json.encodeToString(score)
            )
        }
        candidateDao.deleteForSession(sessionId)
        if (entities.isNotEmpty()) {
            candidateDao.upsertAll(entities)
        }
    }

    override fun observeScoresForSession(sessionId: String): Flow<List<ClipScore>> {
        return candidateDao.observeForSession(sessionId).map { rows ->
            rows.mapNotNull { row ->
                runCatching { json.decodeFromString<ClipScore>(row.scoreJson) }.getOrNull()
            }
        }
    }

    suspend fun getCandidatesAndScores(sessionId: String): Pair<List<ClipCandidate>, List<ClipScore>> {
        val rows = candidateDao.getForSession(sessionId)
        val cands = mutableListOf<ClipCandidate>()
        val scores = mutableListOf<ClipScore>()
        for (row in rows) {
            val c = runCatching { json.decodeFromString<ClipCandidate>(row.candidateJson) }.getOrNull()
            val s = runCatching { json.decodeFromString<ClipScore>(row.scoreJson) }.getOrNull()
            if (c != null && s != null) {
                cands.add(c)
                scores.add(s)
            }
        }
        return cands to scores
    }

    override suspend fun saveEditPlan(sessionId: String, plan: EditPlan) {
        editPlanDao.upsert(
            EditPlanEntity(
                id = plan.id,
                sessionId = sessionId,
                planJson = json.encodeToString(plan),
                createdAtMs = System.currentTimeMillis()
            )
        )
    }

    override suspend fun getLatestEditPlan(sessionId: String): EditPlan? {
        val row = editPlanDao.getLatestForSession(sessionId) ?: return null
        return runCatching { json.decodeFromString<EditPlan>(row.planJson) }.getOrNull()
    }

    suspend fun saveCheckpoint(sessionId: String, assetId: String, stage: AnalysisPipelineStage) {
        checkpointDao.upsert(
            AnalysisCheckpointEntity(
                sessionId = sessionId,
                assetId = assetId,
                lastCompletedStage = stage.name,
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun getCompletedAssetIdsFromCheckpoints(sessionId: String): Set<String> {
        return checkpointDao.getCheckpoints(sessionId)
            .filter { it.lastCompletedStage == AnalysisPipelineStage.PREPARING_RESULTS.name }
            .map { it.assetId }
            .toSet()
    }

    suspend fun clearSessionCheckpoints(sessionId: String) {
        checkpointDao.clearSession(sessionId)
    }

    suspend fun recordExportHistory(
        projectId: String,
        projectName: String,
        outputUri: String?,
        resolutionLabel: String,
        durationMs: Long,
        succeeded: Boolean,
        errorMessage: String? = null
    ) {
        exportHistoryDao.insert(
            ExportHistoryEntity(
                id = "exp_${UUID.randomUUID().toString().take(8)}",
                projectId = projectId,
                projectName = projectName,
                outputUri = outputUri,
                resolutionLabel = resolutionLabel,
                durationMs = durationMs,
                succeeded = succeeded,
                errorMessage = errorMessage,
                exportedAtMs = System.currentTimeMillis()
            )
        )
    }

    fun observeExportHistory(): Flow<List<ExportHistoryEntity>> = exportHistoryDao.observeHistory()
}
