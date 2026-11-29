package com.kimo.feature.clipstudio

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.kimo.core.dispatchers.DispatcherProvider
import com.kimo.core.permissions.MediaPermissionHelper
import com.kimo.domain.common.DomainErrorCode
import com.kimo.domain.common.OperationResult
import com.kimo.domain.media.AnalysisPipelineStage
import com.kimo.domain.media.AssetAnalysisStatus
import com.kimo.domain.media.ClipAnalysisSession
import com.kimo.domain.media.MediaKind
import com.kimo.domain.media.StudioMediaAsset
import com.kimo.domain.repository.MediaSessionRepository
import com.kimo.engine.mediaprobe.AndroidMediaProbeEngine
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class MultiVideoImportProgress(
    val isImporting: Boolean = false,
    val totalCount: Int = 0,
    val processedCount: Int = 0,
    val duplicateSkippedCount: Int = 0,
    val currentFileName: String = "",
    val warnings: List<String> = emptyList()
)

class MultiVideoImportCoordinator(
    private val context: Context,
    private val mediaSessionRepository: MediaSessionRepository,
    private val probeEngine: AndroidMediaProbeEngine,
    private val dispatchers: DispatcherProvider
) {
    private val _progress = MutableStateFlow(MultiVideoImportProgress())
    val progress: StateFlow<MultiVideoImportProgress> = _progress.asStateFlow()

    suspend fun ensureSession(sessionId: String?, title: String = "AI Clip Studio Session"): ClipAnalysisSession {
        val id = sessionId ?: "clip_session_${UUID.randomUUID().toString().take(8)}"
        val now = System.currentTimeMillis()
        val session = ClipAnalysisSession(
            id = id,
            title = title,
            stage = AnalysisPipelineStage.IMPORTING,
            createdAtMs = now,
            updatedAtMs = now
        )
        mediaSessionRepository.createOrUpdateSession(session, emptyList())
        return session
    }

    suspend fun importUrisIntoSession(
        sessionId: String,
        uris: List<Uri>
    ): List<StudioMediaAsset> = withContext(dispatchers.io) {
        if (uris.isEmpty()) return@withContext emptyList()
        val warnings = mutableListOf<String>()
        var duplicates = 0
        val importedAssets = mutableListOf<StudioMediaAsset>()

        _progress.value = MultiVideoImportProgress(
            isImporting = true,
            totalCount = uris.size,
            processedCount = 0
        )

        uris.forEachIndexed { index, uri ->
            MediaPermissionHelper.tryTakePersistableReadPermission(context, uri)
            val (displayName, sizeBytes) = queryDisplayNameAndSize(uri)
            val mimeType = context.contentResolver.getType(uri) ?: "video/mp4"
            val mediaKind = when {
                mimeType.startsWith("image/") -> MediaKind.IMAGE
                mimeType.startsWith("audio/") -> MediaKind.AUDIO
                else -> MediaKind.VIDEO
            }

            _progress.value = _progress.value.copy(
                processedCount = index,
                currentFileName = displayName
            )

            val checksum = probeEngine.computeStreamingChecksum(uri)
            val existingByChecksum = mediaSessionRepository.findByChecksum(checksum)
            if (existingByChecksum != null && existingByChecksum.uri == uri.toString()) {
                duplicates++
                warnings.add("Skipped duplicate: $displayName")
                return@forEachIndexed
            }

            val assetId = "asset_${UUID.randomUUID().toString().take(10)}"
            val initialAsset = StudioMediaAsset(
                id = assetId,
                uri = uri.toString(),
                displayName = displayName,
                mimeType = mimeType,
                mediaKind = mediaKind,
                fileSize = sizeBytes,
                importTimestamp = System.currentTimeMillis(),
                checksum = checksum
            )

            val probeOutcome = probeEngine.probe(initialAsset)
            val thumbPath = if (mediaKind != MediaKind.AUDIO) {
                probeEngine.extractThumbnailToCache(assetId, uri)
            } else {
                null
            }

            val inspectedAsset = when (probeOutcome) {
                is OperationResult.Success -> {
                    val report = probeOutcome.data
                    initialAsset.copy(
                        durationMs = report.durationMs,
                        width = report.width,
                        height = report.height,
                        frameRate = report.frameRate,
                        videoCodec = report.videoCodec,
                        audioCodec = report.audioCodec,
                        audioAvailable = report.audioAvailable,
                        rotationDegrees = report.rotationDegrees,
                        bitrateBps = report.bitrateBps,
                        isVariableFrameRate = report.isVariableFrameRate,
                        thumbnailReference = thumbPath,
                        analysisStatus = AssetAnalysisStatus.PENDING
                    )
                }
                is OperationResult.Failure -> {
                    val status = if (probeOutcome.error.code == DomainErrorCode.UNSUPPORTED_CODEC) {
                        AssetAnalysisStatus.UNSUPPORTED_CODEC
                    } else {
                        AssetAnalysisStatus.FAILED
                    }
                    warnings.add("$displayName: ${probeOutcome.error.message}")
                    initialAsset.copy(
                        thumbnailReference = thumbPath,
                        analysisStatus = status,
                        failureReason = probeOutcome.error.message
                    )
                }
            }

            importedAssets.add(inspectedAsset)
        }

        val added = mediaSessionRepository.addAssetsToSession(sessionId, importedAssets)
        duplicates += (importedAssets.size - added.size).coerceAtLeast(0)

        _progress.value = MultiVideoImportProgress(
            isImporting = false,
            totalCount = uris.size,
            processedCount = uris.size,
            duplicateSkippedCount = duplicates,
            warnings = warnings
        )
        added
    }

    suspend fun removeAsset(sessionId: String, assetId: String) {
        mediaSessionRepository.removeAssetFromSession(sessionId, assetId)
    }

    suspend fun reorderAssets(sessionId: String, orderedAssetIds: List<String>) {
        mediaSessionRepository.reorderSessionAssets(sessionId, orderedAssetIds)
    }

    private fun queryDisplayNameAndSize(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "clip.mp4"
        var size = 0L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                    if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                }
            }
        }
        return name to size
    }
}
