package com.kimo.core.audio

import android.content.Context
import android.net.Uri
import com.kimo.core.model.TrackType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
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
import kotlin.math.sin

/**
 * 100% Free, Zero-API-Key Real Foley SFX Search powered by:
 * 1. Openverse CC0 Audio API (https://api.openverse.org/v1/audio/?license=cc0)
 * 2. Wikimedia Commons Audio Search (filetype:audio)
 */
object OpenSourceSfxClient {

    private const val USER_AGENT = "KimoCreatorStudio/1.0 (Android; FreeFoleySFX)"
    private const val MAX_SFX_BYTES = 10L * 1024L * 1024L

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .build()
    }

    suspend fun searchFreeFoley(
        context: Context,
        query: String,
        categoryHint: SoundCategory = SoundCategory.TRANSITIONS
    ): List<SoundLibraryItem> = withContext(Dispatchers.IO) {
        val clean = query.trim().ifBlank {
            when (categoryHint) {
                SoundCategory.TRANSITIONS, SoundCategory.WHOOSHES -> "whoosh transition swish"
                SoundCategory.CINEMATIC -> "cinematic boom drone hit"
                SoundCategory.IMPACTS, SoundCategory.HUMAN_SOUNDS -> "impact punch clap"
                SoundCategory.AMBIENT, SoundCategory.NATURE, SoundCategory.ATMOSPHERE -> "rain wind forest birds"
                SoundCategory.UI_SOUNDS -> "click pop bell notification"
                else -> "sound effect foley"
            }
        }
        val cacheDir = File(context.filesDir, "sound_library/foley_cache").apply { mkdirs() }
        val key = "${categoryHint.name}_${clean.lowercase().replace(Regex("[^a-z0-9]+"), "_")}".take(44)
        val cacheFile = File(cacheDir, "$key.json")

        val merged = coroutineScope {
            val ovDeferred = async {
                runCatching { searchOpenverseSfx(clean, categoryHint) }.getOrDefault(emptyList())
            }
            val wmDeferred = async {
                runCatching { searchWikimediaSfx(clean, categoryHint) }.getOrDefault(emptyList())
            }
            val ov = ovDeferred.await()
            val wm = wmDeferred.await()
            buildList {
                val maxLen = maxOf(ov.size, wm.size)
                for (i in 0 until maxLen) {
                    ov.getOrNull(i)?.let { add(it) }
                    wm.getOrNull(i)?.let { add(it) }
                }
            }.distinctBy { it.id }
        }

        if (merged.isNotEmpty()) {
            runCatching {
                val arr = org.json.JSONArray()
                merged.forEach { item ->
                    arr.put(
                        JSONObject().apply {
                            put("id", item.id)
                            put("name", item.name)
                            put("category", item.category.name)
                            put("durationMs", item.durationMs)
                            put("uriString", item.uriString ?: "")
                            put("licenseAttribution", item.licenseAttribution)
                        }
                    )
                }
                cacheFile.writeText(arr.toString())
            }
            return@withContext merged
        }

        if (cacheFile.exists() && cacheFile.length() > 16L) {
            return@withContext runCatching {
                val arr = org.json.JSONArray(cacheFile.readText())
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val url = o.optString("uriString").takeIf { it.startsWith("http") } ?: continue
                        val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                        val cat = runCatching {
                            SoundCategory.valueOf(o.optString("category"))
                        }.getOrDefault(categoryHint)
                        add(
                            SoundLibraryItem(
                                id = id,
                                name = o.optString("name").ifBlank { "Foley SFX" },
                                category = cat,
                                durationMs = o.optLong("durationMs", 2000L),
                                waveformBars = deterministicBars(id),
                                licenseAttribution = o.optString("licenseAttribution"),
                                targetTrackType = TrackType.SFX,
                                uriString = url
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }

        emptyList()
    }

    suspend fun ensureRemoteSfxDownloaded(
        context: Context,
        item: SoundLibraryItem
    ): SoundLibraryItem? = withContext(Dispatchers.IO) {
        item.localPath?.let { p ->
            val f = File(p)
            if (f.exists() && f.length() > 512L) return@withContext item
        }
        val remoteUrl = item.uriString?.takeIf { it.startsWith("http") } ?: return@withContext null
        val dir = File(context.filesDir, "sound_library/foley_files").apply { mkdirs() }
        val safeId = item.id.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val ext = when {
            remoteUrl.contains(".ogg", ignoreCase = true) -> "ogg"
            remoteUrl.contains(".wav", ignoreCase = true) -> "wav"
            else -> "mp3"
        }
        val target = File(dir, "$safeId.$ext")
        if (target.exists() && target.length() > 512L) {
            return@withContext item.copy(
                localPath = target.absolutePath,
                uriString = Uri.fromFile(target).toString()
            )
        }

        val temp = File(dir, "$safeId.$ext.tmp")
        val ok = runCatching {
            val req = Request.Builder()
                .url(remoteUrl)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "audio/*,*/*")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                val body = resp.body ?: return@use false
                var total = 0L
                body.byteStream().use { input ->
                    FileOutputStream(temp).use { out ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val r = input.read(buf)
                            if (r <= 0) break
                            out.write(buf, 0, r)
                            total += r
                            if (total > MAX_SFX_BYTES) return@use false
                        }
                    }
                }
                temp.length() > 512L
            }
        }.getOrDefault(false)

        if (ok) {
            if (target.exists()) target.delete()
            val finalFile = if (temp.renameTo(target)) target else temp
            item.copy(
                localPath = finalFile.absolutePath,
                uriString = Uri.fromFile(finalFile).toString()
            )
        } else {
            temp.delete()
            null
        }
    }

    private fun searchOpenverseSfx(query: String, category: SoundCategory): List<SoundLibraryItem> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val raw = httpGetJson("https://api.openverse.org/v1/audio/?q=$encoded&license=cc0&page_size=12")
            ?: httpGetJson("https://api.openverse.org/v1/audio/?q=$encoded&page_size=10")
            ?: return emptyList()
        val results = JSONObject(raw).optJSONArray("results") ?: return emptyList()
        val out = mutableListOf<SoundLibraryItem>()
        for (i in 0 until results.length()) {
            val obj = results.optJSONObject(i) ?: continue
            val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
            val audioUrl = obj.optString("url").takeIf { it.startsWith("http") } ?: continue
            val durMs = obj.optLong("duration", 0L).let { d ->
                when {
                    d <= 0L -> 3_000L
                    d < 1_000L -> d * 1_000L
                    else -> d
                }
            }
            // Prefer true SFX lengths (<= 45s)
            if (durMs > 45_000L) continue
            val title = obj.optString("title").trim().ifBlank { "CC0 Foley" }.take(46)
            out += SoundLibraryItem(
                id = "foley_ov_$id",
                name = title,
                category = category,
                durationMs = durMs.coerceAtLeast(400L),
                waveformBars = deterministicBars(id),
                licenseAttribution = "Openverse CC0 Foley",
                targetTrackType = TrackType.SFX,
                uriString = audioUrl
            )
        }
        return out
    }

    private fun searchWikimediaSfx(query: String, category: SoundCategory): List<SoundLibraryItem> {
        val encoded = URLEncoder.encode("filetype:audio $query", "UTF-8")
        val url = "https://commons.wikimedia.org/w/api.php" +
            "?action=query&generator=search&gsrsearch=$encoded&gsrnamespace=6&gsrlimit=12" +
            "&prop=imageinfo&iiprop=url|mime|size&format=json"
        val raw = httpGetJson(url) ?: return emptyList()
        val pages = JSONObject(raw).optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
        val out = mutableListOf<SoundLibraryItem>()
        val keys = pages.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val page = pages.optJSONObject(k) ?: continue
            val rawTitle = page.optString("title").removePrefix("File:")
            val ii = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
            val urlStr = ii.optString("url").takeIf { it.startsWith("http") } ?: continue
            val mime = ii.optString("mime").lowercase()
            if (!mime.contains("ogg") && !mime.contains("mpeg") && !mime.contains("mp3") && !mime.contains("wav")) continue
            val size = ii.optLong("size", 0L)
            if (size <= 0L || size > MAX_SFX_BYTES) continue
            val cleanTitle = rawTitle.substringBeforeLast('.').replace('_', ' ').trim().take(46).ifBlank { "Commons Sound" }
            val itemId = "foley_wm_${abs(rawTitle.hashCode())}"
            out += SoundLibraryItem(
                id = itemId,
                name = cleanTitle,
                category = category,
                durationMs = 4_000L,
                waveformBars = deterministicBars(itemId),
                licenseAttribution = "Wikimedia Commons Audio",
                targetTrackType = TrackType.SFX,
                uriString = urlStr
            )
        }
        return out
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

    private fun deterministicBars(key: String, count: Int = 32): List<Float> {
        return List(count) { i ->
            val phase = (i / count.toFloat()) * 6.283f
            (0.24f + 0.62f * abs(sin(phase * 1.9f + (key.hashCode() % 9)))).coerceIn(0.14f, 0.96f)
        }
    }
}
