package com.kimo.feature.camera.data.repository

import android.content.Context
import android.net.Uri
import com.kimo.core.database.CameraPreferencesDataStore
import com.kimo.core.database.CameraRecordingDao
import com.kimo.core.database.CameraRecordingEntity
import com.kimo.core.database.CreatorIdeaDao
import com.kimo.core.database.CreatorIdeaEntity
import com.kimo.core.database.PersistedCameraStudioPrefs
import com.kimo.core.database.StoryboardSceneDao
import com.kimo.core.database.StoryboardSceneEntity
import com.kimo.core.database.TeleprompterScriptDao
import com.kimo.core.database.TeleprompterScriptEntity
import com.kimo.feature.camera.domain.model.CameraLensFacing
import com.kimo.feature.camera.domain.model.CameraQualityConfig
import com.kimo.feature.camera.domain.model.CreatorIdea
import com.kimo.feature.camera.domain.model.ProPresetSlot
import com.kimo.feature.camera.domain.model.RecordedTake
import com.kimo.feature.camera.domain.model.SavedFramePreset
import com.kimo.feature.camera.domain.model.SavedProPreset
import com.kimo.feature.camera.domain.model.StoryboardScene
import com.kimo.feature.camera.domain.model.TeleprompterConfig
import com.kimo.feature.camera.domain.model.TeleprompterScript
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.UUID

