package com.kimo.core.cloud

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.kimo.core.database.CreatorIdeaDao
import com.kimo.core.model.BrandKitSpec
import com.kimo.core.model.EditorProject
import com.kimo.core.storage.BrandKitRepository
import com.kimo.core.storage.CustomTemplateRepository
import com.kimo.core.storage.ProjectRepository
import com.kimo.core.storage.SavedCustomTemplate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val SYNC_TAG = "KimoCloudSync"

data class RestoredCloudProjectResult(
    val project: EditorProject,
    val missingAssetCount: Int,
    val missingAssetNames: List<String>
)

/**
 * Coordinates auth-gated bidirectional Firestore sync for Kimo Editor.
 * Guarantees zero Firestore listeners or queries when no Google user is signed in,
 * and tears down all snapshot listeners immediately on sign-out or account switch.
 */
class CloudSyncCoordinator(
    private val cloudRepo: CloudSyncRepository,
    private val customTemplateRepository: CustomTemplateRepository,
    private val brandKitRepository: BrandKitRepository,
    private val projectRepository: ProjectRepository,
    private val creatorIdeaDao: CreatorIdeaDao,
    private val authProvider: () -> FirebaseAuth? = { runCatching { Firebase.auth }.getOrNull() }
) {
    private val auth: FirebaseAuth?
        get() = authProvider()

    private val _status = MutableStateFlow(CloudSyncStatus())
    val status: StateFlow<CloudSyncStatus> = _status.asStateFlow()

    private val _projectBackups = MutableStateFlow<List<CloudProjectBackup>>(emptyList())
    val projectBackups: StateFlow<List<CloudProjectBackup>> = _projectBackups.asStateFlow()

    private var authJob: Job? = null
    private var observerJobs: List<Job> = emptyList()
    private var activeUserId: String? = null
    private var boundScope: CoroutineScope? = null

    fun startObservingAuthState(scope: CoroutineScope) {
        if (authJob != null) return
        boundScope = scope
        val firebaseAuth = auth ?: return
        authJob = scope.launch {
            firebaseAuth.authStateFlow().collect { user ->
                handleAuthChange(scope, user)
            }
        }
    }

    private fun handleAuthChange(scope: CoroutineScope, user: FirebaseUser?) {
        if (user == null) {
            stopObservers()
            activeUserId = null
            _projectBackups.value = emptyList()
            _status.value = CloudSyncStatus(signedIn = false)
            return
        }
        if (activeUserId == user.uid && observerJobs.isNotEmpty()) {
            _status.update {
                it.copy(
                    signedIn = true,
                    userId = user.uid,
                    displayName = user.displayName,
                    email = user.email,
                    photoUrl = user.photoUrl?.toString()
                )
            }
            return
        }
        stopObservers()
        activeUserId = user.uid
        _status.value = CloudSyncStatus(
            signedIn = true,
            userId = user.uid,
            displayName = user.displayName,
            email = user.email,
            photoUrl = user.photoUrl?.toString(),
            syncing = true
        )
        startObserversForUser(scope, user.uid)
        scope.launch(Dispatchers.IO) {
            syncAllLocalToCloudInternal(user.uid)
        }
    }

    private fun startObserversForUser(scope: CoroutineScope, uid: String) {
        val templatesJob = scope.launch(Dispatchers.IO) {
            try {
                cloudRepo.observeCustomTemplates(uid).collect { remoteTemplates ->
                    remoteTemplates.forEach { remote ->
                        val local = remote.toSavedCustomTemplate()
                        if (customTemplateRepository.findByPresetId(local.preset.id) == null) {
                            customTemplateRepository.saveTemplate(local)
                        }
                    }
                    _status.update {
                        it.copy(
                            syncedTemplateCount = remoteTemplates.size,
                            lastSyncedAtMs = System.currentTimeMillis(),
                            lastError = null
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(SYNC_TAG, "Template listener stopped: ${e.localizedMessage}")
                _status.update { it.copy(lastError = e.localizedMessage ?: "Template sync paused") }
            }
        }

        val brandJob = scope.launch(Dispatchers.IO) {
            try {
                cloudRepo.observeBrandKits(uid).collect { remoteKits ->
                    val latest = remoteKits.firstOrNull() ?: return@collect
                    val currentLocal = brandKitRepository.defaultBrandKit.value
                    val merged = latest.toLocal(existingLogoAssetId = currentLocal.logoAssetId)
                    if (merged.brandName != currentLocal.brandName ||
                        merged.primaryColorHex != currentLocal.primaryColorHex ||
                        merged.secondaryColorHex != currentLocal.secondaryColorHex ||
                        merged.fontKey != currentLocal.fontKey
                    ) {
                        brandKitRepository.saveDefaultBrandKit(merged)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(SYNC_TAG, "Brand kit listener stopped: ${e.localizedMessage}")
            }
        }

        val notesJob = scope.launch(Dispatchers.IO) {
            try {
                cloudRepo.observeCreatorNotes(uid).collect { remoteNotes ->
                    val existingIds = creatorIdeaDao.observeAll().first().map { it.id }.toSet()
                    remoteNotes.forEach { remote ->
                        val entity = remote.toEntity()
                        if (entity.id !in existingIds) {
                            creatorIdeaDao.upsert(entity)
                        }
                    }
                    _status.update {
                        it.copy(
                            syncedNoteCount = remoteNotes.size,
                            lastSyncedAtMs = System.currentTimeMillis()
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(SYNC_TAG, "Notes listener stopped: ${e.localizedMessage}")
            }
        }

        val projectsJob = scope.launch(Dispatchers.IO) {
            try {
                cloudRepo.observeProjectSummaries(uid).collect { remoteProjects ->
                    _status.update {
                        it.copy(
                            syncedProjectCount = remoteProjects.size,
                            lastSyncedAtMs = System.currentTimeMillis()
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(SYNC_TAG, "Project summary listener stopped: ${e.localizedMessage}")
            }
        }

        val backupsJob = scope.launch(Dispatchers.IO) {
            try {
                cloudRepo.observeProjectBackups(uid).collect { remoteBackups ->
                    _projectBackups.value = remoteBackups
                    _status.update {
                        it.copy(
                            backedUpProjectCount = remoteBackups.size,
                            lastSyncedAtMs = System.currentTimeMillis()
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(SYNC_TAG, "Project backup listener stopped: ${e.localizedMessage}")
            }
        }

        observerJobs = listOf(templatesJob, brandJob, notesJob, projectsJob, backupsJob)
    }

    fun syncAllLocalToCloud() {
        val uid = auth?.currentUser?.uid ?: return
        val scope = boundScope ?: return
        scope.launch(Dispatchers.IO) {
            syncAllLocalToCloudInternal(uid)
        }
    }

    private suspend fun syncAllLocalToCloudInternal(uid: String) {
        _status.update { it.copy(syncing = true, lastError = null) }
        var firstError: String? = null
        try {
            val templates = customTemplateRepository.customTemplates.value
            templates.forEach { local ->
                cloudRepo.upsertCustomTemplate(CloudCustomTemplate.fromLocal(local, uid))
                    .onFailure { if (firstError == null) firstError = it.localizedMessage }
            }

            val brandKit = brandKitRepository.defaultBrandKit.value
            cloudRepo.upsertBrandKit(CloudBrandKit.fromLocal(brandKit, uid))
                .onFailure { if (firstError == null) firstError = it.localizedMessage }

            val notes = creatorIdeaDao.observeAll().first().take(50)
            notes.forEach { entity ->
                cloudRepo.upsertCreatorNote(CloudCreatorNote.fromEntity(entity, uid))
                    .onFailure { if (firstError == null) firstError = it.localizedMessage }
            }

            val projects = projectRepository.observeProjects().first().take(30)
            projects.forEachIndexed { idx, entity ->
                val loaded = projectRepository.loadProject(entity.id)
                if (loaded != null) {
                    cloudRepo.upsertProjectSummary(CloudProjectSummary.fromProject(loaded, uid))
                        .onFailure { if (firstError == null) firstError = it.localizedMessage }
                    if (idx < 20) {
                        val compactJson = projectRepository.encodeCompactProjectJson(loaded)
                        CloudProjectBackup.fromProject(loaded, compactJson, uid)?.let { backup ->
                            cloudRepo.upsertProjectBackup(backup)
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            firstError = e.localizedMessage ?: "Cloud sync interrupted"
        } finally {
            _status.update {
                it.copy(
                    syncing = false,
                    lastSyncedAtMs = System.currentTimeMillis(),
                    lastError = firstError
                )
            }
        }
    }

    fun pushCustomTemplate(saved: SavedCustomTemplate) {
        val uid = auth?.currentUser?.uid ?: return
        boundScope?.launch(Dispatchers.IO) {
            cloudRepo.upsertCustomTemplate(CloudCustomTemplate.fromLocal(saved, uid))
        }
    }

    fun deleteCloudCustomTemplate(presetId: String) {
        if (auth?.currentUser == null) return
        boundScope?.launch(Dispatchers.IO) {
            cloudRepo.deleteCustomTemplate(presetId)
        }
    }

    fun pushBrandKit(spec: BrandKitSpec) {
        val uid = auth?.currentUser?.uid ?: return
        boundScope?.launch(Dispatchers.IO) {
            cloudRepo.upsertBrandKit(CloudBrandKit.fromLocal(spec, uid))
        }
    }

    fun pushProjectSummary(project: EditorProject) {
        val uid = auth?.currentUser?.uid ?: return
        boundScope?.launch(Dispatchers.IO) {
            cloudRepo.upsertProjectSummary(CloudProjectSummary.fromProject(project, uid))
            val compactJson = projectRepository.encodeCompactProjectJson(project)
            CloudProjectBackup.fromProject(project, compactJson, uid)?.let { backup ->
                cloudRepo.upsertProjectBackup(backup)
            }
        }
    }

    suspend fun restoreCloudProject(backup: CloudProjectBackup): RestoredCloudProjectResult? {
        val imported = projectRepository.importProjectBackupJson(backup.projectJson) ?: return null
        val audit = projectRepository.auditProjectMedia(imported)
        return RestoredCloudProjectResult(
            project = imported,
            missingAssetCount = audit.missingAssetIds.size,
            missingAssetNames = audit.missingAssetNames
        )
    }

    suspend fun deleteAccountAndCloudData(context: Context): Result<Unit> {
        stopObservers()
        val result = cloudRepo.deleteAllUserDataAndAccount(context)
        if (result.isSuccess) {
            activeUserId = null
            _projectBackups.value = emptyList()
            _status.value = CloudSyncStatus(signedIn = false)
        } else {
            val user = auth?.currentUser
            if (user != null) {
                boundScope?.let { startObserversForUser(it, user.uid) }
            } else {
                activeUserId = null
                _projectBackups.value = emptyList()
                _status.value = CloudSyncStatus(signedIn = false)
            }
        }
        return result
    }

    suspend fun signOut(context: Context) {
        stopObservers()
        activeUserId = null
        _projectBackups.value = emptyList()
        _status.value = CloudSyncStatus(signedIn = false)
        signOutGoogleAndFirebase(context)
    }

    fun stopObservers() {
        observerJobs.forEach { it.cancel() }
        observerJobs = emptyList()
    }
}
