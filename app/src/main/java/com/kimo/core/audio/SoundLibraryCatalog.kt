package com.kimo.core.audio

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.TrackType
import com.kimo.core.timeline.TimelineEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

@Serializable
enum class SoundCategory(val label: String, val defaultTrackType: TrackType) {
    MUSIC("Music", TrackType.MUSIC),
    CINEMATIC("Cinematic", TrackType.SFX),
    AMBIENT("Ambient", TrackType.MUSIC),
    TRANSITIONS("Transitions", TrackType.SFX),
    IMPACTS("Impacts", TrackType.SFX),
    WHOOSHES("Whooshes", TrackType.SFX),
    UI_SOUNDS("UI Sounds", TrackType.SFX),
    NATURE("Nature", TrackType.MUSIC),
    HUMAN_SOUNDS("Human", TrackType.SFX),
    ATMOSPHERE("Atmosphere", TrackType.MUSIC)
}

enum class SoundSortMode(val label: String) {
    FEATURED("Featured"),
    DURATION_ASC("Shortest"),
    DURATION_DESC("Longest"),
    NAME("A–Z")
}

@Serializable
data class SoundLibraryItem(
    val id: String,
    val name: String,
    val category: SoundCategory,
    val durationMs: Long,
    val waveformBars: List<Float>,
    val licenseAttribution: String = "Kimo Offline Synth • CC0 1.0 Public Domain",
    val targetTrackType: TrackType = category.defaultTrackType,
    val localPath: String? = null,
    val uriString: String? = null,
    val isUserImported: Boolean = false,
    val synthPresetKey: String = id,
    val defaultFadeInUs: Long = 0L,
    val defaultFadeOutUs: Long = 0L
)

data class SoundAudioMeta(
    val bpm: Int? = null,
    val musicalKey: String? = null,
    val moodTag: String,
    val energyLabel: String
) {
    fun formatCompact(): String = buildList {
        if (bpm != null) add("${bpm} BPM")
        if (!musicalKey.isNullOrBlank()) add(musicalKey)
        add(moodTag)
    }.joinToString(" • ")
}

@Serializable
data class SoundLibraryPrefsSnapshot(
    val favoriteIds: Set<String> = emptySet(),
    val recentIds: List<String> = emptyList(),
    val userImportedItems: List<SoundLibraryItem> = emptyList()
)

/**
 * Offline Sound & SFX Library with documented CC0 1.0 procedural PCM WAV synthesis,
 * persisted favorites/recents, and local audio Document Picker import.
 */
object SoundLibraryCatalog {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private const val SAMPLE_RATE_HZ = 44_100

