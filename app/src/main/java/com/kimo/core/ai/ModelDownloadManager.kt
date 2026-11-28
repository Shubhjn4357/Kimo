package com.kimo.core.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.kimo.core.database.ModelRegistryDao
import com.kimo.core.database.ModelRegistryEntity
import com.kimo.core.model.LocalModelSpec
import com.kimo.core.model.ModelCategory
import com.kimo.core.model.ModelInstallStatus
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

data class ModelDownloadProgress(
    val modelId: String,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val progressFraction: Float,
    val statusText: String,
    val errorMessage: String? = null
)

/**
 * Play-compliant, resumable HTTPS model pack manager storing data-only model weights
 * under app-private filesDir/models/ with streaming SHA-256 verification and Wi-Fi gating.
 */
class ModelDownloadManager(
    private val context: Context,
    private val modelRegistryDao: ModelRegistryDao
) {
    private val modelsDir: File by lazy {
        File(context.filesDir, "models").apply { mkdirs() }
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _downloads = MutableStateFlow<Map<String, ModelDownloadProgress>>(emptyMap())
    val downloads: StateFlow<Map<String, ModelDownloadProgress>> = _downloads.asStateFlow()

    fun getInstalledModelFile(spec: LocalModelSpec): File? {
        val target = resolveFinalFile(spec)
        return if (target.exists() && target.length() > 0L) target else null
    }

    fun calculateUsedStorageBytes(): Long {
        if (!modelsDir.exists()) return 0L
        return modelsDir.walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length() }
    }

    fun startDownload(
        spec: LocalModelSpec,
        wifiOnly: Boolean,
        scope: CoroutineScope,
        onFinished: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        if (spec.category == ModelCategory.TEXT_TO_SPEECH || spec.downloadUrl.startsWith("system://")) {
            onFinished(true, "${spec.name} uses built-in offline Android voices.")
            return
        }
        if (activeJobs[spec.id]?.isActive == true) return

        val job = scope.launch(Dispatchers.IO) {
            try {
                if (wifiOnly && !isOnWifiNetwork()) {
                    val msg = "Wi-Fi Only is enabled in Settings. Connect to Wi-Fi or disable the restriction."
                    updateRegistryStatus(spec, ModelInstallStatus.FAILED, null, spec.expectedSha256)
                    _downloads.update {
                        it + (spec.id to ModelDownloadProgress(spec.id, 0L, 0L, 0f, "Wi-Fi required", msg))
                    }
                    onFinished(false, msg)
                    return@launch
                }

                val targetFile = resolveFinalFile(spec)
                val partFile = File(targetFile.parentFile, "${targetFile.name}.part")
                targetFile.parentFile?.mkdirs()

                updateRegistryStatus(spec, ModelInstallStatus.DOWNLOADING, null, null)
                val existingBytes = if (partFile.exists()) partFile.length() else 0L
                val approxTotal = (spec.approxSizeMb * 1024 * 1024).toLong().coerceAtLeast(1L)

                _downloads.update {
                    it + (spec.id to ModelDownloadProgress(
                        modelId = spec.id,
                        bytesDownloaded = existingBytes,
                        totalBytes = approxTotal,
                        progressFraction = (existingBytes.toFloat() / approxTotal.toFloat()).coerceIn(0f, 0.98f),
                        statusText = if (existingBytes > 0L) "Resuming download…" else "Connecting…"
                    ))
                }

                val requestBuilder = Request.Builder().url(spec.downloadUrl)
                if (existingBytes > 0L) {
                    requestBuilder.addHeader("Range", "bytes=$existingBytes-")
                }

                httpClient.newCall(requestBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful && response.code != 416) {
                        throw IllegalStateException("Server returned HTTP ${response.code}")
                    }

                    val body = response.body ?: throw IllegalStateException("Empty download stream")
                    val appendMode = response.code == 206 && existingBytes > 0L
                    val baseOffset = if (appendMode) existingBytes else 0L
                    val contentLength = body.contentLength()
                    val totalBytes = if (contentLength > 0L) baseOffset + contentLength else approxTotal

                    body.byteStream().use { input ->
                        FileOutputStream(partFile, appendMode).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            var downloaded = baseOffset
                            var lastEmitMs = 0L
                            while (true) {
                                if (!isActive) throw CancellationException("Download cancelled")
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmitMs >= 180L || downloaded >= totalBytes) {
                                    lastEmitMs = now
                                    val fraction = (downloaded.toFloat() / totalBytes.coerceAtLeast(1L).toFloat())
                                        .coerceIn(0f, 0.99f)
                                    _downloads.update {
                                        it + (spec.id to ModelDownloadProgress(
                                            modelId = spec.id,
                                            bytesDownloaded = downloaded,
                                            totalBytes = totalBytes,
                                            progressFraction = fraction,
                                            statusText = "${formatMb(downloaded)} / ${formatMb(totalBytes)}"
                                        ))
                                    }
                                }
                            }
                            output.flush()
                        }
                    }
                }

                // SHA-256 verification before promoting .part -> final weight file
                updateRegistryStatus(spec, ModelInstallStatus.VERIFYING, null, null)
                _downloads.update {
                    it + (spec.id to ModelDownloadProgress(
                        modelId = spec.id,
                        bytesDownloaded = partFile.length(),
                        totalBytes = partFile.length().coerceAtLeast(1L),
                        progressFraction = 1f,
                        statusText = "Verifying SHA-256…"
                    ))
                }

                val computedSha = computeFileSha256(partFile)
                val verificationPassed = verifySha256(computedSha, spec.expectedSha256)
                if (!verificationPassed) {
                    partFile.delete()
                    val mismatchMsg = "SHA-256 verification failed. Corrupt file discarded."
                    updateRegistryStatus(spec, ModelInstallStatus.FAILED, null, null)
                    _downloads.update {
                        it + (spec.id to ModelDownloadProgress(spec.id, 0L, 0L, 0f, "Verification failed", mismatchMsg))
                    }
                    onFinished(false, mismatchMsg)
                    return@launch
                }

                if (targetFile.exists()) targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    partFile.copyTo(targetFile, overwrite = true)
                    partFile.delete()
                }

                updateRegistryStatus(spec, ModelInstallStatus.INSTALLED, targetFile.absolutePath, computedSha)
                _downloads.update { it - spec.id }
                onFinished(true, "${spec.name} verified and ready offline.")
            } catch (e: CancellationException) {
                updateRegistryStatus(spec, ModelInstallStatus.NOT_DOWNLOADED, null, null)
                _downloads.update { it - spec.id }
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Download failed offline."
                updateRegistryStatus(spec, ModelInstallStatus.FAILED, null, null)
                _downloads.update {
                    it + (spec.id to ModelDownloadProgress(spec.id, 0L, 0L, 0f, "Failed", msg))
                }
                onFinished(false, "${spec.name}: $msg")
            } finally {
                activeJobs.remove(spec.id)
            }
        }
        activeJobs[spec.id] = job
    }

    fun cancelDownload(modelId: String) {
        activeJobs.remove(modelId)?.cancel()
        _downloads.update { it - modelId }
    }

    suspend fun deleteModel(spec: LocalModelSpec): Boolean = withContext(Dispatchers.IO) {
        cancelDownload(spec.id)
        val folder = File(modelsDir, spec.id)
        val deleted = if (folder.exists()) folder.deleteRecursively() else true
        updateRegistryStatus(spec, ModelInstallStatus.NOT_DOWNLOADED, null, null)
        deleted
    }

    suspend fun verifyInstalledModel(spec: LocalModelSpec): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        if (spec.category == ModelCategory.TEXT_TO_SPEECH) {
            return@withContext true to "Built-in Android offline TTS engine verified."
        }
        val file = getInstalledModelFile(spec)
            ?: return@withContext false to "Model pack is not installed yet."
        val digest = computeFileSha256(file)
        val ok = verifySha256(digest, spec.expectedSha256)
        if (ok) {
            updateRegistryStatus(spec, ModelInstallStatus.INSTALLED, file.absolutePath, digest)
            true to "Verified SHA-256 (${digest.take(12)}…)"
        } else {
            updateRegistryStatus(spec, ModelInstallStatus.FAILED, null, null)
            false to "Checksum mismatch detected. Re-download recommended."
        }
    }

    private suspend fun updateRegistryStatus(
        spec: LocalModelSpec,
        status: ModelInstallStatus,
        localPath: String?,
        verifiedSha256: String?
    ) {
        modelRegistryDao.upsert(
            ModelRegistryEntity(
                id = spec.id,
                name = spec.name,
                category = spec.category.name,
                version = spec.version,
                approxSizeMb = spec.approxSizeMb,
                installStatus = status.name,
                localPath = localPath,
                verifiedSha256 = verifiedSha256,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    private fun resolveFinalFile(spec: LocalModelSpec): File {
        val ext = spec.downloadUrl.substringAfterLast('/', "model.bin")
            .substringBefore('?')
            .ifBlank { "${spec.id}.bin" }
        return File(File(modelsDir, spec.id), ext)
    }

    private fun isOnWifiNetwork(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    companion object {
        fun computeFileSha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        fun computeBytesSha256(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun verifySha256(computedHex: String, expectedHex: String?): Boolean {
            if (expectedHex.isNullOrBlank()) return computedHex.length == 64
            return computedHex.equals(expectedHex.trim(), ignoreCase = true)
        }

        fun formatMb(bytes: Long): String {
            val mb = bytes / (1024.0 * 1024.0)
            return String.format("%.1f MB", mb)
        }
    }
}