class CameraStudioRepository(
    private val context: Context,
    private val scriptDao: TeleprompterScriptDao,
    private val recordingDao: CameraRecordingDao,
    private val storyboardDao: StoryboardSceneDao,
    private val ideaDao: CreatorIdeaDao,
    private val prefsDataStore: CameraPreferencesDataStore
) {
    val preferencesFlow: Flow<PersistedCameraStudioPrefs> = prefsDataStore.prefsFlow

    val scriptsFlow: Flow<List<TeleprompterScript>> = scriptDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val recordingsFlow: Flow<List<RecordedTake>> = recordingDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val storyboardFlow: Flow<List<StoryboardScene>> = storyboardDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val ideasFlow: Flow<List<CreatorIdea>> = ideaDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun saveQuality(config: CameraQualityConfig) = prefsDataStore.saveQuality(config)
    suspend fun saveTeleprompter(config: TeleprompterConfig) = prefsDataStore.saveTeleprompter(config)
    suspend fun saveFavoriteFilters(ids: Set<String>) = prefsDataStore.saveFavoriteFilters(ids)
    suspend fun saveFavoriteTemplates(ids: Set<String>) = prefsDataStore.saveFavoriteTemplates(ids)
    suspend fun saveLastActiveScriptId(id: String?) = prefsDataStore.saveLastActiveScriptId(id)
    suspend fun saveProPresets(presets: Map<ProPresetSlot, SavedProPreset>) = prefsDataStore.saveProPresets(presets)
    suspend fun saveFramePresets(presets: List<SavedFramePreset>) = prefsDataStore.saveFramePresets(presets)

    suspend fun upsertScript(script: TeleprompterScript): TeleprompterScript {
        val now = System.currentTimeMillis()
        val id = script.id.ifBlank { "scr_${UUID.randomUUID().toString().take(8)}" }
        val wordCount = script.body.trim().split(Regex("\\s+")).count { it.isNotBlank() }
        val entity = TeleprompterScriptEntity(
            id = id,
            title = script.title.ifBlank { "Untitled Script" },
            body = script.body,
            category = script.category.ifBlank { "Talking Head" },
            isFavorite = script.isFavorite,
            lastScrollOffsetPx = script.lastScrollOffsetPx,
            wordCount = wordCount,
            createdAtMs = now,
            updatedAtMs = now
        )
        scriptDao.upsert(entity)
        return entity.toDomain()
    }

    suspend fun deleteScript(id: String) = scriptDao.deleteById(id)

    suspend fun importScriptFromTextUri(uri: Uri): TeleprompterScript? = withContext(Dispatchers.IO) {
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream)).readText()
            }?.trim().orEmpty()
            if (text.isBlank()) return@runCatching null
            val displayTitle = uri.lastPathSegment
                ?.substringAfterLast('/')
                ?.substringBeforeLast('.')
                ?.take(48)
                ?.ifBlank { "Imported Script" }
                ?: "Imported Script"
            upsertScript(
                TeleprompterScript(
                    id = "scr_${UUID.randomUUID().toString().take(8)}",
                    title = displayTitle,
                    body = text,
                    category = "Imported"
                )
            )
        }.getOrNull()
    }

    suspend fun saveRecording(take: RecordedTake, projectId: String? = null) {
        recordingDao.upsert(
            CameraRecordingEntity(
                id = take.id,
                projectId = projectId,
                filePath = take.filePath,
                rawAudioPath = take.rawAudioPath,
                thumbnailPath = take.thumbnailPath,
                durationMs = take.durationMs,
                width = take.width,
                height = take.height,
                fps = take.fps,
                speedMultiplier = take.speedMultiplier,
                filterId = take.filterId,
                hasGreenScreen = take.hasGreenScreen,
                musicTitle = take.musicTitle,
                musicPath = take.musicPath,
                fileSizeBytes = take.fileSizeBytes,
                lensFacing = take.lensFacing.name,
                createdAtMs = take.createdAtMs
            )
        )
    }

    suspend fun deleteRecording(id: String) = recordingDao.deleteById(id)

    suspend fun upsertStoryboardScene(scene: StoryboardScene): StoryboardScene {
        val now = System.currentTimeMillis()
        val id = scene.id.ifBlank { "sb_${UUID.randomUUID().toString().take(8)}" }
        val entity = StoryboardSceneEntity(
            id = id,
            projectId = scene.projectId,
            orderIndex = scene.orderIndex,
            title = scene.title.ifBlank { "Scene ${scene.orderIndex + 1}" },
            notes = scene.notes,
            scriptText = scene.scriptText,
            recordingInstructions = scene.recordingInstructions,
            targetDurationSec = scene.targetDurationSec.coerceIn(2, 300),
            isCompleted = scene.isCompleted,
            recordedClipId = scene.recordedClipId,
            updatedAtMs = now
        )
        storyboardDao.upsert(entity)
        return entity.toDomain()
    }

    suspend fun reorderStoryboardScenes(scenes: List<StoryboardScene>) {
        val now = System.currentTimeMillis()
        storyboardDao.upsertAll(
            scenes.mapIndexed { index, s ->
                StoryboardSceneEntity(
                    id = s.id,
                    projectId = s.projectId,
                    orderIndex = index,
                    title = s.title,
                    notes = s.notes,
                    scriptText = s.scriptText,
                    recordingInstructions = s.recordingInstructions,
                    targetDurationSec = s.targetDurationSec,
                    isCompleted = s.isCompleted,
                    recordedClipId = s.recordedClipId,
                    updatedAtMs = now
                )
            }
        )
    }

    suspend fun deleteStoryboardScene(id: String) = storyboardDao.deleteById(id)

    suspend fun upsertIdea(idea: CreatorIdea): CreatorIdea {
        val now = System.currentTimeMillis()
        val id = idea.id.ifBlank { "idea_${UUID.randomUUID().toString().take(8)}" }
        val baseKind = if (idea.isShotList) "SHOT_LIST" else idea.kind.substringBefore("|").ifBlank { "NOTE" }
        val encodedKind = buildString {
            append(baseKind)
            if (!idea.linkedProjectId.isNullOrBlank()) {
                append("|proj:")
                append(idea.linkedProjectId.trim())
            }
        }
        val entity = CreatorIdeaEntity(
            id = id,
            title = idea.title.ifBlank { "Untitled Idea" },
            body = idea.body,
            kind = encodedKind,
            isFavorite = idea.isFavorite,
            linkedAssetPath = idea.linkedAssetPath,
            stickyColorHex = idea.stickyColorHex,
            collectionName = idea.collectionName.ifBlank { "General" },
            stickyOverlayNote = idea.stickyOverlayNote,
            isPinned = idea.isPinned,
            updatedAtMs = now
        )
        ideaDao.upsert(entity)
        return entity.toDomain()
    }

    suspend fun deleteIdea(id: String) = ideaDao.deleteById(id)

    suspend fun purgeForDeletedProject(
        projectId: String,
        assetPaths: List<String>,
        projectName: String
    ) {
        recordingDao.deleteByProjectId(projectId)
        storyboardDao.deleteByProjectId(projectId)
        val nonBlankPaths = assetPaths.filter { it.isNotBlank() }.distinct()
        if (nonBlankPaths.isNotEmpty()) {
            recordingDao.deleteByFilePaths(nonBlankPaths)
            ideaDao.deleteByLinkedAssetPaths(nonBlankPaths)
        }
        val trimmedName = projectName.trim()
        if (trimmedName.isNotEmpty()) {
            ideaDao.deleteByTitle(trimmedName)
        }
    }

    private fun TeleprompterScriptEntity.toDomain() = TeleprompterScript(
        id = id,
        title = title,
        body = body,
        category = category,
        isFavorite = isFavorite,
        lastScrollOffsetPx = lastScrollOffsetPx,
        updatedAtMs = updatedAtMs
    )

    private fun CameraRecordingEntity.toDomain() = RecordedTake(
        id = id,
        filePath = filePath,
        rawAudioPath = rawAudioPath,
        thumbnailPath = thumbnailPath,
        durationMs = durationMs,
        width = width,
        height = height,
        fps = fps,
        speedMultiplier = speedMultiplier,
        filterId = filterId,
        hasGreenScreen = hasGreenScreen,
        musicTitle = musicTitle,
        musicPath = musicPath,
        fileSizeBytes = fileSizeBytes,
        lensFacing = if (lensFacing == CameraLensFacing.BACK.name) CameraLensFacing.BACK else CameraLensFacing.FRONT,
        createdAtMs = createdAtMs
    )

    private fun StoryboardSceneEntity.toDomain() = StoryboardScene(
        id = id,
        projectId = projectId,
        orderIndex = orderIndex,
        title = title,
        notes = notes,
        scriptText = scriptText,
        recordingInstructions = recordingInstructions,
        targetDurationSec = targetDurationSec,
        isCompleted = isCompleted,
        recordedClipId = recordedClipId,
        updatedAtMs = updatedAtMs
    )

    private fun CreatorIdeaEntity.toDomain(): CreatorIdea {
        val parts = kind.split("|")
        val baseKind = parts.firstOrNull().orEmpty().ifBlank { "NOTE" }
        val linkedProj = parts.firstOrNull { it.startsWith("proj:") }?.removePrefix("proj:")?.takeIf { it.isNotBlank() }
        return CreatorIdea(
            id = id,
            title = title,
            body = body,
            kind = baseKind,
            isFavorite = isFavorite,
            linkedAssetPath = linkedAssetPath,
            stickyColorHex = stickyColorHex,
            collectionName = collectionName,
            stickyOverlayNote = stickyOverlayNote,
            isPinned = isPinned,
            updatedAtMs = updatedAtMs,
            isShotList = baseKind == "SHOT_LIST",
            linkedProjectId = linkedProj
        )
    }
}