    val builtInSounds: List<SoundLibraryItem> by lazy {
        listOf(
            builtIn("snd_cine_timer", "Timer Speeding Up", SoundCategory.CINEMATIC, 4200L),
            builtIn("snd_com_dizzy", "Dizzy (Cartoon)", SoundCategory.UI_SOUNDS, 1800L),
            builtIn("snd_act_pageflip", "Page Flip", SoundCategory.TRANSITIONS, 900L),
            builtIn("snd_nat_crickets", "Night Crickets", SoundCategory.NATURE, 3200L),
            builtIn("snd_game_jump", "Jump (8-bit)", SoundCategory.UI_SOUNDS, 700L),
            builtIn("snd_cine_sub", "Cinematic Sub Braam", SoundCategory.CINEMATIC, 3200L),
            builtIn("snd_cine_tension", "Tension Drone Swell", SoundCategory.CINEMATIC, 4500L),
            builtIn("snd_trans_riser", "Upward Tension Riser", SoundCategory.TRANSITIONS, 2200L),
            builtIn("snd_trans_reverse", "Reverse Chime Sweep", SoundCategory.TRANSITIONS, 1600L),
            builtIn("snd_imp_boom", "Deep Studio Thud", SoundCategory.IMPACTS, 1400L),
            builtIn("snd_imp_metal", "Anvil Metal Hit", SoundCategory.IMPACTS, 1800L),
            builtIn("snd_whoosh_air", "Fast Air Whoosh", SoundCategory.WHOOSHES, 900L),
            builtIn("snd_whoosh_swipe", "Crisp Whip Pan", SoundCategory.WHOOSHES, 650L),
            builtIn("snd_ui_pop", "Soft Bubble Pop", SoundCategory.UI_SOUNDS, 320L),
            builtIn("snd_ui_chime", "Notification Ding", SoundCategory.UI_SOUNDS, 850L),
            builtIn("snd_ui_shutter", "Camera Click", SoundCategory.UI_SOUNDS, 280L),
            builtIn("snd_nat_rain", "Gentle Rain Shower", SoundCategory.NATURE, 6000L),
            builtIn("snd_nat_wind", "Mountain Breeze", SoundCategory.NATURE, 5500L),
            builtIn("snd_hum_heartbeat", "Heartbeat Double Pulse", SoundCategory.HUMAN_SOUNDS, 2400L),
            builtIn("snd_hum_clap", "Crowd Clap Burst", SoundCategory.HUMAN_SOUNDS, 1500L),
            builtIn("snd_atm_vinyl", "Warm Vinyl Crackle", SoundCategory.ATMOSPHERE, 6500L),
            builtIn("snd_atm_neon", "Night City Hum", SoundCategory.ATMOSPHERE, 5000L),
            builtIn("snd_amb_pad", "Velvet Horizon Pad", SoundCategory.AMBIENT, 7000L),
            builtIn("snd_amb_glass", "Glass Shimmer Bed", SoundCategory.AMBIENT, 6000L),
            builtIn("snd_music_lofi", "Warm Lofi Chords", SoundCategory.MUSIC, 32000L),
            builtIn("snd_music_pulse", "Creator Tech Groove", SoundCategory.MUSIC, 32000L),
            builtIn("snd_music_sunrise", "Sunrise Warm Loop", SoundCategory.MUSIC, 32000L),
            builtIn("snd_music_cinema_bed", "Midnight Cinema Bed", SoundCategory.MUSIC, 32000L),
            builtIn("snd_music_editorial_pulse", "Editorial Dark Pulse", SoundCategory.MUSIC, 32000L),
            builtIn("snd_music_acoustic_focus", "Acoustic Doc Focus", SoundCategory.MUSIC, 32000L),
            builtIn("snd_barsol_whoosh_whip", "Barsol Whip Whoosh", SoundCategory.WHOOSHES, 520L),
            builtIn("snd_barsol_sub_slam", "Barsol Sub Slam", SoundCategory.IMPACTS, 720L),
            builtIn("snd_barsol_film_burn", "Barsol Film Burn", SoundCategory.TRANSITIONS, 780L),
            builtIn("snd_barsol_card_fan", "Barsol Card Fan", SoundCategory.UI_SOUNDS, 640L),
            builtIn("snd_barsol_fire_crackle", "Barsol Ember Burn", SoundCategory.CINEMATIC, 900L),
            builtIn("snd_barsol_glitch_snap", "Barsol Glitch Snap", SoundCategory.UI_SOUNDS, 420L)
        )
    }

