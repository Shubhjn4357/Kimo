package com.kimo.core.assets

import android.content.Context
import android.util.Log
import com.kimo.BuildConfig
import com.kimo.core.model.TrackType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Optional GIPHY v1 GIF & Animated Sticker search client.
 *
 * Uses `BuildConfig.GIPHY_API_KEY` configured via the Secrets panel in AI Studio.
 * When no GIPHY key is configured, [isConfigured] returns `false` and callers automatically
 * fall back to Kimo's 100% free, zero-key Noto Animated Emoji + Wikimedia GIF engines.
 */
object GiphyMediaClient {

    private const val TAG = "GiphyMediaClient"
    private const val PLACEHOLDER_KEY = "GIPHY_API_KEY_DEFAULT_VALUE"
    private const val USER_AGENT = "KimoCreatorStudio/1.0 (Android; GiphyClient)"

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .build()
    }

    fun isUsableKey(rawKey: String?): Boolean {
        val trimmed = rawKey.orEmpty().trim()
        return trimmed.isNotBlank() && !trimmed.equals(PLACEHOLDER_KEY, ignoreCase = true)
    }

    fun resolvedApiKey(): String {
        val raw = runCatching { BuildConfig.GIPHY_API_KEY }.getOrDefault("").trim()
        return if (isUsableKey(raw)) raw else ""
    }

    fun isConfigured(): Boolean = resolvedApiKey().isNotEmpty()

    suspend fun searchGifs(
        context: Context,
        query: String,
        limit: Int = 20
    ): List<StudioAssetItem> = searchInternal(
        context = context,
        query = query,
        isSticker = false,
        limit = limit
    )

    suspend fun searchStickers(
        context: Context,
        query: String,
        limit: Int = 20
    ): List<StudioAssetItem> = searchInternal(
        context = context,
        query = query,
        isSticker = true,
        limit = limit
    )

    private suspend fun searchInternal(
        context: Context,
        query: String,
        isSticker: Boolean,
        limit: Int
    ): List<StudioAssetItem> = withContext(Dispatchers.IO) {
        val apiKey = resolvedApiKey()
        if (apiKey.isEmpty()) return@withContext emptyList()

        val cleanQuery = query.trim().ifBlank { if (isSticker) "reaction" else "cinematic" }
        val endpoint = if (isSticker) "stickers" else "gifs"
        val safeLimit = limit.coerceIn(1, 36)
        val cacheDir = File(context.filesDir, "kimo_assets_cache/giphy_search").apply { mkdirs() }
        val cacheKey = "${endpoint}_${cleanQuery.lowercase().replace(Regex("[^a-z0-9]+"), "_").take(36)}"
        val cacheFile = File(cacheDir, "$cacheKey.json")

        val encodedQuery = URLEncoder.encode(cleanQuery, "UTF-8")
        val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
        val url = "https://api.giphy.com/v1/$endpoint/search" +
            "?api_key=$encodedKey&q=$encodedQuery&limit=$safeLimit&rating=pg-13&lang=en"

        val rawJson = fetchJson(url)?.also {
            runCatching { cacheFile.writeText(it) }
        } ?: cacheFile.takeIf { it.exists() && it.length() > 20L }?.let {
            runCatching { it.readText() }.getOrNull()
        } ?: return@withContext emptyList()

        parseGiphyResponse(rawJson = rawJson, isSticker = isSticker, limit = safeLimit)
    }

    internal fun parseGiphyResponse(
        rawJson: String,
        isSticker: Boolean,
        limit: Int = 24
    ): List<StudioAssetItem> {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
        val data = root.optJSONArray("data") ?: return emptyList()
        val out = mutableListOf<StudioAssetItem>()

        for (i in 0 until data.length()) {
            if (out.size >= limit) break
            val item = data.optJSONObject(i) ?: continue
            val id = item.optString("id").trim()
            if (id.isEmpty()) continue
            val images = item.optJSONObject("images") ?: continue
            val preferred = images.optJSONObject("fixed_height")
                ?: images.optJSONObject("downsized_medium")
                ?: images.optJSONObject("original")
                ?: continue
            val preview = images.optJSONObject("fixed_height_small")
                ?: images.optJSONObject("fixed_width_small")
                ?: preferred

            val mediaUrl = preferred.optString("url").takeIf { it.startsWith("http") }
                ?: preferred.optString("webp").takeIf { it.startsWith("http") }
                ?: continue
            val previewUrl = preview.optString("url").takeIf { it.startsWith("http") } ?: mediaUrl
            val width = preferred.optString("width").toIntOrNull()?.coerceIn(96, 1080) ?: 480
            val height = preferred.optString("height").toIntOrNull()?.coerceIn(96, 1080) ?: 480
            val title = item.optString("title")
                .trim()
                .replace(Regex("\\s+GIF$", RegexOption.IGNORE_CASE), "")
                .ifBlank { if (isSticker) "GIPHY Sticker" else "GIPHY GIF" }
                .take(36)

            out += StudioAssetItem(
                id = if (isSticker) "giphy_stk_$id" else "giphy_gif_$id",
                title = title,
                subtitle = if (isSticker) "GIPHY Animated Sticker" else "GIPHY Animated GIF",
                category = if (isSticker) AssetCategory.ANIMATED else AssetCategory.GIFS,
                isOpenSource = true,
                isAnimated = true,
                trackType = TrackType.STICKER,
                widthPx = width,
                heightPx = height,
                supportsTint = false,
                licenseAttribution = "Powered by GIPHY",
                remotePreviewUrl = previewUrl,
                remoteMediaUrl = mediaUrl
            )
        }
        return out.distinctBy { it.id }
    }

    private fun fetchJson(url: String): String? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w(TAG, "GIPHY search returned HTTP ${resp.code}")
                    return@use null
                }
                resp.body?.string()
            }
        }.onFailure { err ->
            Log.w(TAG, "GIPHY search skipped: ${err.localizedMessage}")
        }.getOrNull()
    }
}
