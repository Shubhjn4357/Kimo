package com.kimo.data.repositories

import com.kimo.core.database.ClipSessionDao
import com.kimo.core.database.ClipSessionEntity
import com.kimo.core.database.MediaAssetDao
import com.kimo.core.database.MediaAssetEntity
import com.kimo.domain.media.AnalysisPipelineStage
import com.kimo.domain.media.AssetAnalysisStatus
import com.kimo.domain.media.ClipAnalysisSession
import com.kimo.domain.media.MediaKind
import com.kimo.domain.media.StudioMediaAsset
import com.kimo.domain.repository.MediaSessionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class MediaSessionRepositoryImpl(
    private val sessionDao: ClipSessionDao,
    private val assetDao: MediaAssetDao
) : MediaSessionRepository {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    override fun observeAllSessions(): Flow<List<ClipAnalysisSession>> {
        return sessionDao.observeAllSessions().map { list -> list.map { it.toDomain() } }
    }

    override fun observeAssetsForSession(sessionId: String): Flow<List<StudioMediaAsset>> {
        return assetDao.observeAssetsForSession(sessionId).map { list -> list.map { it.toDomain() } }
    }

    override suspend fun createOrUpdateSession(session: ClipAnalysisSession, assets: List<StudioMediaAsset>) {
        val ordered = assets.mapIndexed { index, asset -> asset.copy(orderIndex = index) }
        val updatedSession = session.copy(
            assetIds = ordered.map { it.id },
            updatedAtMs = System.currentTimeMillis()
        )
        sessionDao.upsertSession(updatedSession.toEntity())
        if (ordered.isNotEmpty()) {
            assetDao.upsertAll(ordered.map { it.toEntity(session.id) })
        }
    }

    override suspend fun addAssetsToSession(
        sessionId: String,
        assets: List<StudioMediaAsset>
    ): List<StudioMediaAsset> {
        val existing = assetDao.getAssetsForSession(sessionId).map { it.toDomain() }
        val existingChecksums = existing.mapNotNull { it.checksum.takeIf(String::isNotBlank) }.toHashSet()
        val existingUris = existing.map { it.uri }.toHashSet()

        val uniqueAdditions = mutableListOf<StudioMediaAsset>()
        var nextIndex = existing.size
        for (candidate in assets) {
            val dupByChecksum = candidate.checksum.isNotBlank() && candidate.checksum in existingChecksums
            val dupByUri = candidate.uri in existingUris
            if (!dupByChecksum && !dupByUri) {
                val ordered = candidate.copy(orderIndex = nextIndex++)
                uniqueAdditions.add(ordered)
                if (ordered.checksum.isNotBlank()) existingChecksums.add(ordered.checksum)
                existingUris.add(ordered.uri)
            }
        }

        if (uniqueAdditions.isNotEmpty()) {
            assetDao.upsertAll(uniqueAdditions.map { it.toEntity(sessionId) })
            val session = sessionDao.getSessionById(sessionId)?.toDomain()
            if (session != null) {
                val mergedIds = existing.map { it.id } + uniqueAdditions.map { it.id }
                sessionDao.upsertSession(
                    session.copy(
                        assetIds = mergedIds,
                        updatedAtMs = System.currentTimeMillis()
                    ).toEntity()
                )
            }
        }
        return uniqueAdditions
    }

    override suspend fun removeAssetFromSession(sessionId: String, assetId: String) {
        assetDao.deleteAssetFromSession(sessionId, assetId)
        val remaining = assetDao.getAssetsForSession(sessionId).mapIndexed { index, entity ->
            entity.copy(orderIndex = index)
        }
        if (remaining.isNotEmpty()) {
            assetDao.upsertAll(remaining)
        }
        sessionDao.getSessionById(sessionId)?.toDomain()?.let { session ->
            sessionDao.upsertSession(
                session.copy(
                    assetIds = remaining.map { it.id },
                    completedAssetIds = session.completedAssetIds.filterNot { it == assetId },
                    updatedAtMs = System.currentTimeMillis()
                ).toEntity()
            )
        }
    }

    override suspend fun reorderSessionAssets(sessionId: String, orderedAssetIds: List<String>) {
        val current = assetDao.getAssetsForSession(sessionId).associateBy { it.id }
        val reordered = orderedAssetIds.mapIndexedNotNull { idx, id ->
            current[id]?.copy(orderIndex = idx)
        }
        val missing = current.values
            .filter { it.id !in orderedAssetIds }
            .mapIndexed { idx, entity -> entity.copy(orderIndex = reordered.size + idx) }
        val all = reordered + missing
        if (all.isNotEmpty()) {
            assetDao.upsertAll(all)
        }
        sessionDao.getSessionById(sessionId)?.toDomain()?.let { session ->
            sessionDao.upsertSession(
                session.copy(
                    assetIds = all.map { it.id },
                    updatedAtMs = System.currentTimeMillis()
                ).toEntity()
            )
        }
    }

    override suspend fun updateAsset(asset: StudioMediaAsset) {
        // Preserve session link by looking up existing row if present
        val existingByChecksum = if (asset.checksum.isNotBlank()) assetDao.findByChecksum(asset.checksum) else null
        val sessionId = existingByChecksum?.sessionId ?: "default_session"
        assetDao.upsertAsset(asset.toEntity(sessionId))
    }

    override suspend fun findByChecksum(checksum: String): StudioMediaAsset? {
        if (checksum.isBlank()) return null
        return assetDao.findByChecksum(checksum)?.toDomain()
    }

    private fun ClipSessionEntity.toDomain(): ClipAnalysisSession {
        val assetIds = runCatching { json.decodeFromString<List<String>>(assetIdsJson) }.getOrDefault(emptyList())
        val completedIds = runCatching { json.decodeFromString<List<String>>(completedAssetIdsJson) }.getOrDefault(emptyList())
        val parsedStage = runCatching { AnalysisPipelineStage.valueOf(stage) }.getOrDefault(AnalysisPipelineStage.IMPORTING)
        return ClipAnalysisSession(
            id = id,
            title = title,
            assetIds = assetIds,
            stage = parsedStage,
            progress = progress,
            isRunning = isRunning,
            completedAssetIds = completedIds,
            errorMessage = errorMessage,
            createdAtMs = createdAtMs,
            updatedAtMs = updatedAtMs
        )
    }

    private fun ClipAnalysisSession.toEntity(): ClipSessionEntity {
        return ClipSessionEntity(
            id = id,
            title = title,
            assetIdsJson = json.encodeToString(assetIds),
            stage = stage.name,
            progress = progress,
            isRunning = isRunning,
            completedAssetIdsJson = json.encodeToString(completedAssetIds),
            errorMessage = errorMessage,
            createdAtMs = createdAtMs,
            updatedAtMs = updatedAtMs
        )
    }

    private fun MediaAssetEntity.toDomain(): StudioMediaAsset {
        return StudioMediaAsset(
            id = id,
            uri = uri,
            displayName = displayName,
            mimeType = mimeType,
            mediaKind = runCatching { MediaKind.valueOf(mediaKind) }.getOrDefault(MediaKind.VIDEO),
            fileSize = fileSize,
            durationMs = durationMs,
            width = width,
            height = height,
            frameRate = frameRate,
            videoCodec = videoCodec,
            audioCodec = audioCodec,
            audioAvailable = audioAvailable,
            importTimestamp = importTimestamp,
            analysisStatus = runCatching { AssetAnalysisStatus.valueOf(analysisStatus) }.getOrDefault(AssetAnalysisStatus.PENDING),
            thumbnailReference = thumbnailReference,
            checksum = checksum,
            rotationDegrees = rotationDegrees,
            bitrateBps = bitrateBps,
            isVariableFrameRate = isVariableFrameRate,
            orderIndex = orderIndex,
            failureReason = failureReason
        )
    }

    private fun StudioMediaAsset.toEntity(sessionId: String): MediaAssetEntity {
        return MediaAssetEntity(
            id = id,
            sessionId = sessionId,
            uri = uri,
            displayName = displayName,
            mimeType = mimeType,
            mediaKind = mediaKind.name,
            fileSize = fileSize,
            durationMs = durationMs,
            width = width,
            height = height,
            frameRate = frameRate,
            videoCodec = videoCodec,
            audioCodec = audioCodec,
            audioAvailable = audioAvailable,
            importTimestamp = importTimestamp,
            analysisStatus = analysisStatus.name,
            thumbnailReference = thumbnailReference,
            checksum = checksum,
            rotationDegrees = rotationDegrees,
            bitrateBps = bitrateBps,
            isVariableFrameRate = isVariableFrameRate,
            orderIndex = orderIndex,
            failureReason = failureReason
        )
    }
}
