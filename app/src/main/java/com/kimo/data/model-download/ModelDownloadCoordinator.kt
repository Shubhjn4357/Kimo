package com.kimo.data.modeldownload

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.kimo.core.ai.ModelDownloadManager
import com.kimo.core.filesystem.AppPrivateStorageLayout
import com.kimo.data.modelcatalog.ModelMarketplaceRepositoryImpl
import com.kimo.domain.model.MarketplaceModelSpec
import com.kimo.domain.model.ModelLifecycleState
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class QueuedModelDownloadProgress(
    val modelId: String,
    val state: WorkInfo.State,
    val progressPct: Int,
    val bytesDone: Long,
    val bytesTotal: Long,
    val errorMessage: String? = null
)

/**
 * Coordinates WorkManager download queues, dependency ordering, storage validation,
 * cancellation, version migration, deletion, and offline manifest persistence.
 */
class ModelDownloadCoordinator(
    private val context: Context,
    private val marketplaceRepository: ModelMarketplaceRepositoryImpl,
    private val lifecycleManager: ModelLifecycleManager,
    private val storageLayout: AppPrivateStorageLayout
) {
    private val workManager: WorkManager by lazy { WorkManager.getInstance(context) }
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    fun enqueueDownload(modelId: String, wifiOnly: Boolean) {
        val spec = marketplaceRepository.findSpec(modelId) ?: return
        // Enqueue uninstalled dependencies first
        spec.dependencies.forEach { depId ->
            val depSpec = marketplaceRepository.findSpec(depId)
            if (depSpec != null && !isModelInstalled(depSpec)) {
                enqueueSingle(depSpec, wifiOnly)
            }
        }
        enqueueSingle(spec, wifiOnly)
    }

    private fun enqueueSingle(spec: MarketplaceModelSpec, wifiOnly: Boolean) {
        if (spec.downloadUrl.startsWith("system://") || spec.downloadUrl.startsWith("builtin://")) return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresStorageNotLow(true)
            .build()

        val request = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
            .setConstraints(constraints)
            .setInputData(
                Data.Builder()
                    .putString(ModelDownloadWorker.KEY_MODEL_ID, spec.id)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .addTag(TAG_MODEL_DOWNLOAD)
            .addTag(uniqueWorkName(spec.id))
            .build()

        workManager.enqueueUniqueWork(
            uniqueWorkName(spec.id),
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    fun cancelDownload(modelId: String) {
        workManager.cancelUniqueWork(uniqueWorkName(modelId))
    }

    fun observeQueueProgress(): Flow<Map<String, QueuedModelDownloadProgress>> {
        return workManager.getWorkInfosByTagFlow(TAG_MODEL_DOWNLOAD).map { infos ->
            val out = LinkedHashMap<String, QueuedModelDownloadProgress>()
            infos.forEach { info ->
                val modelId = info.tags.firstOrNull { it.startsWith(WORK_PREFIX) }
                    ?.removePrefix(WORK_PREFIX)
                    ?: info.progress.getString(ModelDownloadWorker.KEY_MODEL_ID)
                    ?: return@forEach
                out[modelId] = QueuedModelDownloadProgress(
                    modelId = modelId,
                    state = info.state,
                    progressPct = info.progress.getInt(ModelDownloadWorker.KEY_PROGRESS_PCT, 0),
                    bytesDone = info.progress.getLong(ModelDownloadWorker.KEY_BYTES_DONE, 0L),
                    bytesTotal = info.progress.getLong(ModelDownloadWorker.KEY_BYTES_TOTAL, 0L),
                    errorMessage = info.outputData.getString(ModelDownloadWorker.KEY_ERROR)
                )
            }
            out
        }
    }

    suspend fun deleteModel(modelId: String): Boolean = withContext(Dispatchers.IO) {
        cancelDownload(modelId)
        lifecycleManager.unloadModel(modelId)
        val packDir = File(storageLayout.modelsDir, modelId)
        val deleted = if (packDir.exists()) packDir.deleteRecursively() else true
        removeFromManifest(modelId)
        marketplaceRepository.updateModelState(modelId, ModelLifecycleState.UNLOADED)
        deleted
    }

    suspend fun verifyInstalledModel(modelId: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val spec = marketplaceRepository.findSpec(modelId)
            ?: return@withContext false to "Unknown model ID"
        if (spec.downloadUrl.startsWith("system://") || spec.downloadUrl.startsWith("builtin://")) {
            return@withContext true to "Built-in offline component ready"
        }
        val file = File(storageLayout.modelPackDir(spec.id), marketplaceRepository.resolveFileName(spec))
        if (!file.exists() || file.length() <= 0L) {
            marketplaceRepository.updateModelState(spec.id, ModelLifecycleState.UNLOADED)
            return@withContext false to "Not downloaded"
        }
        val sha = ModelDownloadManager.computeFileSha256(file)
        val valid = ModelDownloadManager.verifySha256(sha, spec.expectedSha256)
        if (valid) {
            marketplaceRepository.updateModelState(spec.id, ModelLifecycleState.READY)
            true to "Verified SHA-256 (${sha.take(12)}…)"
        } else {
            file.delete()
            removeFromManifest(spec.id)
            marketplaceRepository.updateModelState(spec.id, ModelLifecycleState.FAILED)
            false to "Checksum mismatch; corrupt file cleaned up"
        }
    }

    fun readOfflineManifest(): OfflineModelManifest {
        val file = File(storageLayout.modelsDir, "manifest.json")
        if (!file.exists()) return OfflineModelManifest()
        return runCatching { json.decodeFromString<OfflineModelManifest>(file.readText()) }
            .getOrDefault(OfflineModelManifest())
    }

    fun isModelInstalled(spec: MarketplaceModelSpec): Boolean {
        if (spec.downloadUrl.startsWith("system://") || spec.downloadUrl.startsWith("builtin://")) return true
        val file = File(storageLayout.modelPackDir(spec.id), marketplaceRepository.resolveFileName(spec))
        return file.exists() && file.length() > 0L
    }

    private fun removeFromManifest(modelId: String) {
        val file = File(storageLayout.modelsDir, "manifest.json")
        if (!file.exists()) return
        val current = readOfflineManifest()
        val updated = current.copy(entries = current.entries - modelId)
        file.writeText(json.encodeToString(updated))
    }

    companion object {
        const val TAG_MODEL_DOWNLOAD = "kimo_model_download"
        private const val WORK_PREFIX = "kimo_dl_"
        fun uniqueWorkName(modelId: String) = "$WORK_PREFIX$modelId"
    }
}
