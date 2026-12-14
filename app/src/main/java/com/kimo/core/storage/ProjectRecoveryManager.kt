package com.kimo.core.storage

import android.content.Context
import com.kimo.core.model.EditorProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class ProjectRecoveryDraft(
    val projectId: String,
    val savedAtMs: Long,
    val lastActionLabel: String = "Unsaved edit",
    val project: EditorProject
)

@Serializable
data class ProjectCheckpoint(
    val id: String,
    val projectId: String,
    val label: String,
    val createdAtMs: Long,
    val clipCount: Int,
    val durationUs: Long,
    val project: EditorProject,
    val isAutoCheckpoint: Boolean = false
)

/**
 * Stores atomic crash-recovery draft snapshots and named project checkpoints separate from
 * committed project JSON files. Drafts are cleared whenever a project is cleanly committed
 * via [ProjectRepository.saveProject], while named checkpoints persist until deleted or pruned.
 */
class ProjectRecoveryManager(private val context: Context) {

    private val json = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
        coerceInputValues = true
    }

    private val recoveryDir: File by lazy {
        File(context.filesDir, "recovery").apply { mkdirs() }
    }

    private val checkpointsRootDir: File by lazy {
        File(context.filesDir, "checkpoints").apply { mkdirs() }
    }

    private val locks = ConcurrentHashMap<String, Mutex>()

    private fun lockFor(projectId: String): Mutex =
        locks.computeIfAbsent(projectId) { Mutex() }

    private fun draftFile(projectId: String): File =
        File(recoveryDir, "recovery_draft_${projectId}.json")

    private fun projectCheckpointsDir(projectId: String): File =
        File(checkpointsRootDir, projectId).apply { mkdirs() }

    suspend fun writeDraft(
        project: EditorProject,
        actionLabel: String = "Edit"
    ) = withContext(Dispatchers.IO) {
        lockFor(project.id).withLock {
            val target = draftFile(project.id)
            val tmp = File(recoveryDir, "recovery_draft_${project.id}.json.tmp")
            val payload = ProjectRecoveryDraft(
                projectId = project.id,
                savedAtMs = System.currentTimeMillis(),
                lastActionLabel = actionLabel,
                project = project
            )
            runCatching {
                tmp.writeText(json.encodeToString(payload))
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
            }
        }
    }

    suspend fun readDraft(projectId: String): ProjectRecoveryDraft? = withContext(Dispatchers.IO) {
        lockFor(projectId).withLock {
            val target = draftFile(projectId)
            if (!target.exists() || target.length() == 0L) return@withLock null
            runCatching {
                json.decodeFromString<ProjectRecoveryDraft>(target.readText())
            }.getOrNull()
        }
    }

    suspend fun hasNewerRecoveryDraft(
        projectId: String,
        committedUpdatedAtMs: Long
    ): ProjectRecoveryDraft? {
        val draft = readDraft(projectId) ?: return null
        return if (draft.savedAtMs > committedUpdatedAtMs + 1_000L) draft else null
    }

    suspend fun clearDraft(projectId: String) = withContext(Dispatchers.IO) {
        lockFor(projectId).withLock {
            val target = draftFile(projectId)
            val tmp = File(recoveryDir, "recovery_draft_${projectId}.json.tmp")
            if (target.exists()) target.delete()
            if (tmp.exists()) tmp.delete()
        }
    }

    suspend fun saveCheckpoint(
        project: EditorProject,
        label: String,
        isAutoCheckpoint: Boolean = false
    ): ProjectCheckpoint = withContext(Dispatchers.IO) {
        lockFor(project.id).withLock {
            val dir = projectCheckpointsDir(project.id)
            val now = System.currentTimeMillis()
            val id = "${if (isAutoCheckpoint) "auto_ckpt" else "ckpt"}_${now}_${UUID.randomUUID().toString().take(6)}"
            val cleanLabel = label.trim().ifBlank { if (isAutoCheckpoint) "Auto-Save" else "Checkpoint" }
            val checkpoint = ProjectCheckpoint(
                id = id,
                projectId = project.id,
                label = cleanLabel,
                createdAtMs = now,
                clipCount = project.tracks.sumOf { it.clips.size },
                durationUs = project.durationUs,
                project = project,
                isAutoCheckpoint = isAutoCheckpoint
            )
            val target = File(dir, "$id.json")
            val tmp = File(dir, "$id.json.tmp")
            tmp.writeText(json.encodeToString(checkpoint))
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            pruneOldCheckpointsLocked(dir)
            checkpoint
        }
    }

    suspend fun listCheckpoints(projectId: String): List<ProjectCheckpoint> = withContext(Dispatchers.IO) {
        lockFor(projectId).withLock {
            val dir = File(checkpointsRootDir, projectId)
            if (!dir.exists()) return@withLock emptyList()
            dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
                ?.mapNotNull { file ->
                    runCatching { json.decodeFromString<ProjectCheckpoint>(file.readText()) }.getOrNull()
                }
                ?.sortedByDescending { it.createdAtMs }
                .orEmpty()
        }
    }

    suspend fun restoreCheckpoint(projectId: String, checkpointId: String): ProjectCheckpoint? = withContext(Dispatchers.IO) {
        lockFor(projectId).withLock {
            val target = File(File(checkpointsRootDir, projectId), "$checkpointId.json")
            if (!target.exists()) return@withLock null
            runCatching { json.decodeFromString<ProjectCheckpoint>(target.readText()) }.getOrNull()
        }
    }

    suspend fun deleteCheckpoint(projectId: String, checkpointId: String) = withContext(Dispatchers.IO) {
        lockFor(projectId).withLock {
            val target = File(File(checkpointsRootDir, projectId), "$checkpointId.json")
            if (target.exists()) target.delete()
        }
    }

    suspend fun clearCheckpoints(projectId: String) = withContext(Dispatchers.IO) {
        lockFor(projectId).withLock {
            val dir = File(checkpointsRootDir, projectId)
            if (dir.exists()) dir.deleteRecursively()
        }
    }

    private fun pruneOldCheckpointsLocked(
        dir: File,
        maxManualKeep: Int = MAX_CHECKPOINTS_PER_PROJECT,
        maxAutoKeep: Int = MAX_AUTO_CHECKPOINTS_PER_PROJECT
    ) {
        val allFiles = dir.listFiles { f -> f.isFile && f.name.endsWith(".json") } ?: return
        val autoFiles = allFiles.filter { it.name.startsWith("auto_ckpt_") }
            .sortedByDescending { it.lastModified() }
        if (autoFiles.size > maxAutoKeep) {
            autoFiles.drop(maxAutoKeep).forEach { runCatching { it.delete() } }
        }
        val manualFiles = allFiles.filterNot { it.name.startsWith("auto_ckpt_") }
            .sortedByDescending { it.lastModified() }
        if (manualFiles.size > maxManualKeep) {
            manualFiles.drop(maxManualKeep).forEach { runCatching { it.delete() } }
        }
    }

    companion object {
        const val MAX_CHECKPOINTS_PER_PROJECT = 15
        const val MAX_AUTO_CHECKPOINTS_PER_PROJECT = 5
    }
}
