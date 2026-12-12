package com.kimo.core.media

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.abs

enum class StockBrollTopic(val label: String, val searchQuery: String) {
    FEATURED("Featured", "nature sunset city drone"),
    NATURE("Nature", "forest waterfall mountain"),
    CITY("City", "city traffic night street"),
    OCEAN("Ocean", "ocean waves beach"),
    TECH("Tech", "technology neon digital"),
    ABSTRACT("Abstract", "abstract light particle")
}

data class StockBrollItem(
    val id: String,
    val title: String,
    val sourceLabel: String,
    val licenseLabel: String,
    val videoUrl: String,
    val thumbnailUrl: String?,
    val width: Int = 1280,
    val height: Int = 720,
    val durationSec: Int = 10,
    val fileSizeBytes: Long = 0L
)

/**
 * 100% Free, Zero-API-Key Stock B-Roll Video Client powered by:
 * 1. Wikimedia Commons Video API (https://commons.wikimedia.org/w/api.php) — Public domain & CC WebM/MP4 clips.
 * 2. Internet Archive Movies API (https://archive.org/advancedsearch.php + /metadata) — Public domain HD MP4 footage.
 */
object OpenSourceStockVideoClient {

    private const val USER_AGENT = "KimoCreatorStudio/1.0 (Android; FreeStockBroll)"
    private const val MAX_DOWNLOAD_BYTES = 75L * 1024L * 1024L

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .build()
    }

    suspend fun searchStockVideos(
        context: Context,
        query: String,
        topic: StockBrollTopic = StockBrollTopic.FEATURED
    ): List<StockBrollItem> = withContext(Dispatchers.IO) {
        val effectiveQuery = query.trim().ifBlank { topic.searchQuery }
        val cacheDir = File(context.filesDir, "kimo_stock_broll/search_cache").apply { mkdirs() }
        val cacheKey = effectiveQuery.lowercase().replace(Regex("[^a-z0-9]+"), "_").take(40)
        val cacheFile = File(cacheDir, "$cacheKey.json")

        val items = coroutineScope {
            val wikiDeferred = async {
                runCatching { searchWikimediaVideos(effectiveQuery) }.getOrDefault(emptyList())
            }
            val archiveDeferred = async {
                runCatching { searchArchiveMovies(effectiveQuery) }.getOrDefault(emptyList())
            }
            val wiki = wikiDeferred.await()
            val archive = archiveDeferred.await()

            val merged = mutableListOf<StockBrollItem>()
            val maxLen = maxOf(wiki.size, archive.size)
            for (i in 0 until maxLen) {
                archive.getOrNull(i)?.let { merged += it }
                wiki.getOrNull(i)?.let { merged += it }
            }
            merged.distinctBy { it.id }
        }

        if (items.isNotEmpty()) {
            runCatching {
                val arr = org.json.JSONArray()
                items.forEach { item ->
                    arr.put(
                        JSONObject().apply {
                            put("id", item.id)
                            put("title", item.title)
                            put("sourceLabel", item.sourceLabel)
                            put("licenseLabel", item.licenseLabel)
                            put("videoUrl", item.videoUrl)
                            put("thumbnailUrl", item.thumbnailUrl ?: "")
                            put("width", item.width)
                            put("height", item.height)
                            put("durationSec", item.durationSec)
                            put("fileSizeBytes", item.fileSizeBytes)
                        }
                    )
                }
                cacheFile.writeText(arr.toString())
            }
            return@withContext items
        }

        // Offline / cached fallback if present
        if (cacheFile.exists() && cacheFile.length() > 10L) {
            return@withContext runCatching {
                val arr = org.json.JSONArray(cacheFile.readText())
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val url = o.optString("videoUrl").takeIf { it.startsWith("http") } ?: continue
                        add(
                            StockBrollItem(
                                id = o.optString("id"),
                                title = o.optString("title"),
                                sourceLabel = o.optString("sourceLabel"),
                                licenseLabel = o.optString("licenseLabel"),
                                videoUrl = url,
                                thumbnailUrl = o.optString("thumbnailUrl").takeIf { it.startsWith("http") },
                                width = o.optInt("width", 1280),
                                height = o.optInt("height", 720),
                                durationSec = o.optInt("durationSec", 10),
                                fileSizeBytes = o.optLong("fileSizeBytes", 0L)
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }

        emptyList()
    }

    fun isCachedLocally(context: Context, item: StockBrollItem): File? {
        val dir = File(context.filesDir, "kimo_stock_broll/clips")
        if (!dir.exists()) return null
        val safe = item.id.replace(Regex("[^A-Za-z0-9_-]"), "_")
        return listOf("mp4", "webm").firstNotNullOfOrNull { ext ->
            File(dir, "$safe.$ext").takeIf { it.exists() && it.length() > 4096L }
        }
    }

    suspend fun downloadStockVideo(
        context: Context,
        item: StockBrollItem,
        onProgress: (Float) -> Unit = {}
    ): File? = withContext(Dispatchers.IO) {
        isCachedLocally(context, item)?.let {
            onProgress(1f)
            return@withContext it
        }
        val dir = File(context.filesDir, "kimo_stock_broll/clips").apply { mkdirs() }
        val safe = item.id.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val ext = if (item.videoUrl.contains(".webm", ignoreCase = true)) "webm" else "mp4"
        val target = File(dir, "$safe.$ext")
        val temp = File(dir, "$safe.$ext.part")

        val ok = runCatching {
            val req = Request.Builder()
                .url(item.videoUrl)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "video/*,*/*")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                val body = resp.body ?: return@use false
                val totalLen = body.contentLength()
                var downloaded = 0L
                body.byteStream().use { input ->
                    FileOutputStream(temp).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalLen > 0L) {
                                onProgress((downloaded.toFloat() / totalLen.toFloat()).coerceIn(0f, 0.99f))
                            }
                            if (downloaded > MAX_DOWNLOAD_BYTES) {
                                return@use false
                            }
                        }
                    }
                }
                temp.length() > 4096L
            }
        }.getOrDefault(false)

        if (ok) {
            if (target.exists()) target.delete()
            val finalFile = if (temp.renameTo(target)) target else temp
            onProgress(1f)
            finalFile
        } else {
            temp.delete()
            null
        }
    }

    private fun searchWikimediaVideos(query: String): List<StockBrollItem> {
        val clean = query.replace("\"", "").trim().ifBlank { "nature" }
        val searchExpr = "filetype:video $clean"
        val encoded = URLEncoder.encode(searchExpr, "UTF-8")
        val url = "https://commons.wikimedia.org/w/api.php" +
            "?action=query&generator=search&gsrsearch=$encoded&gsrnamespace=6&gsrlimit=16" +
            "&prop=imageinfo&iiprop=url|mime|size|dimensions&iiurlwidth=400&format=json"
        val raw = httpGetJson(url) ?: return emptyList()
        val pages = JSONObject(raw).optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
        val out = mutableListOf<StockBrollItem>()
        val keys = pages.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val page = pages.optJSONObject(k) ?: continue
            val rawTitle = page.optString("title").removePrefix("File:")
            val ii = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
            val videoUrl = ii.optString("url").takeIf { it.startsWith("http") } ?: continue
            val mime = ii.optString("mime").lowercase()
            if (!mime.contains("webm") && !mime.contains("mp4")) continue
            val size = ii.optLong("size", 0L)
            if (size > MAX_DOWNLOAD_BYTES) continue
            val w = ii.optInt("width", 1280).coerceAtLeast(320)
            val h = ii.optInt("height", 720).coerceAtLeast(240)
            val thumb = ii.optString("thumburl").takeIf { it.startsWith("http") }
            val cleanTitle = rawTitle.substringBeforeLast('.')
                .replace('_', ' ')
                .trim()
                .take(46)
                .ifBlank { "Wikimedia Clip" }
            out += StockBrollItem(
                id = "wm_${abs(rawTitle.hashCode())}",
                title = cleanTitle,
                sourceLabel = "Wikimedia Commons",
                licenseLabel = "Free Commons License",
                videoUrl = videoUrl,
                thumbnailUrl = thumb,
                width = w,
                height = h,
                durationSec = 12,
                fileSizeBytes = size
            )
        }
        return out
    }

    private suspend fun searchArchiveMovies(query: String): List<StockBrollItem> = coroutineScope {
        val clean = query.replace("\"", "").trim().ifBlank { "nature" }
        val lucene = "($clean) AND mediatype:(movies) AND format:(MPEG4)"
        val encoded = URLEncoder.encode(lucene, "UTF-8")
        val url = "https://archive.org/advancedsearch.php?q=$encoded" +
            "&fl[]=identifier&fl[]=title&sort[]=downloads+desc&rows=8&page=1&output=json"
        val raw = httpGetJson(url) ?: return@coroutineScope emptyList()
        val docs = JSONObject(raw).optJSONObject("response")?.optJSONArray("docs") ?: return@coroutineScope emptyList()
        val ids = (0 until minOf(docs.length(), 6)).mapNotNull { idx ->
            val d = docs.optJSONObject(idx) ?: return@mapNotNull null
            val id = d.optString("identifier").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val title = d.optString("title").trim().ifBlank { id }.take(46)
            id to title
        }

        ids.map { (identifier, title) ->
            async(Dispatchers.IO) {
                val metaRaw = httpGetJson("https://archive.org/metadata/$identifier/files") ?: return@async null
                val files = JSONObject(metaRaw).optJSONArray("result") ?: return@async null
                var bestName: String? = null
                var bestSize = Long.MAX_VALUE
                var bestLenSec = 15
                var bestW = 1280
                var bestH = 720
                for (i in 0 until files.length()) {
                    val f = files.optJSONObject(i) ?: continue
                    val name = f.optString("name")
                    if (!name.endsWith(".mp4", ignoreCase = true)) continue
                    val size = f.optString("size").toLongOrNull() ?: 0L
                    if (size in 8192L..MAX_DOWNLOAD_BYTES) {
                        // Prefer reasonable lightweight B-roll MP4 (~2MB..35MB)
                        val scoreSize = if (name.contains("512kb", ignoreCase = true)) size / 2 else size
                        if (bestName == null || scoreSize < bestSize) {
                            bestName = name
                            bestSize = size
                            bestLenSec = (f.optString("length").toDoubleOrNull() ?: 15.0).toInt().coerceIn(2, 600)
                            bestW = f.optString("width").toIntOrNull()?.coerceAtLeast(320) ?: 1280
                            bestH = f.optString("height").toIntOrNull()?.coerceAtLeast(240) ?: 720
                        }
                    }
                }
                bestName?.let { fileName ->
                    val encodedFile = URLEncoder.encode(fileName, "UTF-8").replace("+", "%20")
                    StockBrollItem(
                        id = "ia_${identifier}_${abs(fileName.hashCode())}",
                        title = title,
                        sourceLabel = "Internet Archive",
                        licenseLabel = "Public Domain / Open",
                        videoUrl = "https://archive.org/download/$identifier/$encodedFile",
                        thumbnailUrl = "https://archive.org/services/img/$identifier",
                        width = bestW,
                        height = bestH,
                        durationSec = bestLenSec,
                        fileSizeBytes = if (bestSize == Long.MAX_VALUE) 0L else bestSize
                    )
                }
            }
        }.awaitAll().filterNotNull()
    }

    private fun httpGetJson(urlString: String): String? {
        return runCatching {
            val req = Request.Builder()
                .url(urlString)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string()?.takeIf { it.isNotBlank() } else null
            }
        }.getOrNull()
    }
}
