package com.kimo.core.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "analysis_bundles",
    indices = [Index(value = ["sessionId"])]
)
data class AnalysisBundleEntity(
    @PrimaryKey val assetId: String,
    val sessionId: String,
    val bundleJson: String,
    val detailedModeUsed: Boolean,
    val analyzedAtMs: Long
)

@Entity(
    tableName = "clip_candidates",
    indices = [
        Index(value = ["sessionId"]),
        Index(value = ["sourceAssetId"])
    ]
)
data class ClipCandidateEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val sourceAssetId: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val overallScore: Float,
    val candidateJson: String,
    val scoreJson: String
)

@Entity(
    tableName = "edit_plans",
    indices = [Index(value = ["sessionId"])]
)
data class EditPlanEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val planJson: String,
    val createdAtMs: Long
)

@Entity(tableName = "export_history")
data class ExportHistoryEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val projectName: String,
    val outputUri: String?,
    val resolutionLabel: String,
    val durationMs: Long,
    val succeeded: Boolean,
    val errorMessage: String?,
    val exportedAtMs: Long
)

@Entity(
    tableName = "analysis_checkpoints",
    primaryKeys = ["sessionId", "assetId"]
)
data class AnalysisCheckpointEntity(
    val sessionId: String,
    val assetId: String,
    val lastCompletedStage: String,
    val updatedAtMs: Long
)

@Dao
interface AnalysisBundleDao {
    @Query("SELECT * FROM analysis_bundles WHERE sessionId = :sessionId ORDER BY analyzedAtMs DESC")
    fun observeForSession(sessionId: String): Flow<List<AnalysisBundleEntity>>

    @Query("SELECT * FROM analysis_bundles WHERE sessionId = :sessionId ORDER BY analyzedAtMs DESC")
    suspend fun getForSession(sessionId: String): List<AnalysisBundleEntity>

    @Query("SELECT * FROM analysis_bundles WHERE assetId = :assetId LIMIT 1")
    suspend fun getByAssetId(assetId: String): AnalysisBundleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AnalysisBundleEntity)

    @Query("DELETE FROM analysis_bundles WHERE sessionId = :sessionId")
    suspend fun deleteForSession(sessionId: String)
}

@Dao
interface ClipCandidateDao {
    @Query("SELECT * FROM clip_candidates WHERE sessionId = :sessionId ORDER BY overallScore DESC")
    fun observeForSession(sessionId: String): Flow<List<ClipCandidateEntity>>

    @Query("SELECT * FROM clip_candidates WHERE sessionId = :sessionId ORDER BY overallScore DESC")
    suspend fun getForSession(sessionId: String): List<ClipCandidateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<ClipCandidateEntity>)

    @Query("DELETE FROM clip_candidates WHERE sessionId = :sessionId")
    suspend fun deleteForSession(sessionId: String)
}

@Dao
interface EditPlanDao {
    @Query("SELECT * FROM edit_plans WHERE sessionId = :sessionId ORDER BY createdAtMs DESC LIMIT 1")
    suspend fun getLatestForSession(sessionId: String): EditPlanEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: EditPlanEntity)

    @Query("DELETE FROM edit_plans WHERE sessionId = :sessionId")
    suspend fun deleteForSession(sessionId: String)
}

@Dao
interface ExportHistoryDao {
    @Query("SELECT * FROM export_history ORDER BY exportedAtMs DESC LIMIT 50")
    fun observeHistory(): Flow<List<ExportHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ExportHistoryEntity)
}

@Dao
interface AnalysisCheckpointDao {
    @Query("SELECT * FROM analysis_checkpoints WHERE sessionId = :sessionId")
    suspend fun getCheckpoints(sessionId: String): List<AnalysisCheckpointEntity>

    @Query("SELECT * FROM analysis_checkpoints WHERE sessionId = :sessionId AND assetId = :assetId LIMIT 1")
    suspend fun getCheckpoint(sessionId: String, assetId: String): AnalysisCheckpointEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AnalysisCheckpointEntity)

    @Query("DELETE FROM analysis_checkpoints WHERE sessionId = :sessionId")
    suspend fun clearSession(sessionId: String)
}
