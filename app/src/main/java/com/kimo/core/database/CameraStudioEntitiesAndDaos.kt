package com.kimo.core.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "teleprompter_scripts")
data class TeleprompterScriptEntity(
    @PrimaryKey val id: String,
    val title: String,
    val body: String,
    val category: String,
    val isFavorite: Boolean = false,
    val lastScrollOffsetPx: Float = 0f,
    val wordCount: Int = 0,
    val createdAtMs: Long,
    val updatedAtMs: Long
)

@Entity(
    tableName = "camera_recordings",
    indices = [Index(value = ["projectId"]), Index(value = ["createdAtMs"])]
)
data class CameraRecordingEntity(
    @PrimaryKey val id: String,
    val projectId: String?,
    val filePath: String,
    val rawAudioPath: String?,
    val thumbnailPath: String?,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val fps: Int,
    val speedMultiplier: Float,
    val filterId: String?,
    val hasGreenScreen: Boolean,
    val musicTitle: String?,
    val musicPath: String?,
    val fileSizeBytes: Long,
    val lensFacing: String,
    val createdAtMs: Long
)

@Entity(
    tableName = "storyboard_scenes",
    indices = [Index(value = ["projectId"]), Index(value = ["orderIndex"])]
)
data class StoryboardSceneEntity(
    @PrimaryKey val id: String,
    val projectId: String?,
    val orderIndex: Int,
    val title: String,
    val notes: String,
    val scriptText: String,
    val recordingInstructions: String,
    val targetDurationSec: Int,
    val isCompleted: Boolean,
    val recordedClipId: String?,
    val updatedAtMs: Long
)

@Entity(tableName = "creator_ideas")
data class CreatorIdeaEntity(
    @PrimaryKey val id: String,
    val title: String,
    val body: String,
    val kind: String, // IDEA, DRAFT_SCRIPT, AUDIO_NOTE, TEMPLATE_NOTE
    val isFavorite: Boolean,
    val linkedAssetPath: String?,
    val stickyColorHex: Long = 0xFFC5B9FFL,
    val collectionName: String = "General",
    val stickyOverlayNote: String = "",
    val isPinned: Boolean = false,
    val updatedAtMs: Long
)

@Dao
interface TeleprompterScriptDao {
    @Query("SELECT * FROM teleprompter_scripts ORDER BY isFavorite DESC, updatedAtMs DESC")
    fun observeAll(): Flow<List<TeleprompterScriptEntity>>

    @Query("SELECT * FROM teleprompter_scripts WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TeleprompterScriptEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TeleprompterScriptEntity)

    @Query("DELETE FROM teleprompter_scripts WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface CameraRecordingDao {
    @Query("SELECT * FROM camera_recordings ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<CameraRecordingEntity>>

    @Query("SELECT * FROM camera_recordings WHERE projectId = :projectId ORDER BY createdAtMs ASC")
    fun observeForProject(projectId: String): Flow<List<CameraRecordingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CameraRecordingEntity)

    @Query("DELETE FROM camera_recordings WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM camera_recordings WHERE projectId = :projectId")
    suspend fun deleteByProjectId(projectId: String)

    @Query("DELETE FROM camera_recordings WHERE filePath IN (:filePaths)")
    suspend fun deleteByFilePaths(filePaths: List<String>)
}

@Dao
interface StoryboardSceneDao {
    @Query("SELECT * FROM storyboard_scenes ORDER BY orderIndex ASC, updatedAtMs DESC")
    fun observeAll(): Flow<List<StoryboardSceneEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: StoryboardSceneEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<StoryboardSceneEntity>)

    @Query("DELETE FROM storyboard_scenes WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM storyboard_scenes WHERE projectId = :projectId")
    suspend fun deleteByProjectId(projectId: String)
}

@Dao
interface CreatorIdeaDao {
    @Query("SELECT * FROM creator_ideas ORDER BY isPinned DESC, isFavorite DESC, updatedAtMs DESC")
    fun observeAll(): Flow<List<CreatorIdeaEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CreatorIdeaEntity)

    @Query("DELETE FROM creator_ideas WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM creator_ideas WHERE linkedAssetPath IN (:assetPaths)")
    suspend fun deleteByLinkedAssetPaths(assetPaths: List<String>)

    @Query("DELETE FROM creator_ideas WHERE title = :title")
    suspend fun deleteByTitle(title: String)
}
