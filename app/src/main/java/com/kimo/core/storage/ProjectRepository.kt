package com.kimo.core.storage

import android.content.Context
import com.kimo.core.database.ProjectDao
import com.kimo.core.database.ProjectEntity
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.BrandKitSpec
import com.kimo.core.model.CreationMode
import com.kimo.core.model.EditorProject
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.NoiseCleanPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class ProjectRepository(
    private val context: Context,
    private val projectDao: ProjectDao
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val projectsDir: File by lazy {
        File(context.filesDir, "projects").apply { mkdirs() }
    }

    fun observeProjects(): Flow<List<ProjectEntity>> = projectDao.observeAllProjects()

    suspend fun createProject(
        name: String,
        notes: String = "",
        creationMode: CreationMode = CreationMode.VIDEO_EDIT,
        aspectRatio: AspectRatioPreset = AspectRatioPreset.PORTRAIT_9_16,
        resolution: ExportResolution = ExportResolution.FHD_1080P,
        noiseCleanEnabled: Boolean = true,
        noiseCleanPreset: NoiseCleanPreset = NoiseCleanPreset.STUDIO_SPEECH,
        presetId: String? = null,
        brandKit: BrandKitSpec = BrandKitSpec()
    ): EditorProject = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val id = "proj_${UUID.randomUUID().toString().take(8)}"
        val resolvedName = name.trim().ifEmpty {
            when (creationMode) {
                CreationMode.IMAGE_MOTION -> "Motion Story"
                CreationMode.VIDEO_EDIT -> "Untitled Reel"
                CreationMode.MULTI_CLIP -> "Multi-Clip Edit"
                CreationMode.BRAND_TEMPLATE -> "Brand Motion"
            }
        }
        val project = EditorProject(
            id = id,
            name = resolvedName,
            notes = notes.trim(),
            creationMode = creationMode,
            aspectRatio = aspectRatio,
            targetResolution = resolution,
            width = aspectRatio.width,
            height = aspectRatio.height,
            brandKit = brandKit,
            appliedPresetId = presetId,
            durationUs = if (creationMode == CreationMode.IMAGE_MOTION) 5_000_000L else 0L,
            createdAt = now,
            updatedAt = now
        )
        saveProject(project, noiseCleanEnabled = noiseCleanEnabled, noiseCleanPreset = noiseCleanPreset)
        project
    }

    suspend fun saveProject(
        project: EditorProject,
        noiseCleanEnabled: Boolean? = null,
        noiseCleanPreset: NoiseCleanPreset? = null
    ) = withContext(Dispatchers.IO) {
        val updated = project.copy(updatedAt = System.currentTimeMillis())
        val targetFile = File(projectsDir, "${updated.id}.json")
        val tmpFile = File(projectsDir, "${updated.id}.json.tmp")
        tmpFile.writeText(json.encodeToString(updated))
        if (!tmpFile.renameTo(targetFile)) {
            tmpFile.copyTo(targetFile, overwrite = true)
            tmpFile.delete()
        }

        val existing = projectDao.getProjectById(updated.id)
        val hasNoiseClean = noiseCleanEnabled
            ?: updated.tracks.flatMap { it.clips }.any { it.audioEnhancement.noiseCleanEnabled }
            || (existing?.noiseCleanEnabled ?: true)

        val entity = ProjectEntity(
            id = updated.id,
            name = updated.name,
            creationMode = updated.creationMode.name,
            aspectRatioLabel = updated.aspectRatio.label,
            resolutionLabel = updated.targetResolution.label,
            durationUs = updated.durationUs,
            assetCount = updated.assets.size,
            noiseCleanEnabled = hasNoiseClean,
            projectFilePath = targetFile.absolutePath,
            thumbnailUri = updated.assets.firstOrNull()?.uri,
            schemaVersion = updated.version,
            createdAt = updated.createdAt,
            updatedAt = updated.updatedAt
        )
        projectDao.upsertProject(entity)
    }

    suspend fun loadProject(projectId: String): EditorProject? = withContext(Dispatchers.IO) {
        val entity = projectDao.getProjectById(projectId)
        val file = entity?.let { File(it.projectFilePath) } ?: File(projectsDir, "$projectId.json")
        if (!file.exists()) return@withContext null
        runCatching {
            val loaded = json.decodeFromString<EditorProject>(file.readText())
            migrateIfNeeded(loaded)
        }.getOrNull()
    }

    suspend fun renameProject(projectId: String, newName: String) = withContext(Dispatchers.IO) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return@withContext
        val loaded = loadProject(projectId)
        if (loaded != null) {
            saveProject(loaded.copy(name = trimmed))
        } else {
            val existing = projectDao.getProjectById(projectId) ?: return@withContext
            projectDao.upsertProject(existing.copy(name = trimmed, updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun duplicateProject(projectId: String): EditorProject? = withContext(Dispatchers.IO) {
        val original = loadProject(projectId) ?: return@withContext null
        val now = System.currentTimeMillis()
        val copy = original.copy(
            id = "proj_${UUID.randomUUID().toString().take(8)}",
            name = "${original.name} (Copy)",
            createdAt = now,
            updatedAt = now
        )
        saveProject(copy)
        copy
    }

    suspend fun deleteProject(projectId: String) = withContext(Dispatchers.IO) {
        val entity = projectDao.getProjectById(projectId)
        val file = entity?.let { File(it.projectFilePath) } ?: File(projectsDir, "$projectId.json")
        if (file.exists()) file.delete()
        projectDao.deleteProjectById(projectId)
    }

    private fun migrateIfNeeded(project: EditorProject): EditorProject {
        return if (project.version < EditorProject.CURRENT_SCHEMA_VERSION) {
            project.copy(version = EditorProject.CURRENT_SCHEMA_VERSION)
        } else {
            project
        }
    }
}
