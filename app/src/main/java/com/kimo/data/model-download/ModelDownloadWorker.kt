package com.kimo.data.modeldownload

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.StatFs
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.kimo.R
import com.kimo.application.KimoApplication
import com.kimo.core.ai.ModelDownloadManager
import com.kimo.core.database.ModelRegistryEntity
import com.kimo.core.model.ModelCategory
import com.kimo.core.model.ModelInstallStatus
import com.kimo.domain.model.ModelLifecycleState
import com.kimo.domain.model.ModelTask
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

@Serializable
data class OfflineModelManifestEntry(
    val modelId: String,
    val version: String,
    val pinnedRevision: String,
    val filePath: String,
    val sha256: String,
    val sizeBytes: Long,
    val installedAtMs: Long
)

@Serializable
data class OfflineModelManifest(
    val entries: Map<String, OfflineModelManifestEntry> = emptyMap()
)

/**
 * Play-compliant WorkManager CoroutineWorker for resumable HTTPS model weight downloads,
 * SHA-256 checksum verification, atomic installation, version migration, and offline manifest updates.
 */
class ModelDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val modelId = inputData.getString(KEY_MODEL_ID) ?: return@withContext Result.failure()
        val app = applicationContext as? KimoApplication
            ?: return@withContext Result.failure()
        val container = app.container
        val spec = container.modelMarketplaceRepository.findSpec(modelId)
            ?: return@withContext Result.failure()

        // Built-in system/Kotlin specs need no download
        if (spec.downloadUrl.startsWith("system://") || spec.downloadUrl.startsWith("builtin://")) {
            container.modelMarketplaceRepository.updateModelState(spec.id, ModelLifecycleState.READY)
            return@withContext Result.success()
        }

        // Play System Integrity guard: never download executable code extensions
        val fileName = container.modelMarketplaceRepository.resolveFileName(spec)
        if (BLOCKED_EXECUTABLE_EXTENSIONS.any { fileName.lowercase().endsWith(it) }) {
            return@withContext Result.failure(
                Data.Builder().putString(KEY_ERROR, "Blocked unsafe file extension").build()
            )
        }

        val packDir = container.storageLayout.modelPackDir(spec.id)
        val targetFile = File(packDir, fileName)
        val partFile = File(packDir, "$fileName.part")

        // Storage safety check before download (require model size + 64 MB reserve)
        val availableBytes = StatFs(applicationContext.filesDir.absolutePath).availableBytes
        val existingBytes = if (partFile.exists()) partFile.length() else 0L
        val neededRemaining = (spec.sizeBytes - existingBytes).coerceAtLeast(0L) + 64L * 1024L * 1024L
        if (availableBytes < neededRemaining) {
            val msg = "Insufficient storage (${availableBytes / (1024 * 1024)} MB free)"
            updateDbAndState(container, spec, ModelInstallStatus.FAILED, ModelLifecycleState.FAILED, null, null)
            return@withContext Result.failure(Data.Builder().putString(KEY_ERROR, msg).build())
        }

        runCatching {
            setForeground(createForegroundInfo(spec.name, 0, "Preparing download…"))
        }

        return@withContext try {
            updateDbAndState(container, spec, ModelInstallStatus.DOWNLOADING, ModelLifecycleState.DOWNLOADING, null, null)

            val client = OkHttpClient.Builder()
                .connectTimeout(25, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()

            val requestBuilder = Request.Builder().url(spec.downloadUrl)
            if (existingBytes > 0L) {
                requestBuilder.addHeader("Range", "bytes=$existingBytes-")
            }

            client.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful && response.code != 416) {
                    if (response.code in 500..599 && runAttemptCount < 3) {
                        return@withContext Result.retry()
                    }
                    throw IllegalStateException("HTTP ${response.code}")
                }
                val body = response.body ?: throw IllegalStateException("Empty HTTP body")
                val appendMode = response.code == 206 && existingBytes > 0L
                val baseOffset = if (appendMode) existingBytes else 0L
                val totalBytes = if (body.contentLength() > 0L) baseOffset + body.contentLength() else spec.sizeBytes.coerceAtLeast(1L)

                body.byteStream().use { input ->
                    FileOutputStream(partFile, appendMode).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var downloaded = baseOffset
                        var lastNotifyMs = 0L
                        while (true) {
                            if (isStopped) throw CancellationException("Cancelled")
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastNotifyMs >= 350L || downloaded >= totalBytes) {
                                lastNotifyMs = now
                                val pct = ((downloaded.toFloat() / totalBytes.toFloat()) * 100f).toInt().coerceIn(0, 99)
                                setProgress(
                                    Data.Builder()
                                        .putString(KEY_MODEL_ID, spec.id)
                                        .putLong(KEY_BYTES_DONE, downloaded)
                                        .putLong(KEY_BYTES_TOTAL, totalBytes)
                                        .putInt(KEY_PROGRESS_PCT, pct)
                                        .build()
                                )
                                runCatching {
                                    setForeground(
                                        createForegroundInfo(
                                            spec.name,
                                            pct,
                                            "${ModelDownloadManager.formatMb(downloaded)} / ${ModelDownloadManager.formatMb(totalBytes)}"
                                        )
                                    )
                                }
                            }
                        }
                        output.flush()
                    }
                }
            }

            // Verification step
            updateDbAndState(container, spec, ModelInstallStatus.VERIFYING, ModelLifecycleState.VERIFYING, null, null)
            val digest = ModelDownloadManager.computeFileSha256(partFile)
            val valid = ModelDownloadManager.verifySha256(digest, spec.expectedSha256)
            if (!valid) {
                partFile.delete()
                updateDbAndState(container, spec, ModelInstallStatus.FAILED, ModelLifecycleState.FAILED, null, null)
                return@withContext Result.failure(
                    Data.Builder().putString(KEY_ERROR, "SHA-256 verification failed").build()
                )
            }

            // Version migration: keep companion files intact when installing multi-file packs
            container.modelMarketplaceRepository.updateModelState(spec.id, ModelLifecycleState.INSTALLING)
            if (targetFile.exists()) targetFile.delete()
            if (!partFile.renameTo(targetFile)) {
                partFile.copyTo(targetFile, overwrite = true)
                partFile.delete()
            }

            // If this model belongs to a multi-file ONNX pack (e.g. encoder + decoder + tokens.txt),
            // automatically download any missing companion files into the same packDir so ASR recognizes it!
            val registrySpec = container.modelRegistryRepository.catalog.firstOrNull { it.id == spec.id }
            if (registrySpec != null && registrySpec.companionFiles.isNotEmpty()) {
                runCatching {
                    setForeground(createForegroundInfo(spec.name, 95, "Downloading companion decoder & vocab…"))
                }
                container.modelDownloadManager.ensureMissingCompanionsInstalled(registrySpec)
            }

            updateOfflineManifest(
                manifestFile = File(container.storageLayout.modelsDir, "manifest.json"),
                entry = OfflineModelManifestEntry(
                    modelId = spec.id,
                    version = spec.version,
                    pinnedRevision = spec.pinnedRevision,
                    filePath = targetFile.absolutePath,
                    sha256 = digest,
                    sizeBytes = targetFile.length(),
                    installedAtMs = System.currentTimeMillis()
                )
            )
            updateDbAndState(container, spec, ModelInstallStatus.INSTALLED, ModelLifecycleState.READY, targetFile.absolutePath, digest)
            Result.success(Data.Builder().putString(KEY_MODEL_ID, spec.id).build())
        } catch (e: CancellationException) {
            updateDbAndState(container, spec, ModelInstallStatus.NOT_DOWNLOADED, ModelLifecycleState.UNLOADED, null, null)
            Result.failure(Data.Builder().putString(KEY_ERROR, "Download cancelled").build())
        } catch (e: Exception) {
            if (runAttemptCount < 2) {
                Result.retry()
            } else {
                updateDbAndState(container, spec, ModelInstallStatus.FAILED, ModelLifecycleState.FAILED, null, null)
                Result.failure(Data.Builder().putString(KEY_ERROR, e.localizedMessage ?: "Download failed").build())
            }
        }
    }

    private suspend fun updateDbAndState(
        container: com.kimo.application.KimoContainer,
        spec: com.kimo.domain.model.MarketplaceModelSpec,
        dbStatus: ModelInstallStatus,
        lifecycleState: ModelLifecycleState,
        localPath: String?,
        sha256: String?
    ) {
        container.modelMarketplaceRepository.updateModelState(spec.id, lifecycleState)
        container.database.modelRegistryDao().upsert(
            ModelRegistryEntity(
                id = spec.id,
                name = spec.name,
                category = mapTaskToLegacyCategory(spec.supportedTasks.firstOrNull()).name,
                version = spec.version,
                approxSizeMb = spec.approxSizeMb,
                installStatus = dbStatus.name,
                localPath = localPath,
                verifiedSha256 = sha256,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    private fun mapTaskToLegacyCategory(task: ModelTask?): ModelCategory = when (task) {
        ModelTask.AUTO_SUBTITLES -> ModelCategory.SPEECH_TO_TEXT
        ModelTask.TRANSLATION -> ModelCategory.TRANSLATION
        ModelTask.VOICEOVER_TTS -> ModelCategory.TEXT_TO_SPEECH
        else -> ModelCategory.VISION
    }

    private fun updateOfflineManifest(manifestFile: File, entry: OfflineModelManifestEntry) {
        val current = if (manifestFile.exists()) {
            runCatching { json.decodeFromString<OfflineModelManifest>(manifestFile.readText()) }
                .getOrDefault(OfflineModelManifest())
        } else {
            OfflineModelManifest()
        }
        val updated = current.copy(entries = current.entries + (entry.modelId to entry))
        manifestFile.writeText(json.encodeToString(updated))
    }

    private fun createForegroundInfo(modelName: String, progressPct: Int, detail: String): ForegroundInfo {
        ensureNotificationChannel()
        val cancelIntent = androidx.work.WorkManager.getInstance(applicationContext)
            .createCancelPendingIntent(id)
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setContentTitle("Downloading $modelName")
            .setContentText(detail)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progressPct, progressPct == 0)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                applicationContext.getString(R.string.model_download_cancel),
                cancelIntent
            )
            .build()

        val notifId = NOTIF_BASE_ID + (modelName.hashCode() and 0x0FFF)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notifId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notifId, notification)
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    applicationContext.getString(R.string.model_download_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = applicationContext.getString(R.string.model_download_channel_desc)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    companion object {
        const val CHANNEL_ID = "kimo_model_downloads"
        const val NOTIF_BASE_ID = 4100
        const val KEY_MODEL_ID = "model_id"
        const val KEY_BYTES_DONE = "bytes_done"
        const val KEY_BYTES_TOTAL = "bytes_total"
        const val KEY_PROGRESS_PCT = "progress_pct"
        const val KEY_ERROR = "error"
        private val BLOCKED_EXECUTABLE_EXTENSIONS = listOf(".dex", ".jar", ".apk", ".so", ".sh")
    }
}
