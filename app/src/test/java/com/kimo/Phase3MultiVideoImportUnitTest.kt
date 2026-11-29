package com.kimo

import com.kimo.core.database.ClipSessionDao
import com.kimo.core.database.ClipSessionEntity
import com.kimo.core.database.MediaAssetDao
import com.kimo.core.database.MediaAssetEntity
import com.kimo.data.repositories.MediaSessionRepositoryImpl
import com.kimo.domain.media.AssetAnalysisStatus
import com.kimo.domain.media.ClipAnalysisSession
import com.kimo.domain.media.MediaKind
import com.kimo.domain.media.StudioMediaAsset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

private class InMemoryClipSessionDao : ClipSessionDao {
    private val store = MutableStateFlow<Map<String, ClipSessionEntity>>(emptyMap())
    override fun observeAllSessions(): Flow<List<ClipSessionEntity>> =
        store.map { it.values.sortedByDescending { s -> s.updatedAtMs } }
    override suspend fun getSessionById(sessionId: String): ClipSessionEntity? = store.value[sessionId]
    override suspend fun upsertSession(session: ClipSessionEntity) {
        store.value = store.value + (session.id to session)
    }
    override suspend fun deleteSession(sessionId: String) {
        store.value = store.value - sessionId
    }
}

private class InMemoryMediaAssetDao : MediaAssetDao {
    private val store = MutableStateFlow<Map<String, MediaAssetEntity>>(emptyMap())
    override fun observeAssetsForSession(sessionId: String): Flow<List<MediaAssetEntity>> =
        store.map { it.values.filter { a -> a.sessionId == sessionId }.sortedBy { a -> a.orderIndex } }
    override suspend fun getAssetsForSession(sessionId: String): List<MediaAssetEntity> =
        store.value.values.filter { it.sessionId == sessionId }.sortedBy { it.orderIndex }
    override suspend fun findByChecksum(checksum: String): MediaAssetEntity? =
        store.value.values.firstOrNull { it.checksum == checksum && checksum.isNotEmpty() }
    override suspend fun upsertAsset(asset: MediaAssetEntity) {
        store.value = store.value + (asset.id to asset)
    }
    override suspend fun upsertAll(assets: List<MediaAssetEntity>) {
        val next = store.value.toMutableMap()
        assets.forEach { next[it.id] = it }
        store.value = next
    }
    override suspend fun deleteAssetFromSession(sessionId: String, assetId: String) {
        store.value = store.value.filterValues { !(it.sessionId == sessionId && it.id == assetId) }
    }
}

class Phase3MultiVideoImportUnitTest {

    @Test
    fun mediaSessionRepository_deduplicatesByChecksumAndUri_reordersAndRemovesCleanly() = runTest {
        val repo = MediaSessionRepositoryImpl(InMemoryClipSessionDao(), InMemoryMediaAssetDao())
        val session = ClipAnalysisSession(id = "s1", title = "Podcast Batch")
        repo.createOrUpdateSession(session, emptyList())

        val v1 = StudioMediaAsset(
            id = "a1", uri = "content://media/1", displayName = "clip1.mp4", mimeType = "video/mp4",
            mediaKind = MediaKind.VIDEO, durationMs = 45_000L, width = 1920, height = 1080, frameRate = 30f,
            videoCodec = "video/avc", audioCodec = "audio/mp4a-latm", audioAvailable = true, checksum = "sha_1"
        )
        val v1DupChecksum = v1.copy(id = "a1_dup", uri = "content://media/1_copy")
        val v2 = StudioMediaAsset(
            id = "a2", uri = "content://media/2", displayName = "clip2.mp4", mimeType = "video/mp4",
            mediaKind = MediaKind.VIDEO, durationMs = 20_000L, width = 1080, height = 1920, frameRate = 60f,
            videoCodec = "video/hevc", audioAvailable = false, analysisStatus = AssetAnalysisStatus.PENDING, checksum = "sha_2"
        )

        val added = repo.addAssetsToSession("s1", listOf(v1, v1DupChecksum, v2))
        assertEquals(2, added.size)

        repo.reorderSessionAssets("s1", listOf("a2", "a1"))
        val afterReorder = repo.observeAssetsForSession("s1").first()
        assertEquals(listOf("a2", "a1"), afterReorder.map { it.id })
        assertEquals(listOf(0, 1), afterReorder.map { it.orderIndex })

        assertNotNull(repo.findByChecksum("sha_2"))

        repo.removeAssetFromSession("s1", "a2")
        val afterRemove = repo.observeAssetsForSession("s1").first()
        assertEquals(listOf("a1"), afterRemove.map { it.id })
        assertEquals(0, afterRemove.first().orderIndex)
    }
}
