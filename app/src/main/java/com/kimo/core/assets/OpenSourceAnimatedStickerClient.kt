package com.kimo.core.assets

import android.content.Context
import com.kimo.core.model.TrackType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * 100% Free, Zero-API-Key Animated Stickers & GIFs Client powered by:
 * 1. Google Noto Animated Emojis (https://googlefonts.github.io/noto-emoji-animation/data/api.json +
 *    https://fonts.gstatic.com/s/e/notoemoji/latest/{codepoint}/512.gif) — CC BY 4.0 / Apache 2.0.
 * 2. Wikimedia Commons Animated GIFs (https://commons.wikimedia.org/w/api.php filetype:bitmap gif) — CC / Public Domain.
 */
object OpenSourceAnimatedStickerClient {

    private const val USER_AGENT = "KimoCreatorStudio/1.0 (Android; AnimatedStickers)"
    private const val NOTO_API_URL = "https://googlefonts.github.io/noto-emoji-animation/data/api.json"
    private const val MAX_GIF_BYTES = 5L * 1024L * 1024L

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .build()
    }

    private data class SeedAnimatedEmoji(val codepoint: String, val title: String, val keywords: String)

    // Instant creator-favorite Noto animated emojis available immediately before/without network wait
    private val curatedNotoSeeds = listOf(
        SeedAnimatedEmoji("1f525", "Fire Blaze", "fire flame lit hot viral"),
        SeedAnimatedEmoji("1f4af", "100 Score", "100 hundred perfect real"),
        SeedAnimatedEmoji("1f602", "Laughing Tears", "lol laugh funny happy"),
        SeedAnimatedEmoji("1f60d", "Heart Eyes", "love heart adore reaction"),
        SeedAnimatedEmoji("2728", "Sparkles", "sparkles magic glow stars"),
        SeedAnimatedEmoji("1f680", "Rocket Launch", "rocket space boost launch"),
        SeedAnimatedEmoji("1f92f", "Mind Blown", "mind blown shock boom"),
        SeedAnimatedEmoji("1f44f", "Applause", "clap applause bravo"),
        SeedAnimatedEmoji("1f44d", "Thumbs Up", "like thumbs up good approve"),
        SeedAnimatedEmoji("1f929", "Star Struck", "wow star eyes excited"),
        SeedAnimatedEmoji("1f389", "Party Popper", "party confetti celebrate"),
        SeedAnimatedEmoji("1f62d", "Loud Crying", "cry sad tears dramatic"),
        SeedAnimatedEmoji("1f480", "Skull Laugh", "dead skull funny reaction"),
        SeedAnimatedEmoji("1f911", "Money Face", "money cash rich dollar"),
        SeedAnimatedEmoji("1f60e", "Cool Shades", "cool sunglasses chill boss"),
        SeedAnimatedEmoji("1f914", "Thinking", "think wonder hmm question"),
        SeedAnimatedEmoji("2764_fe0f", "Red Heart", "heart love red pulse"),
        SeedAnimatedEmoji("1f496", "Sparkling Heart", "heart sparkle cute love"),
        SeedAnimatedEmoji("1f440", "Side Eyes", "eyes look watch sus"),
        SeedAnimatedEmoji("1f631", "Screaming Shock", "omg scream shocked gasp"),
        SeedAnimatedEmoji("1f973", "Party Face", "party birthday celebrate"),
        SeedAnimatedEmoji("1f621", "Angry Steam", "mad angry rage fire"),
        SeedAnimatedEmoji("1f97a", "Pleading Eyes", "please cute puppy eyes"),
        SeedAnimatedEmoji("26a1", "Lightning Bolt", "lightning zap fast energy"),
        SeedAnimatedEmoji("1f308", "Rainbow Arc", "rainbow color pride sky"),
        SeedAnimatedEmoji("1f31f", "Glowing Star", "star bright shine gold"),
        SeedAnimatedEmoji("1f4a5", "Boom Collision", "boom explosion bang impact"),
        SeedAnimatedEmoji("1f4a8", "Dash Wind", "fast wind speed whoosh"),
        SeedAnimatedEmoji("1f50a", "Speaker Loud", "sound audio music volume"),
        SeedAnimatedEmoji("1f3b5", "Music Notes", "music song beat vibe"),
        SeedAnimatedEmoji("1f4f8", "Camera Flash", "camera photo flash snap"),
        SeedAnimatedEmoji("1f3ac", "Clapper Board", "movie film action cinema")
    )

    fun curatedSeedAnimatedItems(): List<StudioAssetItem> {
        return curatedNotoSeeds.map { seed ->
            StudioAssetItem(
                id = "noto_anim_${seed.codepoint}",
                title = seed.title,
                subtitle = seed.keywords,
                category = AssetCategory.ANIMATED,
                isOpenSource = true,
                isAnimated = true,
                trackType = TrackType.STICKER,
                widthPx = 512,
                heightPx = 512,
                supportsTint = false,
                licenseAttribution = "Google Noto Animated Emoji • CC BY 4.0",
                remotePreviewUrl = "https://fonts.gstatic.com/s/e/notoemoji/latest/${seed.codepoint}/512.gif",
                remoteMediaUrl = "https://fonts.gstatic.com/s/e/notoemoji/latest/${seed.codepoint}/512.gif"
            )
        }
    }

    suspend fun searchAnimatedStickers(
        context: Context,
        query: String,
        limit: Int = 48
    ): List<StudioAssetItem> = withContext(Dispatchers.IO) {
        val q = query.trim().lowercase()
        val seeds = curatedSeedAnimatedItems()
        val apiList = fetchOrLoadNotoCatalog(context)
        val combined = (seeds + apiList).distinctBy { it.id }
        val filtered = if (q.isBlank()) {
            combined
        } else {
            combined.filter { item ->
                item.title.lowercase().contains(q) ||
                    item.subtitle.lowercase().contains(q) ||
                    item.id.lowercase().contains(q)
            }
        }
        filtered.take(limit)
    }

    suspend fun searchWikimediaGifs(
        context: Context,
        query: String,
        limit: Int = 24
    ): List<StudioAssetItem> = withContext(Dispatchers.IO) {
        val effective = query.trim().ifBlank { "animation loop" }
        val cacheDir = File(context.filesDir, "kimo_assets_cache/wiki_gif_search").apply { mkdirs() }
        val key = effective.lowercase().replace(Regex("[^a-z0-9]+"), "_").take(36)
        val cacheFile = File(cacheDir, "$key.json")

        val searchExpr = "filetype:bitmap $effective gif"
        val encoded = URLEncoder.encode(searchExpr, "UTF-8")
        val url = "https://commons.wikimedia.org/w/api.php" +
            "?action=query&generator=search&gsrsearch=$encoded&gsrnamespace=6&gsrlimit=28" +
            "&prop=imageinfo&iiprop=url|mime|size|dimensions&iiurlwidth=260&format=json"

        val rawJson = httpGetString(url)?.also {
            runCatching { cacheFile.writeText(it) }
        } ?: cacheFile.takeIf { it.exists() && it.length() > 20L }?.let {
            runCatching { it.readText() }.getOrNull()
        } ?: return@withContext emptyList()

        parseWikimediaGifs(rawJson, limit)
    }

    suspend fun ensureLocalAnimatedFile(
        context: Context,
        item: StudioAssetItem
    ): File? = withContext(Dispatchers.IO) {
        val remoteUrl = item.remoteMediaUrl ?: item.remotePreviewUrl ?: return@withContext null
        val dir = File(context.filesDir, "kimo_assets_cache/animated_files").apply { mkdirs() }
        val safeId = item.id.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val ext = if (remoteUrl.contains(".webp", ignoreCase = true)) "webp" else "gif"
        val target = File(dir, "$safeId.$ext")
        if (target.exists() && target.length() > 512L) {
            return@withContext target
        }

        val temp = File(dir, "$safeId.$ext.tmp")
        val ok = runCatching {
            val req = Request.Builder()
                .url(remoteUrl)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "image/gif,image/webp,*/*")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                val body = resp.body ?: return@use false
                body.byteStream().use { input ->
                    FileOutputStream(temp).use { out ->
                        input.copyTo(out, bufferSize = 16 * 1024)
                    }
                }
                temp.length() > 512L
            }
        }.getOrDefault(false)

        if (ok) {
            if (target.exists()) target.delete()
            if (temp.renameTo(target)) target else temp
        } else {
            temp.delete()
            null
        }
    }

    private fun fetchOrLoadNotoCatalog(context: Context): List<StudioAssetItem> {
        val dir = File(context.filesDir, "kimo_assets_cache").apply { mkdirs() }
        val file = File(dir, "noto_animated_api.json")
        val raw = if (file.exists() && file.length() > 500L) {
            runCatching { file.readText() }.getOrNull()
        } else {
            httpGetString(NOTO_API_URL)?.also { body ->
                runCatching { file.writeText(body) }
            }
        } ?: return emptyList()

        return runCatching {
            val root = JSONObject(raw)
            val icons = root.optJSONArray("icons") ?: return@runCatching emptyList()
            val out = mutableListOf<StudioAssetItem>()
            for (i in 0 until icons.length()) {
                val obj = icons.optJSONObject(i) ?: continue
                val cp = obj.optString("codepoint").trim().takeIf { it.isNotBlank() } ?: continue
                val tagsArr = obj.optJSONArray("tags")
                val tagText = buildString {
                    if (tagsArr != null) {
                        for (t in 0 until tagsArr.length()) {
                            val clean = tagsArr.optString(t).trim().trim(':').replace('_', ' ')
                            if (clean.isNotBlank()) {
                                if (isNotEmpty()) append(' ')
                                append(clean)
                            }
                        }
                    }
                }
                val title = tagText.split(' ')
                    .firstOrNull { it.isNotBlank() }
                    ?.replaceFirstChar { it.uppercaseChar() }
                    ?: "Animated $cp"
                val gifUrl = "https://fonts.gstatic.com/s/e/notoemoji/latest/$cp/512.gif"
                out += StudioAssetItem(
                    id = "noto_anim_$cp",
                    title = title,
                    subtitle = tagText.ifBlank { "Animated Emoji" },
                    category = AssetCategory.ANIMATED,
                    isOpenSource = true,
                    isAnimated = true,
                    trackType = TrackType.STICKER,
                    widthPx = 512,
                    heightPx = 512,
                    supportsTint = false,
                    licenseAttribution = "Google Noto Animated Emoji • CC BY 4.0",
                    remotePreviewUrl = gifUrl,
                    remoteMediaUrl = gifUrl
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    private fun parseWikimediaGifs(rawJson: String, limit: Int): List<StudioAssetItem> {
        return runCatching {
            val pages = JSONObject(rawJson).optJSONObject("query")?.optJSONObject("pages")
                ?: return@runCatching emptyList()
            val out = mutableListOf<StudioAssetItem>()
            val keys = pages.keys()
            while (keys.hasNext() && out.size < limit) {
                val k = keys.next()
                val page = pages.optJSONObject(k) ?: continue
                val rawTitle = page.optString("title").removePrefix("File:")
                val ii = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
                val url = ii.optString("url").takeIf { it.startsWith("http") } ?: continue
                val mime = ii.optString("mime").lowercase()
                if (!mime.contains("gif")) continue
                val size = ii.optLong("size", 0L)
                if (size <= 0L || size > MAX_GIF_BYTES) continue
                val w = ii.optInt("width", 512).coerceIn(64, 1920)
                val h = ii.optInt("height", 512).coerceIn(64, 1920)
                val cleanTitle = rawTitle.substringBeforeLast('.')
                    .replace('_', ' ')
                    .trim()
                    .take(36)
                    .ifBlank { "Animated GIF" }
                out += StudioAssetItem(
                    id = "wmgif_${abs(rawTitle.hashCode())}",
                    title = cleanTitle,
                    subtitle = "Wikimedia GIF",
                    category = AssetCategory.GIFS,
                    isOpenSource = true,
                    isAnimated = true,
                    trackType = TrackType.STICKER,
                    widthPx = w,
                    heightPx = h,
                    supportsTint = false,
                    licenseAttribution = "Wikimedia Commons GIF • Open License",
                    remotePreviewUrl = url,
                    remoteMediaUrl = url
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    private fun httpGetString(urlString: String): String? {
        return runCatching {
            val req = Request.Builder()
                .url(urlString)
                .header("User-Agent", USER_AGENT)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string()?.takeIf { it.isNotBlank() } else null
            }
        }.getOrNull()
    }
}