    val audioMetadataById: Map<String, SoundAudioMeta> = mapOf(
        "snd_music_lofi" to SoundAudioMeta(bpm = 78, musicalKey = "A min", moodTag = "Chill", energyLabel = "Low"),
        "snd_music_pulse" to SoundAudioMeta(bpm = 120, musicalKey = "A min", moodTag = "Tech", energyLabel = "High"),
        "snd_music_sunrise" to SoundAudioMeta(bpm = 92, musicalKey = "C maj", moodTag = "Uplifting", energyLabel = "Medium"),
        "snd_music_cinema_bed" to SoundAudioMeta(bpm = 72, musicalKey = "D min", moodTag = "Cinematic", energyLabel = "Low"),
        "snd_music_editorial_pulse" to SoundAudioMeta(bpm = 110, musicalKey = "F min", moodTag = "Editorial", energyLabel = "Medium"),
        "snd_music_acoustic_focus" to SoundAudioMeta(bpm = 84, musicalKey = "G maj", moodTag = "Documentary", energyLabel = "Low"),
        "snd_cine_timer" to SoundAudioMeta(moodTag = "Suspense", energyLabel = "High"),
        "snd_cine_sub" to SoundAudioMeta(moodTag = "Trailer Hit", energyLabel = "High"),
        "snd_cine_tension" to SoundAudioMeta(moodTag = "Build-Up", energyLabel = "Medium"),
        "snd_trans_riser" to SoundAudioMeta(moodTag = "Cut Build", energyLabel = "High"),
        "snd_trans_reverse" to SoundAudioMeta(moodTag = "Reveal", energyLabel = "Medium"),
        "snd_imp_boom" to SoundAudioMeta(moodTag = "Punch", energyLabel = "High"),
        "snd_imp_metal" to SoundAudioMeta(moodTag = "Accent", energyLabel = "High"),
        "snd_whoosh_air" to SoundAudioMeta(moodTag = "Smooth Cut", energyLabel = "Medium"),
        "snd_whoosh_swipe" to SoundAudioMeta(moodTag = "Fast Cut", energyLabel = "High"),
        "snd_ui_pop" to SoundAudioMeta(moodTag = "Callout", energyLabel = "Medium"),
        "snd_ui_chime" to SoundAudioMeta(moodTag = "Alert", energyLabel = "Low"),
        "snd_ui_shutter" to SoundAudioMeta(moodTag = "Freeze Frame", energyLabel = "Medium"),
        "snd_act_pageflip" to SoundAudioMeta(moodTag = "Chapter Cut", energyLabel = "Low"),
        "snd_com_dizzy" to SoundAudioMeta(moodTag = "Playful", energyLabel = "Medium"),
        "snd_game_jump" to SoundAudioMeta(moodTag = "Retro", energyLabel = "High"),
        "snd_nat_crickets" to SoundAudioMeta(moodTag = "Night Ambience", energyLabel = "Low"),
        "snd_nat_rain" to SoundAudioMeta(moodTag = "Cozy Bed", energyLabel = "Low"),
        "snd_nat_wind" to SoundAudioMeta(moodTag = "Outdoor Bed", energyLabel = "Low"),
        "snd_hum_heartbeat" to SoundAudioMeta(moodTag = "Tension", energyLabel = "Medium"),
        "snd_hum_clap" to SoundAudioMeta(moodTag = "Celebration", energyLabel = "High"),
        "snd_atm_vinyl" to SoundAudioMeta(moodTag = "Retro Texture", energyLabel = "Low"),
        "snd_atm_neon" to SoundAudioMeta(moodTag = "Urban Night", energyLabel = "Low"),
        "snd_amb_pad" to SoundAudioMeta(moodTag = "Wide Bed", energyLabel = "Low"),
        "snd_amb_glass" to SoundAudioMeta(moodTag = "Airy Bed", energyLabel = "Low"),
        "snd_barsol_whoosh_whip" to SoundAudioMeta(moodTag = "Whip Wipe", energyLabel = "High"),
        "snd_barsol_sub_slam" to SoundAudioMeta(moodTag = "Drop Hit", energyLabel = "High"),
        "snd_barsol_film_burn" to SoundAudioMeta(moodTag = "Analog Burn", energyLabel = "Medium"),
        "snd_barsol_card_fan" to SoundAudioMeta(moodTag = "List Reveal", energyLabel = "Medium"),
        "snd_barsol_fire_crackle" to SoundAudioMeta(moodTag = "Ember Texture", energyLabel = "Medium"),
        "snd_barsol_glitch_snap" to SoundAudioMeta(moodTag = "Digital Snap", energyLabel = "High")
    )

    fun metadataFor(id: String): SoundAudioMeta? = audioMetadataById[id]

    private fun builtIn(
        id: String,
        name: String,
        category: SoundCategory,
        durationMs: Long
    ): SoundLibraryItem {
        val samples = synthesizePcmPreviewBars(id, durationMs, 32)
        return SoundLibraryItem(
            id = id,
            name = name,
            category = category,
            durationMs = durationMs,
            waveformBars = samples,
            licenseAttribution = "Kimo Studio Pack • CC0 1.0 Public Domain",
            targetTrackType = category.defaultTrackType,
            synthPresetKey = id
        )
    }

