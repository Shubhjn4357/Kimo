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

    fun getInstalledModelDir(spec: LocalModelSpec): File? {
        val packDir = File(modelsDir, spec.id)
        if (!packDir.exists() || !packDir.isDirectory) return null
        if (spec.category == ModelCategory.SPEECH_TO_TEXT && spec.downloadUrl.endsWith(".onnx", ignoreCase = true)) {
            if (com.kimo.core.asr.OnnxWhisperAsrRuntime.resolveModelFiles(spec.id, spec.name, packDir) != null) {
                return packDir
            }
        }
        val primary = resolveFinalFile(spec)
        if (!primary.exists() || primary.length() <= 0L) return null
        val allCompanionsPresent = spec.companionFiles.all { companion ->
            val f = File(packDir, companion.fileName)
            f.exists() && f.length() > 0L
        }
        return if (allCompanionsPresent) packDir else null
    }

    fun getInstalledModelFile(spec: LocalModelSpec): File? {
        val dir = getInstalledModelDir(spec) ?: return null
        val exact = File(dir, resolvePrimaryFileName(spec))
        if (exact.exists() && exact.length() > 0L) return exact
        return dir.walkTopDown().maxDepth(3)
            .firstOrNull { it.isFile && !it.name.endsWith(".part") && it.length() > 0L }
    }

    fun getInstalledModelFileById(modelId: String): File? {
        val dir = File(modelsDir, modelId)
        if (!dir.exists() || !dir.isDirectory) return null
        return dir.walkTopDown().maxDepth(3)
            .firstOrNull { it.isFile && !it.name.endsWith(".part") && it.length() > 0L }
    }

    fun getInstalledModelDirById(modelId: String): File? {
        val dir = File(modelsDir, modelId)
        return if (dir.exists() && dir.isDirectory &&
            dir.walkTopDown().maxDepth(3).any { it.isFile && !it.name.endsWith(".part") && it.length() > 0L }
        ) {
            dir
        } else {
            null
        }
    }

    /**
     * Repairs a partially downloaded ONNX speech pack (e.g. encoder downloaded via Marketplace without
     * companion decoder/tokenizer) by downloading only the missing companion files into packDir.
     */
    suspend fun ensureMissingCompanionsInstalled(spec: LocalModelSpec): Boolean = withContext(Dispatchers.IO) {
        if (getInstalledModelDir(spec) != null) return@withContext true
        val packDir = File(modelsDir, spec.id).apply { mkdirs() }
        val existingOnnx = packDir.walkTopDown().maxDepth(3)
            .any { it.isFile && it.name.endsWith(".onnx", ignoreCase = true) && it.length() > 0L }
        if (!existingOnnx || spec.companionFiles.isEmpty()) return@withContext false

        var allOk = true
        for (companion in spec.companionFiles) {
            val targetFile = File(packDir, companion.fileName)
            if (targetFile.exists() && targetFile.length() > 0L) continue
            val candidateUrls = candidateUrlsForFile(spec.id, companion.fileName, companion.downloadUrl)
            var downloaded = false
            for (url in candidateUrls) {
                val partFile = File(packDir, "${companion.fileName}.part")
                val ok = runCatching {
                    val req = Request.Builder().url(url).build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use false
                        val body = resp.body ?: return@use false
                        body.byteStream().use { input ->
                            FileOutputStream(partFile, false).use { output ->
                                input.copyTo(output, bufferSize = 16 * 1024)
                                output.flush()
                            }
                        }
                        if (targetFile.exists()) targetFile.delete()
                        if (!partFile.renameTo(targetFile)) {
                            partFile.copyTo(targetFile, overwrite = true)
                            partFile.delete()
                        }
                        targetFile.exists() && targetFile.length() > 0L
                    }
                }.getOrDefault(false)
                if (ok) {
                    downloaded = true
                    break
                } else {
                    partFile.delete()
                }
            }
            if (!downloaded) allOk = false
        }
        if (allOk && getInstalledModelDir(spec) != null) {
            val primary = getInstalledModelFile(spec)
            updateRegistryStatus(spec, ModelInstallStatus.INSTALLED, primary?.absolutePath, null)
            true
        } else {
            false
        }
    }

    internal fun candidateUrlsForFile(modelId: String, fileName: String, primaryUrl: String): List<String> {
        val baseDir = primaryUrl.substringBeforeLast('/')
        return buildList {
            add(primaryUrl)
            if (modelId == "oriserve_hinglish_apex_onnx") {
                if (fileName.contains("decoder", ignoreCase = true)) {
                    add("$baseDir/decoder_model_merged_quantized.onnx")
                    add("$baseDir/decoder_model_merged_q4.onnx")
                    add("$baseDir/decoder_with_past_model_int8.onnx")
                    add("$baseDir/decoder_with_past_model_quantized.onnx")
                    add("$baseDir/decoder_model_quantized.onnx")
                } else if (fileName.contains("encoder", ignoreCase = true)) {
                    add("$baseDir/encoder_model_q4.onnx")
                    add("$baseDir/encoder_model_quantized.onnx")
                    add("$baseDir/encoder_model_int8.onnx")
                }
            } else if (modelId == "oriserve_hinglish_swift_onnx") {
                if (fileName.contains("decoder", ignoreCase = true)) {
                    add("$baseDir/decoder_model_merged_quantized.onnx")
                    add("$baseDir/decoder_with_past_model_quantized.onnx")
                    add("$baseDir/decoder_model.onnx")
                }
            }
        }.distinct()
    }

    fun calculateUsedStorageBytes(): Long {
        if (!modelsDir.exists()) return 0L
        return modelsDir.walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length() }
    }

    private data class DownloadFileSpec(
        val fileName: String,
        val url: String,
        val expectedSha256: String?
    )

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

                val packDir = File(modelsDir, spec.id).apply { mkdirs() }
                val filesToDownload = buildList {
                    add(
                        DownloadFileSpec(
                            fileName = resolvePrimaryFileName(spec),
                            url = spec.downloadUrl,
                            expectedSha256 = spec.expectedSha256
                        )
                    )
                    spec.companionFiles.forEach { comp ->
                        add(
                            DownloadFileSpec(
                                fileName = comp.fileName,
                                url = comp.downloadUrl,
                                expectedSha256 = comp.expectedSha256
                            )
                        )
                    }
                }

                updateRegistryStatus(spec, ModelInstallStatus.DOWNLOADING, null, null)
                val approxTotal = (spec.approxSizeMb * 1024 * 1024).toLong().coerceAtLeast(1L)
                var completedBytesAcrossFiles = 0L
                var primarySha = ""

                filesToDownload.forEachIndexed { index, fileSpec ->
                    val targetFile = File(packDir, fileSpec.fileName)
                    if (targetFile.exists() && targetFile.length() > 0L) {
                        val existingSha = computeFileSha256(targetFile)
                        if (verifySha256(existingSha, fileSpec.expectedSha256)) {
                            completedBytesAcrossFiles += targetFile.length()
                            if (index == 0) primarySha = existingSha
                            return@forEachIndexed
                        }
                    }

                    val partFile = File(packDir, "${fileSpec.fileName}.part")
                    val existingBytes = if (partFile.exists()) partFile.length() else 0L
                    val stepPrefix = if (filesToDownload.size > 1) "[${index + 1}/${filesToDownload.size}] " else ""

                    _downloads.update {
                        it + (spec.id to ModelDownloadProgress(
                            modelId = spec.id,
                            bytesDownloaded = completedBytesAcrossFiles + existingBytes,
                            totalBytes = approxTotal,
                            progressFraction = ((completedBytesAcrossFiles + existingBytes).toFloat() / approxTotal.toFloat()).coerceIn(0f, 0.98f),
                            statusText = if (existingBytes > 0L) "${stepPrefix}Resuming…" else "${stepPrefix}Connecting…"
                        ))
                    }

                    val candidateUrls = candidateUrlsForFile(spec.id, fileSpec.fileName, fileSpec.url)
                    var lastHttpFailure: Exception? = null
                    var downloadedCurrentFile = false

                    for ((urlIdx, candidateUrl) in candidateUrls.withIndex()) {
                        if (urlIdx > 0) {
                            partFile.delete()
                        }
                        val resumeOffset = if (urlIdx == 0 && partFile.exists()) partFile.length() else 0L
                        val requestBuilder = Request.Builder().url(candidateUrl)
                        if (resumeOffset > 0L) {
                            requestBuilder.addHeader("Range", "bytes=$resumeOffset-")
                        }

                        var shouldTryNextCandidate = false
                        httpClient.newCall(requestBuilder.build()).execute().use { response ->
                            if (!response.isSuccessful && response.code != 416) {
                                if ((response.code == 404 || response.code == 410) && urlIdx < candidateUrls.lastIndex) {
                                    partFile.delete()
                                    shouldTryNextCandidate = true
                                    return@use
                                }
                                if (response.code == 404 || response.code == 410) {
                                    partFile.delete()
                                    lastHttpFailure = IllegalStateException("Pack file unavailable (HTTP ${response.code}: ${fileSpec.fileName}). Check your connection or try another pack.")
                                    return@use
                                }
                                lastHttpFailure = IllegalStateException("Download error HTTP ${response.code} for ${fileSpec.fileName}")
                                return@use
                            }

                            val body = response.body
                            if (body == null) {
                                lastHttpFailure = IllegalStateException("Empty download stream")
                                return@use
                            }
                            val appendMode = response.code == 206 && resumeOffset > 0L
                            val baseOffset = if (appendMode) resumeOffset else 0L
                            val contentLength = body.contentLength()
                            val currentFileTotal = if (contentLength > 0L) baseOffset + contentLength else approxTotal
                            val combinedTotal = maxOf(approxTotal, completedBytesAcrossFiles + currentFileTotal)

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
                                        if (now - lastEmitMs >= 180L || downloaded >= currentFileTotal) {
                                            lastEmitMs = now
                                            val aggregateBytes = completedBytesAcrossFiles + downloaded
                                            val fraction = (aggregateBytes.toFloat() / combinedTotal.coerceAtLeast(1L).toFloat())
                                                .coerceIn(0f, 0.99f)
                                            _downloads.update {
                                                it + (spec.id to ModelDownloadProgress(
                                                    modelId = spec.id,
                                                    bytesDownloaded = aggregateBytes,
                                                    totalBytes = combinedTotal,
                                                    progressFraction = fraction,
                                                    statusText = "$stepPrefix${formatMb(aggregateBytes)} / ${formatMb(combinedTotal)}"
                                                ))
                                            }
                                        }
                                    }
                                    output.flush()
                                }
                            }
                            downloadedCurrentFile = true
                        }
                        if (downloadedCurrentFile) break
                        if (!shouldTryNextCandidate && lastHttpFailure != null) break
                    }

                    if (!downloadedCurrentFile) {
                        throw lastHttpFailure ?: IllegalStateException("Failed to download ${fileSpec.fileName}")
                    }

                    updateRegistryStatus(spec, ModelInstallStatus.VERIFYING, null, null)
                    _downloads.update {
                        it + (spec.id to ModelDownloadProgress(
                            modelId = spec.id,
                            bytesDownloaded = completedBytesAcrossFiles + partFile.length(),
                            totalBytes = maxOf(approxTotal, completedBytesAcrossFiles + partFile.length()),
                            progressFraction = ((index + 1).toFloat() / filesToDownload.size.toFloat()).coerceIn(0.1f, 1f),
                            statusText = "${stepPrefix}Verifying SHA-256…"
                        ))
                    }

                    val computedSha = computeFileSha256(partFile)
                    if (!verifySha256(computedSha, fileSpec.expectedSha256)) {
                        partFile.delete()
                        val mismatchMsg = "SHA-256 verification failed for ${fileSpec.fileName}. Corrupt file discarded."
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
                    completedBytesAcrossFiles += targetFile.length()
                    if (index == 0) primarySha = computedSha
                }

                val primaryTarget = resolveFinalFile(spec)
                updateRegistryStatus(spec, ModelInstallStatus.INSTALLED, primaryTarget.absolutePath, primarySha)
                _downloads.update { it - spec.id }
                onFinished(true, "${spec.name} verified and ready 100% offline.")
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
            ?: return@withContext false to "Model pack is not completely installed yet."
        val digest = computeFileSha256(file)
        val ok = verifySha256(digest, spec.expectedSha256)
        if (ok) {
            updateRegistryStatus(spec, ModelInstallStatus.INSTALLED, file.absolutePath, digest)
            val extras = if (spec.companionFiles.isNotEmpty()) " (+${spec.companionFiles.size} companion files)" else ""
            true to "Verified SHA-256 (${digest.take(12)}…)$extras"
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

    private fun resolvePrimaryFileName(spec: LocalModelSpec): String {
        return spec.downloadUrl.substringAfterLast('/', "model.bin")
            .substringBefore('?')
            .ifBlank { "${spec.id}.bin" }
    }

    private fun resolveFinalFile(spec: LocalModelSpec): File {
        return File(File(modelsDir, spec.id), resolvePrimaryFileName(spec))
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
