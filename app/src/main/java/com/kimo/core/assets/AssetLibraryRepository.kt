package com.kimo.core.assets

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.TrackType
import com.kimo.core.model.TransformSpec
import com.kimo.core.timeline.TimelineEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
data class AssetLibraryPrefsSnapshot(
    val favoriteIds: Set<String> = emptySet(),
    val recentIds: List<String> = emptyList(),
    val cachedRemoteItems: List<StudioAssetItem> = emptyList()
)

data class AssetQueryResult(
    val items: List<StudioAssetItem>,
    val hasMoreRemote: Boolean,
    val nextRemoteOffset: Int,
    val usedOfflineFallback: Boolean = false
)

/**
 * Unified Asset & Sticker Repository backing the Studio Assets Picker drawer.
 * Combines built-in vector/canvas packs, open-source paginated Iconify SVGs, persisted
 * Favorites & Recents, disk preview cache, and timeline clip attachment.
 */
object AssetLibraryRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun loadPrefs(context: Context): AssetLibraryPrefsSnapshot {
        val file = File(context.filesDir, "asset_library_prefs.json")
        if (!file.exists()) return AssetLibraryPrefsSnapshot()
        return runCatching {
            json.decodeFromString<AssetLibraryPrefsSnapshot>(file.readText())
        }.getOrDefault(AssetLibraryPrefsSnapshot())
    }

    fun savePrefs(context: Context, prefs: AssetLibraryPrefsSnapshot) {
        val file = File(context.filesDir, "asset_library_prefs.json")
        runCatching {
            file.writeText(json.encodeToString(prefs))
        }
    }

    fun toggleFavorite(context: Context, item: StudioAssetItem): AssetLibraryPrefsSnapshot {
        val cur = loadPrefs(context)
        val nextFavs = if (item.id in cur.favoriteIds) cur.favoriteIds - item.id else cur.favoriteIds + item.id
        val nextCached = if (item.isOpenSource) {
            (listOf(item) + cur.cachedRemoteItems).distinctBy { it.id }.take(60)
        } else cur.cachedRemoteItems
        val updated = cur.copy(favoriteIds = nextFavs, cachedRemoteItems = nextCached)
        savePrefs(context, updated)
        return updated
    }

    fun recordRecent(context: Context, item: StudioAssetItem): AssetLibraryPrefsSnapshot {
        val cur = loadPrefs(context)
        val nextRecent = (listOf(item.id) + cur.recentIds).distinct().take(24)
        val nextCached = if (item.isOpenSource) {
            (listOf(item) + cur.cachedRemoteItems).distinctBy { it.id }.take(60)
        } else cur.cachedRemoteItems
        val updated = cur.copy(recentIds = nextRecent, cachedRemoteItems = nextCached)
        savePrefs(context, updated)
        return updated
    }

    suspend fun loadAssets(
        context: Context,
        category: AssetCategory,
        sourceFilter: AssetSourceFilter,
        query: String,
        remoteOffset: Int = 0
    ): AssetQueryResult = withContext(Dispatchers.IO) {
        val prefs = loadPrefs(context)
        val q = query.trim().lowercase()

        val includeBuiltIn = sourceFilter != AssetSourceFilter.OPEN_SOURCE &&
            category != AssetCategory.OPEN_LIBRARY
        val includeRemote = sourceFilter == AssetSourceFilter.OPEN_SOURCE ||
            category == AssetCategory.OPEN_LIBRARY ||
            (category == AssetCategory.ALL && sourceFilter == AssetSourceFilter.ALL)

        val builtInMatches = if (includeBuiltIn) {
            BuiltInAssetsCatalog.items.filter { item ->
                val catOk = category == AssetCategory.ALL || item.category == category
                val qOk = q.isEmpty() ||
                    item.title.lowercase().contains(q) ||
                    item.subtitle.lowercase().contains(q) ||
                    item.category.label.lowercase().contains(q)
                val filterOk = when (sourceFilter) {
                    AssetSourceFilter.ALL, AssetSourceFilter.BUILT_IN -> true
                    AssetSourceFilter.FAVORITES -> item.id in prefs.favoriteIds
                    AssetSourceFilter.RECENT -> item.id in prefs.recentIds
                    AssetSourceFilter.OPEN_SOURCE -> false
                }
                catOk && qOk && filterOk
            }
        } else emptyList()

        if (sourceFilter == AssetSourceFilter.FAVORITES || sourceFilter == AssetSourceFilter.RECENT) {
            val pool = (BuiltInAssetsCatalog.items + OpenSourceAnimatedStickerClient.curatedSeedAnimatedItems() + prefs.cachedRemoteItems + OpenSourceStickerClient.offlineFallbackItems(""))
                .distinctBy { it.id }
            val filtered = pool.filter { item ->
                val catOk = category == AssetCategory.ALL || item.category == category
                val qOk = q.isEmpty() || item.title.lowercase().contains(q) || item.subtitle.lowercase().contains(q)
                val membership = if (sourceFilter == AssetSourceFilter.FAVORITES) {
                    item.id in prefs.favoriteIds
                } else {
                    item.id in prefs.recentIds
                }
                catOk && qOk && membership
            }
            val ordered = if (sourceFilter == AssetSourceFilter.RECENT) {
                val orderMap = prefs.recentIds.withIndex().associate { it.value to it.index }
                filtered.sortedBy { orderMap[it.id] ?: Int.MAX_VALUE }
            } else filtered
            return@withContext AssetQueryResult(
                items = ordered,
                hasMoreRemote = false,
                nextRemoteOffset = 0
            )
        }

        if (category == AssetCategory.ANIMATED) {
            val giphyStickers = if (GiphyMediaClient.isConfigured()) {
                GiphyMediaClient.searchStickers(context = context, query = query, limit = 18)
            } else emptyList()
            val animated = OpenSourceAnimatedStickerClient.searchAnimatedStickers(
                context = context,
                query = query
            )
            return@withContext AssetQueryResult(
                items = (giphyStickers + animated).distinctBy { it.id },
                hasMoreRemote = false,
                nextRemoteOffset = 0
            )
        }

        if (category == AssetCategory.GIFS) {
            val giphyGifs = if (GiphyMediaClient.isConfigured()) {
                GiphyMediaClient.searchGifs(context = context, query = query, limit = 20)
            } else emptyList()
            val gifs = OpenSourceAnimatedStickerClient.searchWikimediaGifs(
                context = context,
                query = query
            )
            return@withContext AssetQueryResult(
                items = (giphyGifs + gifs).distinctBy { it.id },
                hasMoreRemote = false,
                nextRemoteOffset = 0
            )
        }

        val remotePage = if (includeRemote) {
            OpenSourceStickerClient.searchRemoteAssets(
                context = context,
                query = query,
                offset = remoteOffset,
                limit = 36
            )
        } else {
            OpenSourceAssetPage(emptyList(), 0, 0, hasMore = false)
        }

        val animatedSeedMatches = if (category == AssetCategory.ALL && sourceFilter == AssetSourceFilter.ALL && remoteOffset == 0) {
            OpenSourceAnimatedStickerClient.curatedSeedAnimatedItems().filter { item ->
                q.isEmpty() || item.title.lowercase().contains(q) || item.subtitle.lowercase().contains(q)
            }.take(8)
        } else {
            emptyList()
        }

        val combined = if (remoteOffset > 0) {
            remotePage.items
        } else {
            (builtInMatches + animatedSeedMatches + remotePage.items).distinctBy { it.id }
        }

        AssetQueryResult(
            items = combined,
            hasMoreRemote = remotePage.hasMore,
            nextRemoteOffset = remotePage.nextOffset,
            usedOfflineFallback = remotePage.fromFallback && (sourceFilter == AssetSourceFilter.OPEN_SOURCE || category == AssetCategory.OPEN_LIBRARY)
        )
    }

    suspend fun loadPreviewBitmap(
        context: Context,
        item: StudioAssetItem,
        customization: AssetStyleCustomization = AssetStyleCustomization()
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (item.isAnimated) return@withContext null
        if (!item.isOpenSource) {
            BuiltInAssetsCatalog.renderBuiltInBitmap(item, customization)
        } else {
            val svgXml = OpenSourceStickerClient.fetchOrLoadSvgXml(context, item) ?: return@withContext null
            val tintInt = if (item.supportsTint) {
                (customization.tintColorHex ?: item.defaultAccentHex).toInt()
            } else {
                customization.tintColorHex?.toInt()
            }
            OpenSourceStickerClient.parseSvgXmlToBitmap(
                svgXml = svgXml,
                widthPx = 220,
                heightPx = 220,
                tintColorInt = tintInt,
                opacity = customization.opacity,
                strokeScale = (customization.strokeWidthPx / 14f).coerceIn(0.5f, 2.5f)
            )
        }
    }

    suspend fun attachAssetToProject(
        context: Context,
        project: EditorProject,
        item: StudioAssetItem,
        customization: AssetStyleCustomization,
        insertAtUs: Long
    ): Pair<EditorProject, Pair<String, String>> = withContext(Dispatchers.IO) {
        val pngFile = if (item.isAnimated) {
            OpenSourceAnimatedStickerClient.ensureLocalAnimatedFile(context, item)
                ?: BuiltInAssetsCatalog.ensureBuiltInPngFile(
                    context,
                    BuiltInAssetsCatalog.items.first(),
                    customization
                )
        } else if (item.isOpenSource) {
            OpenSourceStickerClient.materializeRemoteAssetPng(context, item, customization)
                ?: BuiltInAssetsCatalog.ensureBuiltInPngFile(
                    context,
                    BuiltInAssetsCatalog.items.first(),
                    customization
                )
        } else {
            BuiltInAssetsCatalog.ensureBuiltInPngFile(context, item, customization)
        }

        recordRecent(context, item)

        val existingAsset = project.assets.firstOrNull { it.localPath == pngFile.absolutePath }
        val asset = existingAsset ?: MediaAsset(
            id = "asset_stk_${item.id.take(12)}_${UUID.randomUUID().toString().take(4)}",
            uri = Uri.fromFile(pngFile).toString(),
            localPath = pngFile.absolutePath,
            displayName = item.title,
            mediaType = MediaType.IMAGE,
            durationUs = 4_000_000L,
            width = item.widthPx,
            height = item.heightPx
        )

        val safeStartUs = insertAtUs.coerceAtLeast(0L)
        val clipDurationUs = 4_000_000L
        val existingFreeTrack = project.tracks.firstOrNull { track ->
            track.type == item.trackType &&
                !track.locked &&
                !TimelineEngine.hasTimeOverlap(track, safeStartUs, clipDurationUs)
        }
        val existingCount = project.tracks.count { it.type == item.trackType }
        val targetTrack = existingFreeTrack ?: EditorTrack(
            id = "track_${item.trackType.name.lowercase()}_${UUID.randomUUID().toString().take(4)}",
            name = if (existingCount == 0) item.trackType.displayLabel else "${item.trackType.displayLabel} ${existingCount + 1}",
            type = item.trackType
        )
        val isNewTrack = existingFreeTrack == null
        val isFullFrame = item.category == AssetCategory.FRAMES
        val scale = if (isFullFrame) 0.98f else 0.56f
        val newClip = EditorClip(
            id = "clip_${UUID.randomUUID().toString().take(8)}",
            assetId = asset.id,
            label = item.title,
            timelineStartUs = safeStartUs,
            sourceStartUs = 0L,
            sourceEndUs = clipDurationUs,
            transform = TransformSpec(
                translateY = if (item.id == "stk_creator_badge") 0.28f else 0f,
                scaleX = scale,
                scaleY = scale
            )
        )
        val updatedTracks = if (isNewTrack) {
            // Prepend new overlay/sticker layer so newly added asset always renders ON TOP
            listOf(targetTrack.copy(clips = listOf(newClip))) + project.tracks
        } else {
            project.tracks.map { t ->
                if (t.id == targetTrack.id) t.copy(clips = (t.clips + newClip).sortedBy { it.timelineStartUs }) else t
            }
        }
        val updatedAssets = if (existingAsset == null) project.assets + asset else project.assets
        val baseNext = project.copy(
            tracks = updatedTracks,
            assets = updatedAssets,
            updatedAt = System.currentTimeMillis()
        )
        baseNext.copy(durationUs = TimelineEngine.computeProjectDurationUs(baseNext)) to (targetTrack.id to newClip.id)
    }
}