    fun loadPrefs(context: Context): SoundLibraryPrefsSnapshot {
        val file = File(context.filesDir, "sound_library_prefs.json")
        if (!file.exists()) return SoundLibraryPrefsSnapshot()
        return runCatching {
            json.decodeFromString<SoundLibraryPrefsSnapshot>(file.readText())
        }.getOrDefault(SoundLibraryPrefsSnapshot())
    }

    fun savePrefs(context: Context, prefs: SoundLibraryPrefsSnapshot) {
        val file = File(context.filesDir, "sound_library_prefs.json")
        runCatching {
            file.writeText(json.encodeToString(prefs))
        }
    }

    suspend fun ensureSoundFileReady(
        context: Context,
        item: SoundLibraryItem
    ): SoundLibraryItem = withContext(Dispatchers.IO) {
        val existingPath = item.localPath
        if (!existingPath.isNullOrBlank() && File(existingPath).exists()) {
            return@withContext item
        }
        if (item.uriString?.startsWith("http", ignoreCase = true) == true) {
            OpenSourceSfxClient.ensureRemoteSfxDownloaded(context, item)?.let { downloaded ->
                return@withContext downloaded
            }
        }
        val dir = File(context.filesDir, "sound_library").apply { mkdirs() }
        // Prefer studio-mastered bundled OGG asset from res/raw when available for instant zero-CPU offline playback.
        val rawResName = "kimo_${item.synthPresetKey.lowercase()}"
        val rawResId = context.resources.getIdentifier(rawResName, "raw", context.packageName)
        if (rawResId != 0) {
            val bundledTarget = File(dir, "${item.id}.ogg")
            if (!bundledTarget.exists() || bundledTarget.length() < 256L) {
                runCatching {
                    context.resources.openRawResource(rawResId).use { input ->
                        FileOutputStream(bundledTarget).use { output ->
                            input.copyTo(output)
                        }
                    }
                }
            }
            if (bundledTarget.exists() && bundledTarget.length() >= 256L) {
                return@withContext item.copy(
                    localPath = bundledTarget.absolutePath,
                    uriString = Uri.fromFile(bundledTarget).toString()
                )
            }
        }
        val targetFile = File(dir, "${item.id}.wav")
        if (!targetFile.exists() || targetFile.length() < 128L) {
            val pcm = synthesizePcm(item.synthPresetKey, item.durationMs)
            writeMonoWav(targetFile, pcm, SAMPLE_RATE_HZ)
        }
        item.copy(
            localPath = targetFile.absolutePath,
            uriString = Uri.fromFile(targetFile).toString()
        )
    }

