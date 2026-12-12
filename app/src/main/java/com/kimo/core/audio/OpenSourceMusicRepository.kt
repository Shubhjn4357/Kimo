package com.kimo.core.audio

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

enum class MusicSourceFilter(val label: String) {
    ALL("All"),
    OPENVERSE("Openverse"),
    ARCHIVE("Archive"),
    OFFLINE("Offline")
}

enum class MusicMoodFilter(val label: String, val searchQuery: String) {
    FEATURED("Featured", "cinematic upbeat background music"),
    CINEMATIC("Cinematic", "cinematic epic orchestral"),
    LOFI("Lo-Fi", "lofi chill beats"),
    UPBEAT("Trending", "electronic pop synth beat"),
    AMBIENT("Ambient", "ambient atmospheric calm"),
    ACOUSTIC("Acoustic", "acoustic guitar indie"),
    SFX("Sound FX", "sound effect transition whoosh")
}

data class StudioMusicTrack(
    val id: String,
    val title: String,
    val artist: String,
    val source: MusicSourceFilter,
    val categoryLabel: String,
    val durationMs: Long,
    val previewUrl: String?,
    val downloadUrl: String?,
    val localPath: String? = null,
    val licenseLabel: String = "CC0 / Royalty-Free",
    val accentColorHex: Long = 0xFF38BDF8,
    val waveformBars: List<Float> = emptyList(),
    val offlineItem: SoundLibraryItem? = null
)

/**
 * 100% Free, Zero-API-Key Open-Source Music Catalog combining:
 * 1. Openverse Audio API (https://api.openverse.org/v1/audio/) - Creative Commons audio with direct stream/download URLs.
 * 2. Internet Archive Search & Metadata API (https://archive.org/advancedsearch.php + /metadata/{id}) - Public domain & CC MP3s.
 * 3. Built-in Offline Procedural SoundLibraryCatalog - Guaranteed offline availability.
 */
class OpenSourceMusicRepository(private val appContext: Context) {

    private val userAgent = "Mozilla/5.0 (Linux; Android 14) KimoCreatorStudio/1.0"
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .callTimeout(18, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .build()
    }
    private val cacheDir: File by lazy {
        File(appContext.filesDir, "music_cache").apply { mkdirs() }
    }

    suspend fun searchCatalog(
        query: String,
        mood: MusicMoodFilter = MusicMoodFilter.FEATURED,
        source: MusicSourceFilter = MusicSourceFilter.ALL
    ): List<StudioMusicTrack> = withContext(Dispatchers.IO) {
        val effectiveQuery = query.trim().ifBlank { mood.searchQuery }
        val offlineTracks = buildOfflineTracks(query.trim(), mood)

        if (source == MusicSourceFilter.OFFLINE) {
            return@withContext offlineTracks
        }

        coroutineScope {
            val openverseDeferred = async {
                if (source == MusicSourceFilter.ALL || source == MusicSourceFilter.OPENVERSE) {
                    runCatching { fetchOpenverseTracks(effectiveQuery, mood.label) }.getOrDefault(emptyList())
                } else emptyList()
            }
            val archiveDeferred = async {
                if (source == MusicSourceFilter.ALL || source == MusicSourceFilter.ARCHIVE) {
                    runCatching { fetchInternetArchiveTracks(effectiveQuery, mood.label) }.getOrDefault(emptyList())
                } else emptyList()
            }

            val remoteOpenverse = openverseDeferred.await()
            val remoteArchive = archiveDeferred.await()

            val merged = buildList {
                // Interleave Openverse & Archive for rich variety, then append offline tracks
                val maxRemote = maxOf(remoteOpenverse.size, remoteArchive.size)
                for (i in 0 until maxRemote) {
                    remoteOpenverse.getOrNull(i)?.let { add(it) }
                    remoteArchive.getOrNull(i)?.let { add(it) }
                }
                if (source == MusicSourceFilter.ALL || (remoteOpenverse.isEmpty() && remoteArchive.isEmpty())) {
                    addAll(offlineTracks)
                }
            }
            merged.distinctBy { it.id }
        }
    }

