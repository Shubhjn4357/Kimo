package com.kimo.core.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "clip_sessions")
data class ClipSessionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val assetIdsJson: String,
    val stage: String,
    val progress: Float,
    val isRunning: Boolean,
    val completedAssetIdsJson: String,
    val errorMessage: String?,
    val createdAtMs: Long,
    val updatedAtMs: Long
)

@Entity(
    tableName = "media_assets",
    indices = [
        Index(value = ["sessionId"]),
        Index(value = ["checksum"])
    ]
)
data class MediaAssetEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val uri: String,
    val displayName: String,
    val mimeType: String,
    val mediaKind: String,
    val fileSize: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val frameRate: Float,
    val videoCodec: String?,
    val audioCodec: String?,
    val audioAvailable: Boolean,
    val importTimestamp: Long,
    val analysisStatus: String,
    val thumbnailReference: String?,
    val checksum: String,
    val rotationDegrees: Int,
    val bitrateBps: Long,
    val isVariableFrameRate: Boolean,
    val orderIndex: Int,
    val failureReason: String?
)

@Dao
interface ClipSessionDao {
    @Query("SELECT * FROM clip_sessions ORDER BY updatedAtMs DESC")
    fun observeAllSessions(): Flow<List<ClipSessionEntity>>

    @Query("SELECT * FROM clip_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSessionById(sessionId: String): ClipSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: ClipSessionEntity)

    @Query("DELETE FROM clip_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: String)
}

@Dao
interface MediaAssetDao {
    @Query("SELECT * FROM media_assets WHERE sessionId = :sessionId ORDER BY orderIndex ASC")
    fun observeAssetsForSession(sessionId: String): Flow<List<MediaAssetEntity>>

    @Query("SELECT * FROM media_assets WHERE sessionId = :sessionId ORDER BY orderIndex ASC")
    suspend fun getAssetsForSession(sessionId: String): List<MediaAssetEntity>

    @Query("SELECT * FROM media_assets WHERE checksum = :checksum AND checksum != '' LIMIT 1")
    suspend fun findByChecksum(checksum: String): MediaAssetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAsset(asset: MediaAssetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(assets: List<MediaAssetEntity>)

    @Query("DELETE FROM media_assets WHERE sessionId = :sessionId AND id = :assetId")
    suspend fun deleteAssetFromSession(sessionId: String, assetId: String)
}
