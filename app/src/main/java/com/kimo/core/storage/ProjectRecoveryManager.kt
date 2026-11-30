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
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class ProjectRecoveryDraft(
    val projectId: String,
    val savedAtMs: Long,
    val lastActionLabel: String = "Unsaved edit",
    val project: EditorProject
)

/**
 * Stores atomic crash-recovery draft snapshots separate from committed project JSON files.
 * Drafts are cleared whenever a project is cleanly committed via [ProjectRepository.saveProject].
 */
class ProjectRecoveryManager(private val context: Context) {

    private val json = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val recoveryDir: File by lazy {
        File(context.filesDir, "recovery").apply { mkdirs() }
    }

    private val locks = ConcurrentHashMap<String, Mutex>()

    private fun lockFor(projectId: String): Mutex =
        locks.computeIfAbsent(projectId) { Mutex() }

    private fun draftFile(projectId: String): File =
        File(recoveryDir, "recovery_draft_${projectId}.json")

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
}
