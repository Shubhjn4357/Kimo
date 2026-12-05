package com.kimo.core.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val creationMode: String,
    val aspectRatioLabel: String,
    val resolutionLabel: String,
    val durationUs: Long,
    val assetCount: Int,
    val noiseCleanEnabled: Boolean,
    val projectFilePath: String,
    val thumbnailUri: String?,
    val exportThumbnailPath: String? = null,
    val isFavorite: Boolean = false,
    val status: String = "DRAFT",
    val frameRate: Int = 30,
    val folderName: String = "",
    val schemaVersion: Int,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "model_registry")
data class ModelRegistryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    val version: String,
    val approxSizeMb: Double,
    val installStatus: String,
    val localPath: String?,
    val verifiedSha256: String?,
    val updatedAt: Long
)

@Entity(tableName = "ai_cache")
data class AiCacheEntity(
    @PrimaryKey val cacheKey: String,
    val assetId: String,
    val modelId: String,
    val modelVersion: String,
    val payloadJson: String,
    val createdAt: Long
)

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC")
    fun observeAllProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(entity: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProjectById(id: String)

    @Query("UPDATE projects SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("UPDATE projects SET status = :status WHERE id = :id")
    suspend fun setStatus(id: String, status: String)

    @Query("UPDATE projects SET folderName = :folderName, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setFolder(id: String, folderName: String, updatedAt: Long)
}

@Dao
interface ModelRegistryDao {
    @Query("SELECT * FROM model_registry ORDER BY category ASC, name ASC")
    fun observeAllModels(): Flow<List<ModelRegistryEntity>>

    @Query("SELECT * FROM model_registry WHERE id = :id LIMIT 1")
    suspend fun getModelById(id: String): ModelRegistryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(models: List<ModelRegistryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(model: ModelRegistryEntity)
}

@Dao
interface AiCacheDao {
    @Query("SELECT * FROM ai_cache WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun getByKey(cacheKey: String): AiCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: AiCacheEntity)

    @Query("DELETE FROM ai_cache WHERE assetId = :assetId")
    suspend fun deleteForAsset(assetId: String)
}
