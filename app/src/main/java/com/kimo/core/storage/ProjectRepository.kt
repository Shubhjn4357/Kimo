package com.kimo.core.storage

import android.content.Context
import android.util.Log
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class ProjectMediaAuditResult(
    val totalMediaAssets: Int,
    val missingAssetIds: Set<String>,
    val missingAssetNames: List<String>
) {
    val isHealthy: Boolean get() = missingAssetIds.isEmpty()
}

class ProjectRepository(
    private val context: Context,
    private val projectDao: ProjectDao,
    private val recoveryManager: ProjectRecoveryManager? = null
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
        coerceInputValues = true
    }

    private val projectsDir: File by lazy {
        File(context.filesDir, "projects").apply { mkdirs() }
    }

    private val projectLocks = ConcurrentHashMap<String, Mutex>()

    private fun lockFor(projectId: String): Mutex =
        projectLocks.computeIfAbsent(projectId) { Mutex() }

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
        lockFor(project.id).withLock {
            saveProjectLocked(project, noiseCleanEnabled, noiseCleanPreset)
        }
    }

    private suspend fun saveProjectLocked(
        project: EditorProject,
        noiseCleanEnabled: Boolean? = null,
        noiseCleanPreset: NoiseCleanPreset? = null
    ) {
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

        val resolvedThumbnail = updated.projectThumbnailPath
            ?.takeIf { File(it).exists() }
            ?.let { android.net.Uri.fromFile(File(it)).toString() }
            ?: existing?.thumbnailUri?.takeIf { it.isNotBlank() }
            ?: runCatching { extractOrResolveRepresentativeThumbnail(updated) }.getOrNull()

        val computedStatus = when {
            updated.status == com.kimo.core.model.ProjectStatus.EXPORTED -> com.kimo.core.model.ProjectStatus.EXPORTED
            updated.tracks.sumOf { it.clips.size } > 0 -> com.kimo.core.model.ProjectStatus.IN_PROGRESS
            else -> updated.status
        }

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
            thumbnailUri = resolvedThumbnail,
            exportThumbnailPath = updated.exportThumbnailPath ?: existing?.exportThumbnailPath,
            isFavorite = updated.isFavorite || (existing?.isFavorite == true),
            status = computedStatus.name,
            frameRate = (updated.frameRateNumerator / updated.frameRateDenominator.coerceAtLeast(1)).coerceAtLeast(1),
            folderName = updated.folderName.trim(),
            schemaVersion = updated.version,
            createdAt = updated.createdAt,
            updatedAt = updated.updatedAt
        )
        projectDao.upsertProject(entity)
        recoveryManager?.clearDraft(updated.id)
    }

    suspend fun setProjectFolder(projectId: String, folderName: String) = withContext(Dispatchers.IO) {
        val cleanFolder = folderName.trim().take(36)
        lockFor(projectId).withLock {
            val loaded = loadProjectLocked(projectId)
            if (loaded != null) {
                saveProjectLocked(loaded.copy(folderName = cleanFolder))
            } else {
                projectDao.setFolder(projectId, cleanFolder, System.currentTimeMillis())
            }
        }
    }

    suspend fun toggleFavorite(projectId: String): Boolean = withContext(Dispatchers.IO) {
        lockFor(projectId).withLock {
            val existing = projectDao.getProjectById(projectId) ?: return@withLock false
            val next = !existing.isFavorite
            projectDao.setFavorite(projectId, next)
            val loaded = loadProjectLocked(projectId)
            if (loaded != null) {
                saveProjectLocked(loaded.copy(isFavorite = next))
            }
            next
        }
    }

    suspend fun updateProjectThumbnail(
        projectId: String,
        thumbnailFilePath: String,
        isExportThumbnail: Boolean
    ) = withContext(Dispatchers.IO) {
        lockFor(projectId).withLock {
            val loaded = loadProjectLocked(projectId) ?: return@withLock
            val updated = if (isExportThumbnail) {
                loaded.copy(exportThumbnailPath = thumbnailFilePath)
            } else {
                loaded.copy(projectThumbnailPath = thumbnailFilePath)
            }
            saveProjectLocked(updated)
        }
    }

    suspend fun markExported(projectId: String) = withContext(Dispatchers.IO) {
        lockFor(projectId).withLock {
            projectDao.setStatus(projectId, com.kimo.core.model.ProjectStatus.EXPORTED.name)
            val loaded = loadProjectLocked(projectId)
            if (loaded != null) {
                saveProjectLocked(loaded.copy(status = com.kimo.core.model.ProjectStatus.EXPORTED))
            }
        }
    }

    private fun extractOrResolveRepresentativeThumbnail(project: EditorProject): String? {
        val visualAsset = project.assets.firstOrNull {
            it.mediaType == com.kimo.core.model.MediaType.VIDEO || it.mediaType == com.kimo.core.model.MediaType.IMAGE
        } ?: return null
        if (visualAsset.mediaType == com.kimo.core.model.MediaType.IMAGE) {
            return visualAsset.localPath?.let { path ->
                File(path).takeIf(File::exists)?.let { android.net.Uri.fromFile(it).toString() }
            } ?: visualAsset.uri.takeIf { it.isNotBlank() }
        }

        val thumbDir = File(context.filesDir, "project_thumbs").apply { mkdirs() }
        val outFile = File(thumbDir, "${project.id}_rep.jpg")
        val retriever = android.media.MediaMetadataRetriever()
        val extracted = runCatching {
            val localFile = visualAsset.localPath?.let { File(it) }?.takeIf { it.exists() }
            if (localFile != null) {
                retriever.setDataSource(localFile.absolutePath)
            } else {
                val parsed = visualAsset.uri.takeIf { it.isNotBlank() }?.let { runCatching { android.net.Uri.parse(it) }.getOrNull() }
                    ?: return@runCatching null
                retriever.setDataSource(context, parsed)
            }
            val durUs = (visualAsset.durationUs ?: 4_000_000L).coerceAtLeast(500_000L)
            val targetUs = (durUs / 4L).coerceIn(250_000L, 4_000_000L)
            val bmp = retriever.getFrameAtTime(targetUs, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
            if (bmp != null) {
                outFile.outputStream().use { fos ->
                    bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 86, fos)
                }
                bmp.recycle()
                android.net.Uri.fromFile(outFile).toString()
            } else {
                null
            }
        }.getOrNull()
        runCatching { retriever.release() }
        return extracted ?: visualAsset.uri.takeIf { it.isNotBlank() }
    }

    suspend fun loadProject(projectId: String): EditorProject? = withContext(Dispatchers.IO) {
        lockFor(projectId).withLock {
            loadProjectLocked(projectId)
        }
    }

    private suspend fun loadProjectLocked(projectId: String): EditorProject? {
        val entity = projectDao.getProjectById(projectId)
        val candidates = listOfNotNull(
            entity?.projectFilePath?.takeIf { it.isNotBlank() }?.let(::File),
            File(projectsDir, "$projectId.json"),
            File(projectsDir, "$projectId.json.tmp")
        ).distinctBy { it.absolutePath }

        for (candidate in candidates) {
            if (!candidate.exists() || candidate.length() == 0L) continue
            val decoded = runCatching {
                val loaded = json.decodeFromString<EditorProject>(candidate.readText())
                migrateIfNeeded(loaded)
            }.onFailure { err ->
                Log.e("ProjectRepository", "Failed to decode project $projectId from ${candidate.absolutePath}", err)
            }.getOrNull()
            if (decoded != null) return decoded
        }

        val recoveredDraft = runCatching {
            recoveryManager?.readDraft(projectId)?.project?.let(::migrateIfNeeded)
        }.onFailure { err ->
            Log.e("ProjectRepository", "Failed to recover draft for $projectId", err)
        }.getOrNull()
        if (recoveredDraft != null) {
            Log.w("ProjectRepository", "Recovered project $projectId from crash-recovery draft")
            return recoveredDraft
        }

        val recoveredCheckpoint = runCatching {
            recoveryManager?.listCheckpoints(projectId)?.firstOrNull()?.project?.let(::migrateIfNeeded)
        }.onFailure { err ->
            Log.e("ProjectRepository", "Failed to recover checkpoint for $projectId", err)
        }.getOrNull()
        if (recoveredCheckpoint != null) {
            Log.w("ProjectRepository", "Recovered project $projectId from latest checkpoint")
            return recoveredCheckpoint
        }

        Log.e("ProjectRepository", "Could not open project $projectId; no valid file, draft, or checkpoint found")
        return null
    }

    suspend fun renameProject(projectId: String, newName: String) = withContext(Dispatchers.IO) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return@withContext
        lockFor(projectId).withLock {
            val loaded = loadProjectLocked(projectId)
            if (loaded != null) {
                saveProjectLocked(loaded.copy(name = trimmed))
            } else {
                val existing = projectDao.getProjectById(projectId) ?: return@withLock
                projectDao.upsertProject(existing.copy(name = trimmed, updatedAt = System.currentTimeMillis()))
            }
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

    /**
     * Creates a new branched [EditorProject] instantaneously from a snapshot (e.g. a checkpoint)
     * reusing the underlying media file references with zero video file duplication.
     */
    suspend fun forkProjectFromSnapshot(
        snapshot: EditorProject,
        forkLabel: String
    ): EditorProject = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cleanSuffix = forkLabel.trim().take(24).ifBlank { "Fork" }
        val baseName = snapshot.name.substringBefore(" — ").trim().ifBlank { "Untitled" }
        val forked = migrateIfNeeded(
            snapshot.copy(
                id = "proj_${UUID.randomUUID().toString().take(8)}",
                name = "$baseName — $cleanSuffix",
                createdAt = now,
                updatedAt = now
            )
        )
        saveProject(forked)
        forked
    }

    suspend fun deleteProject(projectId: String) = withContext(Dispatchers.IO) {
        lockFor(projectId).withLock {
            val entity = projectDao.getProjectById(projectId)
            val file = entity?.let { File(it.projectFilePath) } ?: File(projectsDir, "$projectId.json")
            if (file.exists()) file.delete()
            val tmpFile = File(projectsDir, "$projectId.json.tmp")
            if (tmpFile.exists()) tmpFile.delete()
            projectDao.deleteProjectById(projectId)
            recoveryManager?.clearDraft(projectId)
            recoveryManager?.clearCheckpoints(projectId)
        }
        projectLocks.remove(projectId)
    }

    suspend fun exportProjectBackupJson(projectId: String): String? = withContext(Dispatchers.IO) {
        val project = loadProject(projectId) ?: return@withContext null
        encodeProjectJson(project)
    }

    private val compactJson = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    fun encodeProjectJson(project: EditorProject): String = json.encodeToString(project)

    fun encodeCompactProjectJson(project: EditorProject): String = compactJson.encodeToString(project)

    suspend fun importProjectBackupJson(rawJson: String): EditorProject? = withContext(Dispatchers.IO) {
        val parsed = decodeAndMigrateProjectJson(rawJson) ?: return@withContext null
        val existing = projectDao.getProjectById(parsed.id)
        val now = System.currentTimeMillis()
        val finalProject = if (existing != null || parsed.id.isBlank()) {
            parsed.copy(
                id = "proj_${UUID.randomUUID().toString().take(8)}",
                name = if (parsed.name.endsWith("(Imported)")) parsed.name else "${parsed.name} (Imported)",
                createdAt = now,
                updatedAt = now
            )
        } else {
            parsed.copy(updatedAt = now)
        }
        saveProject(finalProject)
        finalProject
    }

    fun decodeAndMigrateProjectJson(rawJson: String): EditorProject? = runCatching {
        val decoded = json.decodeFromString<EditorProject>(rawJson)
        migrateIfNeeded(decoded)
    }.getOrNull()

    fun auditProjectMedia(project: EditorProject): ProjectMediaAuditResult =
        auditMediaIntegrity(project) { uriStr ->
            uriStr.takeIf { it.isNotBlank() }?.let { raw ->
                runCatching {
                    context.contentResolver.openAssetFileDescriptor(android.net.Uri.parse(raw), "r")?.use { true } ?: false
                }.getOrDefault(false)
            } ?: false
        }

    fun migrateIfNeeded(project: EditorProject): EditorProject {
        val needsMigration = project.version < EditorProject.CURRENT_SCHEMA_VERSION ||
            project.tracks.isEmpty() ||
            project.tracks.any { t ->
                t.id.isBlank() || t.clips.any { c ->
                    c.id.isBlank() || c.keyframes.any { it.id.isBlank() }
                }
            }
        if (!needsMigration) return project

        val baseTracks = if (project.tracks.isEmpty()) {
            EditorProject.defaultTracks()
        } else {
            project.tracks
        }

        val normalizedTracks = baseTracks.map { track ->
            val trackId = track.id.ifBlank { "track_${track.type.name.lowercase()}_${UUID.randomUUID().toString().take(6)}" }
            val normalizedClips = track.clips.map { clip ->
                val clipId = clip.id.ifBlank { "clip_${UUID.randomUUID().toString().take(8)}" }
                val safeTimelineStart = clip.timelineStartUs.coerceAtLeast(0L)
                val safeSourceStart = clip.sourceStartUs.coerceAtLeast(0L)
                val safeSourceEnd = clip.sourceEndUs.coerceAtLeast(
                    safeSourceStart + com.kimo.core.timeline.TimelineEngine.MIN_CLIP_DURATION_US
                )
                val safeSpeed = clip.speed.coerceIn(0.1f, 8.0f)
                val normalizedKeyframes = clip.keyframes.map { kf ->
                    kf.copy(
                        id = kf.id.ifBlank { "kf_${UUID.randomUUID().toString().take(8)}" },
                        timeOffsetUs = kf.timeOffsetUs.coerceAtLeast(0L)
                    )
                }.sortedBy { it.timeOffsetUs }
                clip.copy(
                    id = clipId,
                    timelineStartUs = safeTimelineStart,
                    sourceStartUs = safeSourceStart,
                    sourceEndUs = safeSourceEnd,
                    speed = safeSpeed,
                    keyframes = normalizedKeyframes
                )
            }.sortedBy { it.timelineStartUs }
            track.copy(id = trackId, clips = normalizedClips)
        }

        val normalizedAssets = project.assets.map { asset ->
            asset.copy(id = asset.id.ifBlank { "asset_${UUID.randomUUID().toString().take(8)}" })
        }

        val normalizedSubtitles = project.subtitles.map { cue ->
            cue.copy(
                id = cue.id.ifBlank { "sub_${UUID.randomUUID().toString().take(8)}" },
                startUs = cue.startUs.coerceAtLeast(0L),
                endUs = cue.endUs.coerceAtLeast(cue.startUs.coerceAtLeast(0L) + 100_000L)
            )
        }

        val migratedBase = project.copy(
            version = EditorProject.CURRENT_SCHEMA_VERSION,
            frameRateNumerator = project.frameRateNumerator.coerceAtLeast(1),
            frameRateDenominator = project.frameRateDenominator.coerceAtLeast(1),
            width = project.width.coerceAtLeast(120),
            height = project.height.coerceAtLeast(120),
            tracks = normalizedTracks,
            assets = normalizedAssets,
            subtitles = normalizedSubtitles
        )
        val computedDuration = com.kimo.core.timeline.TimelineEngine.computeProjectDurationUs(migratedBase)
        return migratedBase.copy(
            durationUs = if (migratedBase.durationUs <= 0L) computedDuration else maxOf(migratedBase.durationUs, computedDuration)
        )
    }

    companion object {
        private val INLINE_ASSET_PREFIXES = listOf("text_", "doodle_inline_", "sticker_", "graphic_")

        fun isSyntheticInlineAsset(assetId: String, uri: String): Boolean {
            if (INLINE_ASSET_PREFIXES.any { assetId.startsWith(it) }) return true
            if (uri.startsWith("kimo://", ignoreCase = true) || uri.startsWith("inline://", ignoreCase = true)) return true
            return false
        }

        fun auditMediaIntegrity(
            project: EditorProject,
            canOpenUri: ((String) -> Boolean)? = null
        ): ProjectMediaAuditResult {
            val externalAssets = project.assets.filterNot { isSyntheticInlineAsset(it.id, it.uri) }
            val missingIds = linkedSetOf<String>()
            val missingNames = mutableListOf<String>()
            for (asset in externalAssets) {
                val localOk = asset.localPath?.let { path ->
                    val f = File(path)
                    f.exists() && f.length() > 0L
                } == true
                if (localOk) continue
                val uriOk = if (asset.uri.isNotBlank() && canOpenUri != null) {
                    runCatching { canOpenUri(asset.uri) }.getOrDefault(false)
                } else {
                    false
                }
                if (!uriOk) {
                    missingIds.add(asset.id)
                    missingNames.add(asset.displayName.ifBlank { asset.id })
                }
            }
            return ProjectMediaAuditResult(
                totalMediaAssets = externalAssets.size,
                missingAssetIds = missingIds,
                missingAssetNames = missingNames
            )
        }
    }
}