    suspend fun importUserSoundFromUri(
        context: Context,
        uri: Uri,
        displayNameHint: String? = null
    ): SoundLibraryItem? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val resolvedName = displayNameHint ?: resolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
            } ?: "Imported Sound"

            val dir = File(context.filesDir, "sound_library").apply { mkdirs() }
            val ext = resolvedName.substringAfterLast('.', "wav").lowercase().take(5).ifBlank { "wav" }
            val id = "usr_snd_${UUID.randomUUID().toString().take(8)}"
            val destFile = File(dir, "$id.$ext")
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@runCatching null

            val retriever = MediaMetadataRetriever()
            val durationMs = try {
                retriever.setDataSource(destFile.absolutePath)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 3000L
            } catch (_: Exception) {
                3000L
            } finally {
                runCatching { retriever.release() }
            }

            val bars = List(32) { i ->
                val phase = (i / 32f) * PI.toFloat() * 2f
                (0.28f + 0.55f * abs(sin(phase * 1.7f + (id.hashCode() % 7)))).coerceIn(0.15f, 0.96f)
            }

            val item = SoundLibraryItem(
                id = id,
                name = resolvedName.substringBeforeLast('.').ifBlank { resolvedName },
                category = SoundCategory.MUSIC,
                durationMs = durationMs.coerceAtLeast(300L),
                waveformBars = bars,
                licenseAttribution = "Local User Audio • User-provided file",
                targetTrackType = TrackType.SFX,
                localPath = destFile.absolutePath,
                uriString = Uri.fromFile(destFile).toString(),
                isUserImported = true
            )

            val prev = loadPrefs(context)
            savePrefs(
                context,
                prev.copy(
                    userImportedItems = (listOf(item) + prev.userImportedItems).distinctBy { it.id },
                    recentIds = (listOf(item.id) + prev.recentIds).distinct().take(20)
                )
            )
            item
        }.getOrNull()
    }

    fun attachSoundToProject(
        project: EditorProject,
        item: SoundLibraryItem,
        startUs: Long,
        targetClipIdToReplace: String? = null
    ): EditorProject {
        val durUs = (item.durationMs * 1000L).coerceAtLeast(TimelineEngine.MIN_CLIP_DURATION_US)
        val assetId = "snd_asset_${UUID.randomUUID().toString().take(8)}"
        val asset = MediaAsset(
            id = assetId,
            uri = item.uriString ?: item.localPath?.let { Uri.fromFile(File(it)).toString() }.orEmpty(),
            localPath = item.localPath,
            displayName = item.name,
            mediaType = MediaType.AUDIO,
            durationUs = durUs
        )

        if (targetClipIdToReplace != null) {
            val updatedTracks = project.tracks.map { track ->
                track.copy(
                    clips = track.clips.map { clip ->
                        if (clip.id == targetClipIdToReplace) {
                            clip.copy(
                                assetId = assetId,
                                label = item.name,
                                sourceStartUs = 0L,
                                sourceEndUs = durUs,
                                waveformCacheKey = "snd_${item.id}"
                            )
                        } else {
                            clip
                        }
                    }
                )
            }
            val next = project.copy(assets = project.assets + asset, tracks = updatedTracks)
            return next.copy(durationUs = TimelineEngine.computeProjectDurationUs(next))
        }

        val targetType = item.targetTrackType
        val newClip = EditorClip(
            id = "snd_clip_${UUID.randomUUID().toString().take(8)}",
            assetId = assetId,
            label = item.name,
            timelineStartUs = startUs.coerceAtLeast(0L),
            sourceStartUs = 0L,
            sourceEndUs = durUs,
            waveformCacheKey = "snd_${item.id}",
            audioEnhancement = AudioEnhancementSpec(
                volume = if (targetType == TrackType.MUSIC) 0.72f else 0.95f,
                fadeInUs = item.defaultFadeInUs.coerceAtLeast(0L),
                fadeOutUs = item.defaultFadeOutUs.coerceAtLeast(0L)
            )
        )

        val hasTrack = project.tracks.any { it.type == targetType }
        val nextTracks = if (hasTrack) {
            var added = false
            project.tracks.map { t ->
                if (!added && t.type == targetType && !t.locked) {
                    added = true
                    t.copy(clips = (t.clips + newClip).sortedBy { it.timelineStartUs })
                } else {
                    t
                }
            }.let { list ->
                if (added) list else list + EditorTrack(
                    id = "track_${targetType.name.lowercase()}_${UUID.randomUUID().toString().take(6)}",
                    name = targetType.displayLabel,
                    type = targetType,
                    clips = listOf(newClip)
                )
            }
        } else {
            project.tracks + EditorTrack(
                id = "track_${targetType.name.lowercase()}_${UUID.randomUUID().toString().take(6)}",
                name = targetType.displayLabel,
                type = targetType,
                clips = listOf(newClip)
            )
        }

        val next = project.copy(assets = project.assets + asset, tracks = nextTracks)
        return next.copy(durationUs = TimelineEngine.computeProjectDurationUs(next))
    }

    private fun synthesizePcmPreviewBars(presetKey: String, durationMs: Long, barCount: Int): List<Float> {
        val stepCount = barCount.coerceAtLeast(8)
        val previewSamples = synthesizePcm(presetKey, durationMs.coerceAtMost(2400L), sampleRate = 8000)
        if (previewSamples.isEmpty()) return List(stepCount) { 0.4f }
        val window = (previewSamples.size / stepCount).coerceAtLeast(1)
        val raw = List(stepCount) { idx ->
            val start = idx * window
            val end = ((idx + 1) * window).coerceAtMost(previewSamples.size)
            var sumSq = 0.0
            for (s in start until end) {
                val n = previewSamples[s] / 32768.0
                sumSq += n * n
            }
            sqrt(sumSq / (end - start).coerceAtLeast(1)).toFloat()
        }
        val maxPeak = raw.maxOrNull()?.coerceAtLeast(0.01f) ?: 1f
        return raw.map { (it / maxPeak).coerceIn(0.12f, 1.0f) }
    }

    private fun synthesizePcm(
        presetKey: String,
        durationMs: Long,
        sampleRate: Int = SAMPLE_RATE_HZ
    ): ShortArray {
        val totalSamples = ((durationMs.coerceIn(180L, 12_000L) * sampleRate) / 1000L).toInt()
        val out = ShortArray(totalSamples)
        val rng = Random(presetKey.hashCode())
        val twoPi = 2.0 * PI

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate.toDouble()
            val progress = i.toDouble() / totalSamples.coerceAtLeast(1).toDouble()
            val attackFade = (progress / 0.04).coerceIn(0.0, 1.0)
            val releaseFade = ((1.0 - progress) / 0.08).coerceIn(0.0, 1.0)
            val baseEnv = attackFade * releaseFade

            val sampleNorm: Double = when (presetKey) {
                "snd_cine_timer" -> {
                    val rate = 2.0 + progress * 10.0
                    val phase = (t * rate) % 1.0
                    val tickEnv = exp(-phase * 38.0)
                    val pitch = 1150.0 + progress * 550.0
                    (sin(twoPi * pitch * t) * 0.72 + (rng.nextDouble() * 2.0 - 1.0) * 0.25) * tickEnv * baseEnv
                }
                "snd_com_dizzy" -> {
                    val wobble = 520.0 + 260.0 * sin(twoPi * 6.5 * t)
                    sin(twoPi * wobble * t) * (1.0 - progress * 0.25) * 0.72 * baseEnv
                }
                "snd_act_pageflip" -> {
                    val burst = sin(PI * progress) * sin(PI * progress)
                    val flutter = 0.55 + 0.45 * sin(twoPi * 26.0 * t)
                    val paperNoise = (rng.nextDouble() * 2.0 - 1.0) * 0.68
                    val tone = sin(twoPi * (420.0 + 360.0 * progress) * t) * 0.16
                    (paperNoise * flutter + tone) * burst
                }
                "snd_nat_crickets" -> {
                    val chirpCycle = (t * 2.4) % 1.0
                    val gate = if (chirpCycle < 0.36) sin(PI * (chirpCycle / 0.36)) else 0.0
                    val pulse = 0.5 + 0.5 * sin(twoPi * 44.0 * t)
                    sin(twoPi * 4200.0 * t) * gate * pulse * 0.48 * baseEnv
                }
                "snd_game_jump" -> {
                    val freq = 260.0 + progress * progress * 860.0
                    val sq = if (sin(twoPi * freq * t) >= 0.0) 0.52 else -0.52
                    sq * (1.0 - progress * 0.35) * baseEnv
                }
                "snd_music_lofi" -> {
                    val chordBeat = ((t * 1.25).toInt() % 4)
                    val root = when (chordBeat) { 0 -> 220.0; 1 -> 174.61; 2 -> 196.0; else -> 164.81 }
                    val envBeat = exp(-((t * 1.25) % 1.0) * 2.1)
                    (sin(twoPi * root * t) * 0.42 +
                        sin(twoPi * (root * 1.25) * t) * 0.30 +
                        sin(twoPi * (root * 1.5) * t) * 0.25) * envBeat * baseEnv
                }
                "snd_music_pulse" -> {
                    val beatPhase = (t * 2.0) % 1.0
                    val kick = sin(twoPi * (110.0 - 65.0 * beatPhase) * beatPhase) * exp(-beatPhase * 9.0)
                    val bassFreq = if (((t * 2.0).toInt() % 2) == 0) 110.0 else 130.81
                    val bass = sin(twoPi * bassFreq * t) * 0.35
                    (kick * 0.55 + bass) * baseEnv
                }
                "snd_cine_sub" -> {
                    val f = 92.0 * (1.0 - progress * 0.55)
                    (sin(twoPi * f * t) * 0.72 + sin(twoPi * f * 2.0 * t) * 0.22) * exp(-progress * 2.2) * baseEnv
                }
                "snd_cine_tension" -> {
                    val f1 = 110.0 + progress * 22.0
                    (sin(twoPi * f1 * t) * 0.45 + sin(twoPi * (f1 * 1.06) * t) * 0.45) * (0.2 + 0.8 * progress) * releaseFade
                }
                "snd_amb_pad", "snd_amb_glass" -> {
                    val f = if (presetKey == "snd_amb_pad") 196.0 else 523.25
                    (sin(twoPi * f * t) * 0.38 +
                        sin(twoPi * (f * 1.5) * t) * 0.28 +
                        sin(twoPi * (f * 2.0) * t) * 0.14) * baseEnv
                }
                "snd_trans_riser" -> {
                    val sweep = 140.0 + progress * progress * 980.0
                    val noise = (rng.nextDouble() * 2.0 - 1.0) * 0.22 * progress
                    (sin(twoPi * sweep * t) * 0.60 + noise) * progress * releaseFade
                }
                "snd_trans_reverse" -> {
                    val env = progress * progress
                    (sin(twoPi * 660.0 * t) * 0.45 + sin(twoPi * 990.0 * t) * 0.35) * env * releaseFade
                }
                "snd_imp_boom" -> {
                    val freq = 140.0 * exp(-t * 14.0) + 42.0
                    val thud = sin(twoPi * freq * t) * exp(-t * 3.8)
                    val crunch = (rng.nextDouble() * 2.0 - 1.0) * 0.35 * exp(-t * 25.0)
                    (thud * 0.75 + crunch) * releaseFade
                }
                "snd_imp_metal" -> {
                    val hit = sin(twoPi * 440.0 * t) + sin(twoPi * 698.0 * t) * 0.7 + sin(twoPi * 1185.0 * t) * 0.5
                    (hit * 0.34) * exp(-t * 4.5) * releaseFade
                }
                "snd_whoosh_air", "snd_whoosh_swipe" -> {
                    val bellEnv = sin(PI * progress) * sin(PI * progress)
                    val band = sin(twoPi * (280.0 + 900.0 * bellEnv) * t) * 0.35
                    val air = (rng.nextDouble() * 2.0 - 1.0) * 0.55
                    (band + air) * bellEnv
                }
                "snd_ui_pop" -> {
                    val f = 320.0 + progress * 460.0
                    sin(twoPi * f * t) * sin(PI * progress) * 0.80
                }
                "snd_ui_chime" -> {
                    val decay = exp(-t * 5.2)
                    (sin(twoPi * 880.0 * t) * 0.55 + sin(twoPi * 1318.5 * t) * 0.35) * decay * baseEnv
                }
                "snd_ui_shutter" -> {
                    val clickEnv = exp(-t * 48.0) + exp(-abs(t - 0.08) * 55.0)
                    (rng.nextDouble() * 2.0 - 1.0) * 0.65 * clickEnv.coerceAtMost(1.0)
                }
                "snd_nat_rain", "snd_nat_wind" -> {
                    val mod = if (presetKey == "snd_nat_wind") (0.35 + 0.55 * sin(twoPi * 0.25 * t)) else 0.75
                    val rawNoise = rng.nextDouble() * 2.0 - 1.0
                    (rawNoise * 0.36 * mod + sin(twoPi * 180.0 * t) * 0.08) * baseEnv
                }
                "snd_hum_heartbeat" -> {
                    val local = t % 0.9
                    val p1 = exp(-local * 26.0)
                    val p2 = exp(-abs(local - 0.22) * 28.0)
                    sin(twoPi * 58.0 * t) * (p1 + p2 * 0.75).coerceAtMost(1.0) * 0.85 * baseEnv
                }
                "snd_hum_clap" -> {
                    val burst = exp(-t * 10.0) + exp(-abs(t - 0.15) * 14.0) * 0.7 + exp(-abs(t - 0.32) * 14.0) * 0.5
                    (rng.nextDouble() * 2.0 - 1.0) * 0.5 * burst.coerceAtMost(1.0) * baseEnv
                }
                "snd_atm_vinyl" -> {
                    val crack = if (rng.nextFloat() < 0.004f) (rng.nextDouble() * 2.0 - 1.0) * 0.7 else 0.0
                    val warmth = sin(twoPi * 90.0 * t) * 0.05 + (rng.nextDouble() * 2.0 - 1.0) * 0.09
                    (crack + warmth) * baseEnv
                }
                "snd_barsol_whoosh_whip" -> {
                    val bell = sin(PI * progress)
                    val sweep = 180.0 + bell * 1350.0
                    val wind = (rng.nextDouble() * 2.0 - 1.0) * 0.65
                    (wind + sin(twoPi * sweep * t) * 0.35) * bell * bell
                }
                "snd_barsol_sub_slam" -> {
                    val freq = 135.0 * exp(-t * 18.0) + 38.0
                    val drop = sin(twoPi * freq * t) * exp(-t * 4.2)
                    val transient = (rng.nextDouble() * 2.0 - 1.0) * 0.42 * exp(-t * 32.0)
                    (drop * 0.85 + transient) * releaseFade
                }
                "snd_barsol_film_burn" -> {
                    val sizzle = (rng.nextDouble() * 2.0 - 1.0) * 0.48 * (0.4 + 0.6 * progress)
                    val hum = sin(twoPi * (220.0 + progress * 180.0) * t) * 0.25
                    (sizzle + hum) * sin(PI * progress)
                }
                "snd_barsol_card_fan" -> {
                    val tickPhase = (t * 22.0) % 1.0
                    val tick = exp(-tickPhase * 34.0) * 0.75
                    val click = (rng.nextDouble() * 2.0 - 1.0) * 0.55 + sin(twoPi * 960.0 * t) * 0.35
                    click * tick * baseEnv
                }
                "snd_barsol_fire_crackle" -> {
                    val pop = if (rng.nextFloat() < 0.015f) (rng.nextDouble() * 2.0 - 1.0) * 0.85 else 0.0
                    val roar = (rng.nextDouble() * 2.0 - 1.0) * 0.25
                    (pop + roar) * baseEnv
                }
                "snd_barsol_glitch_snap" -> {
                    val bit = if (((t * 1400.0).toInt() % 3) == 0) 0.7f else -0.6f
                    val snap = bit.toDouble() * exp(-t * 14.0)
                    val burst = (rng.nextDouble() * 2.0 - 1.0) * 0.45 * exp(-t * 22.0)
                    (snap * 0.65 + burst) * releaseFade
                }
                else -> {
                    (sin(twoPi * 120.0 * t) * 0.25 + (rng.nextDouble() * 2.0 - 1.0) * 0.14) * baseEnv
                }
            }

            out[i] = (sampleNorm.coerceIn(-0.96, 0.96) * 32767.0).toInt().toShort()
        }
        return out
    }

    private fun writeMonoWav(file: File, pcm: ShortArray, sampleRateHz: Int) {
        val dataSize = pcm.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1) // PCM
            putShort(1) // mono
            putInt(sampleRateHz)
            putInt(sampleRateHz * 2)
            putShort(2)
            putShort(16)
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }.array()

        val pcmBytes = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN).apply {
            pcm.forEach { putShort(it) }
        }.array()

        FileOutputStream(file).use { out ->
            out.write(header)
            out.write(pcmBytes)
        }
    }
}