    /**
     * Resolves a track to a playable local audio file (synthesizing offline tracks or downloading remote MP3/OGG into cache).
     */
    suspend fun ensureLocalFile(track: StudioMusicTrack): File? = withContext(Dispatchers.IO) {
        track.localPath?.let { existing ->
            val f = File(existing)
            if (f.exists() && f.length() > 1024L) return@withContext f
        }
        track.offlineItem?.let { item ->
            val ready = SoundLibraryCatalog.ensureSoundFileReady(appContext, item)
            return@withContext ready.localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        }
        val urlStr = track.downloadUrl ?: track.previewUrl ?: return@withContext null
        val safeName = track.id.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val ext = when {
            urlStr.contains(".ogg", ignoreCase = true) -> "ogg"
            urlStr.contains(".wav", ignoreCase = true) -> "wav"
            else -> "mp3"
        }
        val target = File(cacheDir, "$safeName.$ext")
        if (target.exists() && target.length() > 2048L) return@withContext target

        val temp = File(cacheDir, "$safeName.$ext.tmp")
        val ok = runCatching {
            val req = Request.Builder()
                .url(urlStr)
                .header("User-Agent", userAgent)
                .header("Accept", "audio/*,*/*")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                val body = resp.body ?: return@use false
                body.byteStream().use { input ->
                    FileOutputStream(temp).use { output ->
                        input.copyTo(output, bufferSize = 16 * 1024)
                    }
                }
                temp.length() > 1024L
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

    private fun buildOfflineTracks(query: String, mood: MusicMoodFilter): List<StudioMusicTrack> {
        val base = SoundLibraryCatalog.builtInSounds
        val filtered = base.filter { item ->
            val matchesQuery = query.isBlank() ||
                item.name.contains(query, ignoreCase = true) ||
                item.category.label.contains(query, ignoreCase = true)
            val matchesMood = when (mood) {
                MusicMoodFilter.FEATURED -> item.category.defaultTrackType == com.kimo.core.model.TrackType.MUSIC || item.category == SoundCategory.CINEMATIC
                MusicMoodFilter.CINEMATIC -> item.category == SoundCategory.CINEMATIC || item.category == SoundCategory.IMPACTS
                MusicMoodFilter.LOFI -> item.category == SoundCategory.MUSIC || item.category == SoundCategory.ATMOSPHERE
                MusicMoodFilter.UPBEAT -> item.category == SoundCategory.MUSIC || item.category == SoundCategory.TRANSITIONS
                MusicMoodFilter.AMBIENT -> item.category == SoundCategory.AMBIENT || item.category == SoundCategory.NATURE || item.category == SoundCategory.ATMOSPHERE
                MusicMoodFilter.ACOUSTIC -> item.category == SoundCategory.MUSIC || item.category == SoundCategory.NATURE
                MusicMoodFilter.SFX -> item.category.defaultTrackType == com.kimo.core.model.TrackType.SFX
            }
            matchesQuery && matchesMood
        }.ifEmpty { base.take(8) }

        return filtered.map { item ->
            StudioMusicTrack(
                id = "offline_${item.id}",
                title = item.name,
                artist = "Kimo Studio Original",
                source = MusicSourceFilter.OFFLINE,
                categoryLabel = item.category.label,
                durationMs = item.durationMs.coerceAtLeast(1_000L),
                previewUrl = null,
                downloadUrl = null,
                localPath = item.localPath,
                licenseLabel = "CC0 Royalty-Free",
                accentColorHex = paletteAccentForKey(item.id),
                waveformBars = item.waveformBars.ifEmpty { deterministicWaveform(item.id) },
                offlineItem = item
            )
        }
    }

    private fun fetchOpenverseTracks(query: String, categoryLabel: String): List<StudioMusicTrack> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        // Try standard Openverse search first (without overly restrictive license_type that can yield 0/401)
        val body = httpGetJson("https://api.openverse.org/v1/audio/?q=$encoded&page_size=14")
            ?: httpGetJson("https://api.openverse.org/v1/audio/?q=${URLEncoder.encode(query.split(" ").firstOrNull() ?: "music", "UTF-8")}&page_size=12")
            ?: return emptyList()
        val root = JSONObject(body)
        val results = root.optJSONArray("results") ?: return emptyList()
        val list = mutableListOf<StudioMusicTrack>()
        for (i in 0 until results.length()) {
            val obj = results.optJSONObject(i) ?: continue
            val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
            val audioUrl = obj.optString("url").takeIf { it.startsWith("http") } ?: continue
            val title = obj.optString("title").trim().ifBlank { "Openverse Track" }.take(60)
            val creator = obj.optString("creator").trim().ifBlank { obj.optString("source").ifBlank { "Openverse CC" } }
            val durationMs = obj.optLong("duration", 0L).let { raw ->
                when {
                    raw <= 0L -> 45_000L
                    raw < 1_000L -> raw * 1_000L // seconds -> ms guard
                    else -> raw
                }
            }
            val license = obj.optString("license").uppercase().ifBlank { "CC" }
            val licenseVer = obj.optString("license_version")
            list += StudioMusicTrack(
                id = "ov_$id",
                title = title,
                artist = creator,
                source = MusicSourceFilter.OPENVERSE,
                categoryLabel = categoryLabel,
                durationMs = durationMs,
                previewUrl = audioUrl,
                downloadUrl = audioUrl,
                licenseLabel = "CC $license $licenseVer".trim(),
                accentColorHex = paletteAccentForKey(id),
                waveformBars = deterministicWaveform(id)
            )
        }
        return list
    }

    private suspend fun fetchInternetArchiveTracks(query: String, categoryLabel: String): List<StudioMusicTrack> = coroutineScope {
        val cleanQ = query.replace("\"", "").trim().ifBlank { "music" }
        val lucene = "($cleanQ) AND mediatype:(audio) AND (collection:(opensource_audio) OR collection:(netlabels))"
        val encodedQ = URLEncoder.encode(lucene, "UTF-8")
        val searchUrl = "https://archive.org/advancedsearch.php?q=$encodedQ&fl[]=identifier&fl[]=title&fl[]=creator&rows=6&page=1&output=json"
        val body = httpGetJson(searchUrl) ?: return@coroutineScope emptyList()
        val docs = JSONObject(body).optJSONObject("response")?.optJSONArray("docs") ?: return@coroutineScope emptyList()

        val candidates = (0 until minOf(docs.length(), 4)).mapNotNull { i ->
            val doc = docs.optJSONObject(i) ?: return@mapNotNull null
            val identifier = doc.optString("identifier").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Triple(
                identifier,
                doc.optString("title").trim().ifBlank { identifier }.take(60),
                doc.optString("creator").trim().ifBlank { "Internet Archive" }.take(40)
            )
        }

        candidates.map { (identifier, itemTitle, creator) ->
            async(Dispatchers.IO) {
                val metaBody = httpGetJson("https://archive.org/metadata/$identifier/files") ?: return@async null
                val files = JSONObject(metaBody).optJSONArray("result") ?: return@async null
                var mp3Name: String? = null
                var durationSec = 60.0
                for (fIdx in 0 until files.length()) {
                    val fObj = files.optJSONObject(fIdx) ?: continue
                    val name = fObj.optString("name")
                    if (name.endsWith(".mp3", ignoreCase = true) && !name.contains("_64kb", ignoreCase = true)) {
                        mp3Name = name
                        durationSec = fObj.optString("length").toDoubleOrNull() ?: 60.0
                        break
                    }
                }
                if (mp3Name == null) {
                    for (fIdx in 0 until files.length()) {
                        val fObj = files.optJSONObject(fIdx) ?: continue
                        val name = fObj.optString("name")
                        if (name.endsWith(".mp3", ignoreCase = true) || name.endsWith(".ogg", ignoreCase = true)) {
                            mp3Name = name
                            durationSec = fObj.optString("length").toDoubleOrNull() ?: 60.0
                            break
                        }
                    }
                }
                mp3Name?.let { fileName ->
                    val encodedFile = URLEncoder.encode(fileName, "UTF-8").replace("+", "%20")
                    val directUrl = "https://archive.org/download/$identifier/$encodedFile"
                    StudioMusicTrack(
                        id = "ia_${identifier}_${abs(fileName.hashCode())}",
                        title = itemTitle,
                        artist = creator,
                        source = MusicSourceFilter.ARCHIVE,
                        categoryLabel = categoryLabel,
                        durationMs = (durationSec * 1000.0).toLong().coerceIn(5_000L, 600_000L),
                        previewUrl = directUrl,
                        downloadUrl = directUrl,
                        licenseLabel = "Archive Open Audio",
                        accentColorHex = paletteAccentForKey(identifier),
                        waveformBars = deterministicWaveform(identifier)
                    )
                }
            }
        }.awaitAll().filterNotNull()
    }

    private fun httpGetJson(urlString: String): String? {
        return runCatching {
            val req = Request.Builder()
                .url(urlString)
                .header("User-Agent", userAgent)
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string()?.takeIf { it.isNotBlank() } else null
            }
        }.getOrNull()
    }

    private fun paletteAccentForKey(key: String): Long {
        val swatches = listOf(0xFF38BDF8, 0xFFA855F7, 0xFF10B981, 0xFFF59E0B, 0xFFEC4899, 0xFF6366F1)
        return swatches[abs(key.hashCode()) % swatches.size]
    }

    private fun deterministicWaveform(seedKey: String, count: Int = 18): List<Float> {
        var h = seedKey.hashCode().toLong()
        return List(count) { idx ->
            h = h * 6364136223846793005L + 1442695040888963407L + idx
            val norm = ((abs(h) % 75L) + 20L) / 100f
            norm.coerceIn(0.18f, 0.96f)
        }
    }
}
