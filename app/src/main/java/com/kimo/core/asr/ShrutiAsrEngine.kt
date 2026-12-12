package com.kimo.core.asr

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.kimo.core.database.AiCacheDao
import com.kimo.core.database.AiCacheEntity
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.LocalModelSpec
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.TrackType
import com.kimo.core.timeline.TimelineEngine
import com.kimo.core.translation.SubtitleDisplayMode
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val TAG = "ShrutiAsrEngine"
private const val GEMINI_ASR_MODEL = "gemini-3.8-flash"

@Serializable
enum class AsrEngineMode(val label: String) {
    LOCAL_OFFLINE("Offline"),
    GEMINI_ASSIST_WITH_LOCAL_FALLBACK("Cloud AI")
}

@Serializable
enum class AsrLanguage(val code: String, val label: String) {
    AUTO("auto", "Auto"),
    ENGLISH("en", "English"),
    HINDI("hi", "Hindi (हिन्दी)"),
    HINGLISH("hi-Latn", "Hinglish"),
    TAMIL("ta", "Tamil"),
    BENGALI("bn", "Bengali"),
    SPANISH("es", "Spanish")
}

@Serializable
data class AsrTranscriptionResult(
    val engineLabel: String,
    val usedCloudGemini: Boolean,
    val notice: String? = null,
    val detectedLanguage: String,
    val cues: List<SubtitleCue>,
    val speechSegmentsDetected: Int
)

sealed interface AsrUiState {
    data object Idle : AsrUiState
    data class Transcribing(val message: String) : AsrUiState
    data class ModelRequired(
        val requiredModels: List<LocalModelSpec>,
        val message: String
    ) : AsrUiState
    data class Ready(val result: AsrTranscriptionResult) : AsrUiState
    data class Error(val message: String) : AsrUiState
}

@Serializable
private data class GeminiSubtitleCuePayload(
    val startSec: Double = 0.0,
    val endSec: Double = 2.0,
    val text: String = ""
)

@Serializable
private data class GeminiSubtitlesPayload(
    val detectedLanguage: String = "en",
    val cues: List<GeminiSubtitleCuePayload> = emptyList()
)

/**
 * Pure-Kotlin SRT & WebVTT formatter/parser + multi-track SUBTITLE timeline synchronization.
 */
object SubtitleFormatter {

    fun formatCueText(cue: SubtitleCue, displayMode: SubtitleDisplayMode): String {
        val original = cue.originalText.trim()
        val translated = cue.translatedText?.trim().orEmpty()
        return when (displayMode) {
            SubtitleDisplayMode.ORIGINAL -> original
            SubtitleDisplayMode.TRANSLATED -> translated.ifEmpty { original }
            SubtitleDisplayMode.BILINGUAL -> {
                if (translated.isNotEmpty() && !translated.equals(original, ignoreCase = true)) {
                    "$original\n$translated"
                } else {
                    original
                }
            }
        }
    }

    fun toSrt(
        cues: List<SubtitleCue>,
        useTranslated: Boolean = false,
        displayMode: SubtitleDisplayMode = if (useTranslated) SubtitleDisplayMode.TRANSLATED else SubtitleDisplayMode.ORIGINAL
    ): String {
        val ordered = cues.sortedBy { it.startUs }
        return buildString {
            ordered.forEachIndexed { index, cue ->
                val text = formatCueText(cue, displayMode)
                if (text.isNotEmpty()) {
                    append(index + 1)
                    append('\n')
                    append(formatSrtTimestamp(cue.startUs))
                    append(" --> ")
                    append(formatSrtTimestamp(cue.endUs.coerceAtLeast(cue.startUs + 200_000L)))
                    append('\n')
                    append(text)
                    append("\n\n")
                }
            }
        }.trimEnd() + if (ordered.isNotEmpty()) "\n" else ""
    }

    fun toVtt(
        cues: List<SubtitleCue>,
        useTranslated: Boolean = false,
        displayMode: SubtitleDisplayMode = if (useTranslated) SubtitleDisplayMode.TRANSLATED else SubtitleDisplayMode.ORIGINAL
    ): String {
        val ordered = cues.sortedBy { it.startUs }
        return buildString {
            append("WEBVTT\n\n")
            ordered.forEachIndexed { index, cue ->
                val text = formatCueText(cue, displayMode)
                if (text.isNotEmpty()) {
                    append(index + 1)
                    append('\n')
                    append(formatVttTimestamp(cue.startUs))
                    append(" --> ")
                    append(formatVttTimestamp(cue.endUs.coerceAtLeast(cue.startUs + 200_000L)))
                    append('\n')
                    append(text)
                    append("\n\n")
                }
            }
        }.trimEnd() + "\n"
    }

    fun parseSrt(srtContent: String, sourceLanguage: String = "en"): List<SubtitleCue> {
        val blocks = srtContent
            .replace("\r\n", "\n")
            .trim()
            .split(Regex("\\n\\s*\\n"))
        val parsed = mutableListOf<SubtitleCue>()
        val timeRegex = Regex(
            """(\d{2}):(\d{2}):(\d{2})[,.](\d{3})\s*-->\s*(\d{2}):(\d{2}):(\d{2})[,.](\d{3})"""
        )

        blocks.forEachIndexed { idx, block ->
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.size < 2) return@forEachIndexed
            val timeLineIndex = lines.indexOfFirst { timeRegex.containsMatchIn(it) }
            if (timeLineIndex < 0) return@forEachIndexed
            val match = timeRegex.find(lines[timeLineIndex]) ?: return@forEachIndexed
            val startUs = hmsMsToUs(
                match.groupValues[1].toLong(),
                match.groupValues[2].toLong(),
                match.groupValues[3].toLong(),
                match.groupValues[4].toLong()
            )
            val endUs = hmsMsToUs(
                match.groupValues[5].toLong(),
                match.groupValues[6].toLong(),
                match.groupValues[7].toLong(),
                match.groupValues[8].toLong()
            )
            val body = lines.drop(timeLineIndex + 1).joinToString("\n").trim()
            if (body.isNotEmpty() && endUs > startUs) {
                parsed.add(
                    SubtitleCue(
                        id = "sub_srt_${idx + 1}",
                        startUs = startUs,
                        endUs = endUs,
                        originalText = body,
                        sourceLanguage = sourceLanguage
                    )
                )
            }
        }
        return parsed.sortedBy { it.startUs }
    }

    fun parseVtt(vttContent: String, sourceLanguage: String = "en"): List<SubtitleCue> {
        val cleaned = vttContent
            .replace("\uFEFF", "")
            .replace("\r\n", "\n")
            .trim()
        val blocks = cleaned.split(Regex("\\n\\s*\\n"))
        val parsed = mutableListOf<SubtitleCue>()
        val timeRegex = Regex(
            """(?:(\d{2}):)?(\d{2}):(\d{2})\.(\d{3})\s*-->\s*(?:(\d{2}):)?(\d{2}):(\d{2})\.(\d{3})"""
        )
        val tagRegex = Regex("<[^>]+>")

        blocks.forEachIndexed { idx, block ->
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isEmpty()) return@forEachIndexed
            val firstUpper = lines.first().uppercase(Locale.US)
            if (firstUpper.startsWith("WEBVTT") || firstUpper.startsWith("NOTE") || firstUpper.startsWith("STYLE")) {
                return@forEachIndexed
            }
            val timeLineIndex = lines.indexOfFirst { timeRegex.containsMatchIn(it) }
            if (timeLineIndex < 0) return@forEachIndexed
            val match = timeRegex.find(lines[timeLineIndex]) ?: return@forEachIndexed
            val startH = match.groupValues[1].toLongOrNull() ?: 0L
            val startM = match.groupValues[2].toLong()
            val startS = match.groupValues[3].toLong()
            val startMs = match.groupValues[4].toLong()
            val endH = match.groupValues[5].toLongOrNull() ?: 0L
            val endM = match.groupValues[6].toLong()
            val endS = match.groupValues[7].toLong()
            val endMs = match.groupValues[8].toLong()

            val startUs = hmsMsToUs(startH, startM, startS, startMs)
            val endUs = hmsMsToUs(endH, endM, endS, endMs)
            val body = lines.drop(timeLineIndex + 1)
                .joinToString("\n") { it.replace(tagRegex, "").trim() }
                .trim()
            if (body.isNotEmpty() && endUs > startUs) {
                parsed.add(
                    SubtitleCue(
                        id = "sub_vtt_${idx + 1}",
                        startUs = startUs,
                        endUs = endUs,
                        originalText = body,
                        sourceLanguage = sourceLanguage
                    )
                )
            }
        }
        return parsed.sortedBy { it.startUs }
    }

    fun parseSubtitleFile(content: String, sourceLanguage: String = "en"): List<SubtitleCue> {
        val trimmed = content.trimStart('\uFEFF', ' ', '\n', '\r', '\t')
        return if (trimmed.startsWith("WEBVTT", ignoreCase = true)) {
            parseVtt(trimmed, sourceLanguage)
        } else {
            val srt = parseSrt(trimmed, sourceLanguage)
            if (srt.isNotEmpty()) srt else parseVtt(trimmed, sourceLanguage)
        }
    }

    fun formatSrtTimestamp(us: Long): String {
        val totalMs = (us.coerceAtLeast(0L)) / 1000L
        val hours = totalMs / 3_600_000L
        val minutes = (totalMs % 3_600_000L) / 60_000L
        val seconds = (totalMs % 60_000L) / 1000L
        val millis = totalMs % 1000L
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, minutes, seconds, millis)
    }

    fun formatVttTimestamp(us: Long): String {
        return formatSrtTimestamp(us).replace(',', '.')
    }

    private fun hmsMsToUs(h: Long, m: Long, s: Long, ms: Long): Long {
        val totalMs = (((h * 60L + m) * 60L) + s) * 1000L + ms
        return totalMs * 1000L
    }

    /**
     * Keeps `EditorProject.subtitles` and the `TrackType.SUBTITLE` timeline track in sync
     * so generated/edited captions appear on the timeline and obey track visibility/lock.
     */
    fun syncSubtitlesToProject(
        project: EditorProject,
        cues: List<SubtitleCue>
    ): EditorProject {
        val sortedCues = cues.sortedBy { it.startUs }
        val subtitleClips = sortedCues.map { cue ->
            val durUs = (cue.endUs - cue.startUs).coerceAtLeast(TimelineEngine.MIN_CLIP_DURATION_US)
            EditorClip(
                id = "subclip_${cue.id}",
                assetId = "subtitle_cue_${cue.id}",
                label = cue.translatedText?.takeIf { it.isNotBlank() } ?: cue.originalText,
                timelineStartUs = cue.startUs.coerceAtLeast(0L),
                sourceStartUs = 0L,
                sourceEndUs = durUs,
                transform = cue.transform
            )
        }
        val hasSubtitleTrack = project.tracks.any { it.type == TrackType.SUBTITLE }
        val updatedTracks = if (hasSubtitleTrack) {
            project.tracks.map { track ->
                if (track.type == TrackType.SUBTITLE) track.copy(clips = subtitleClips) else track
            }
        } else {
            project.tracks + com.kimo.core.model.EditorTrack(
                id = "track_subtitle",
                name = "Subtitles",
                type = TrackType.SUBTITLE,
                clips = subtitleClips
            )
        }
        val updated = project.copy(
            subtitles = sortedCues,
            tracks = updatedTracks,
            updatedAt = System.currentTimeMillis()
        )
        return updated.copy(durationUs = TimelineEngine.computeProjectDurationUs(updated))
    }
}

interface CloudSubtitleTranscriber {
    suspend fun transcribe(
        asset: MediaAsset?,
        pcm: DecodedAudioPcm?,
        speechWindows: List<SpeechSegment>,
        scriptNotes: String,
        language: AsrLanguage,
        totalDurationUs: Long
    ): CloudSubtitleOutcome
}

sealed interface CloudSubtitleOutcome {
    data class Success(val result: AsrTranscriptionResult) : CloudSubtitleOutcome
    data class Unavailable(val notice: String) : CloudSubtitleOutcome
}

/**
 * Offline-first Shruti ASR & VAD subtitle generator with Room caching.
 * Aligns decoded speech windows with creator script/voiceover cues or generates
 * editable timed speech blocks when running strictly offline.
 */
class LocalShrutiAsrEngine(
    private val context: Context,
    private val aiCacheDao: AiCacheDao,
    private val onnxWhisperRuntime: OnnxWhisperAsrRuntime? = null,
    private val resolveWhisperModelFiles: ((AsrLanguage, String?) -> WhisperModelFiles?)? = null
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    suspend fun transcribeOffline(
        asset: MediaAsset?,
        scriptNotes: String,
        language: AsrLanguage,
        totalDurationUs: Long,
        shrutiModelInstalled: Boolean,
        preferredModelId: String? = null,
        preExtractedPcm: DecodedAudioPcm? = null,
        forceRefresh: Boolean = false
    ): AsrTranscriptionResult = withContext(Dispatchers.Default) {
        val assetKey = asset?.id ?: "project_script"
        val whisperPack = resolveWhisperModelFiles?.invoke(language, preferredModelId)
        val neuralKey = whisperPack?.modelId ?: "no_onnx"
        val selectedKey = preferredModelId ?: "none"
        val cacheKey = "asr_${assetKey}_${language.code}_${scriptNotes.hashCode()}_${shrutiModelInstalled}_${selectedKey}_$neuralKey"
        if (!forceRefresh) {
            aiCacheDao.getByKey(cacheKey)?.let { cached ->
                runCatching { json.decodeFromString<AsrTranscriptionResult>(cached.payloadJson) }
                    .getOrNull()
                    ?.let { return@withContext it }
            }
        }

        val pcm = preExtractedPcm ?: asset?.let { AudioPcmExtractor.extractMono16kPcm(context, it) }
        val speechWindows = if (pcm != null) {
            AudioPcmExtractor.segmentSpeechWindows(pcm.samples, pcm.sampleRateHz)
        } else {
            emptyList()
        }

        // 1. Real 100% offline neural Whisper ONNX Runtime inference on decoded 16 kHz PCM
        var neuralFailureReason: String? = null
        if (whisperPack != null && onnxWhisperRuntime != null && pcm != null && pcm.samples.isNotEmpty()) {
            val neuralOutcome = runCatching {
                onnxWhisperRuntime.transcribePcm(
                    modelFiles = whisperPack,
                    pcm = pcm,
                    speechWindows = speechWindows,
                    language = language
                )
            }
            val output = neuralOutcome.getOrNull()
            if (output != null) {
                val result = AsrTranscriptionResult(
                    engineLabel = output.modelLabel,
                    usedCloudGemini = false,
                    notice = if (output.cues.isEmpty()) {
                        "Processed ${output.speechSegmentsProcessed} audio window(s) offline with ${output.modelLabel}, but no intelligible speech was detected."
                    } else {
                        null
                    },
                    detectedLanguage = output.detectedLanguage,
                    cues = output.cues,
                    speechSegmentsDetected = speechWindows.size.coerceAtLeast(output.speechSegmentsProcessed)
                )
                if (result.cues.isNotEmpty()) {
                    runCatching {
                        aiCacheDao.upsert(
                            AiCacheEntity(
                                cacheKey = cacheKey,
                                assetId = assetKey,
                                modelId = whisperPack.modelId,
                                modelVersion = "1.10-onnx",
                                payloadJson = json.encodeToString(result),
                                createdAt = System.currentTimeMillis()
                            )
                        )
                    }
                }
                return@withContext result
            } else {
                val err = neuralOutcome.exceptionOrNull()
                neuralFailureReason = err?.localizedMessage?.take(120) ?: "ONNX decoder error"
                Log.w(TAG, "ONNX Whisper inference failed for ${whisperPack.modelId}: $neuralFailureReason", err)
            }
        }

        // 2. Offline script-to-speech alignment (zero fake caption fallback)
        val effectiveDurationUs = maxOf(
            totalDurationUs,
            pcm?.durationUs ?: 0L,
            asset?.durationUs ?: 0L,
            4_500_000L
        )
        val cues = alignTextToSpeechWindows(
            speechWindows = speechWindows,
            scriptNotes = scriptNotes,
            language = language,
            totalDurationUs = effectiveDurationUs
        )

        val engineLabel = if (whisperPack != null) {
            whisperPack.displayName
        } else if (shrutiModelInstalled) {
            "Offline Speech Aligner"
        } else {
            "Offline VAD Aligner"
        }

        val notice = when {
            neuralFailureReason != null && cues.isEmpty() ->
                "${whisperPack?.displayName ?: "Speech model"} could not decode audio ($neuralFailureReason). Try Whisper Tiny or add script notes."
            whisperPack != null && (pcm == null || pcm.samples.isEmpty()) && cues.isEmpty() ->
                "No audible audio track found in the selected clip for ${whisperPack.displayName}."
            whisperPack == null && scriptNotes.isBlank() && speechWindows.isNotEmpty() ->
                "Detected ${speechWindows.size} speech segments. Download a speech pack for auto captions."
            whisperPack == null && scriptNotes.isBlank() ->
                "Download a speech model pack for offline auto captions."
            scriptNotes.isNotBlank() ->
                "Synced script across ${speechWindows.size.coerceAtLeast(cues.size)} speech cues."
            else -> null
        }

        val result = AsrTranscriptionResult(
            engineLabel = engineLabel,
            usedCloudGemini = false,
            notice = notice,
            detectedLanguage = if (language == AsrLanguage.AUTO) "hi-en" else language.code,
            cues = cues,
            speechSegmentsDetected = speechWindows.size
        )

        if (cues.isNotEmpty()) {
            runCatching {
                aiCacheDao.upsert(
                    AiCacheEntity(
                        cacheKey = cacheKey,
                        assetId = assetKey,
                        modelId = if (shrutiModelInstalled) "shruti_asr_hi_en" else "kimo_vad_offline",
                        modelVersion = "1.0",
                        payloadJson = json.encodeToString(result),
                        createdAt = System.currentTimeMillis()
                    )
                )
            }
        }
        result
    }

    companion object {
        /**
         * Pure-Kotlin aligner mapping script phrases onto detected VAD speech windows
         * (or evenly distributed natural 2.4s–3.6s caption beats when audio is silent/image-only).
         */
        fun alignTextToSpeechWindows(
            speechWindows: List<SpeechSegment>,
            scriptNotes: String,
            language: AsrLanguage,
            totalDurationUs: Long
        ): List<SubtitleCue> {
            val langCode = if (language == AsrLanguage.AUTO) "en" else language.code
            val phrases = splitScriptIntoCaptionLines(scriptNotes)
            // Never fabricate fake placeholder captions when no script/transcript text is available.
            if (phrases.isEmpty()) return emptyList()
            val safeDurationUs = totalDurationUs.coerceAtLeast(2_000_000L)

            if (speechWindows.isNotEmpty()) {
                return speechWindows.mapIndexed { idx, seg ->
                    val text = if (idx < phrases.size) phrases[idx] else phrases[idx % phrases.size]
                    SubtitleCue(
                        id = "cue_${UUID.randomUUID().toString().take(8)}",
                        startUs = seg.startUs,
                        endUs = seg.endUs.coerceAtLeast(seg.startUs + 450_000L),
                        originalText = text,
                        sourceLanguage = langCode
                    )
                }
            }

            // No speech windows (e.g., image-motion reel or muted B-roll): pace script lines evenly
            val slotUs = (safeDurationUs / phrases.size.coerceAtLeast(1))
                .coerceIn(1_200_000L, 4_000_000L)
            return phrases.mapIndexed { idx, line ->
                val startUs = (idx * slotUs).coerceAtMost((safeDurationUs - 500_000L).coerceAtLeast(0L))
                val endUs = (startUs + slotUs - 120_000L)
                    .coerceIn(startUs + 450_000L, safeDurationUs)
                SubtitleCue(
                    id = "cue_${UUID.randomUUID().toString().take(8)}",
                    startUs = startUs,
                    endUs = endUs,
                    originalText = line,
                    sourceLanguage = langCode
                )
            }
        }

        fun splitScriptIntoCaptionLines(scriptNotes: String): List<String> {
            val cleaned = scriptNotes.trim()
            if (cleaned.isEmpty()) return emptyList()
            val rawSentences = cleaned
                .split(Regex("[\\n.!?।]+"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            val chunks = mutableListOf<String>()
            for (sentence in rawSentences) {
                val words = sentence.split(Regex("\\s+")).filter { it.isNotEmpty() }
                if (words.size <= 8) {
                    chunks.add(words.joinToString(" "))
                } else {
                    var i = 0
                    while (i < words.size) {
                        val end = (i + 7).coerceAtMost(words.size)
                        chunks.add(words.subList(i, end).joinToString(" "))
                        i = end
                    }
                }
            }
            return chunks
        }
    }
}

/**
 * Optional Gemini 3.8 Flash subtitle transcription via Firebase AI Logic with strict JSON schema
 * and inline WAV audio support (< 6 MB) when user enables Gemini Assist.
 */
class FirebaseGeminiSubtitleTranscriber(
    private val context: Context,
    private val gateway: com.kimo.core.ai.KimoGeminiGateway = com.kimo.core.ai.KimoGeminiGateway(context)
) : CloudSubtitleTranscriber {

    private val subtitleSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "detectedLanguage" to Schema.string(description = "BCP-47 language code such as en, hi, hi-Latn, ta, bn, es"),
                "cues" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "startSec" to Schema.double(description = "Cue start timestamp in seconds"),
                            "endSec" to Schema.double(description = "Cue end timestamp in seconds"),
                            "text" to Schema.string(description = "Clean readable subtitle line (max 8 words)")
                        )
                    ),
                    description = "Ordered list of timestamped subtitle cues"
                )
            )
        )
    }

    override suspend fun transcribe(
        asset: MediaAsset?,
        pcm: DecodedAudioPcm?,
        speechWindows: List<SpeechSegment>,
        scriptNotes: String,
        language: AsrLanguage,
        totalDurationUs: Long
    ): CloudSubtitleOutcome {
        if (!gateway.hasNetworkConnectivity()) {
            return CloudSubtitleOutcome.Unavailable(
                "Offline — using on-device speech aligner."
            )
        }

        return try {
            val wavBytes = pcm?.let {
                val raw = AudioPcmExtractor.encodePcmToWavBytes(it.samples, it.sampleRateHz)
                if (raw.size <= 6 * 1024 * 1024) raw else null
            }

            if (wavBytes == null && scriptNotes.isBlank()) {
                return CloudSubtitleOutcome.Unavailable(
                    "No audio stream or script notes found for Gemini Assist — using offline subtitle alignment."
                )
            }

            val durationSec = (totalDurationUs.coerceAtLeast(2_000_000L)) / 1_000_000.0
            val windowsSummary = if (speechWindows.isNotEmpty()) {
                speechWindows.take(16).joinToString(", ") {
                    "${String.format(Locale.US, "%.2f", it.startUs / 1_000_000.0)}s-${String.format(Locale.US, "%.2f", it.endUs / 1_000_000.0)}s"
                }
            } else {
                "none"
            }

            val prompt = buildString {
                append("Transcribe and format concise video subtitles for Kimo Editor. ")
                append("Target language preference: ${language.label} (${language.code}). ")
                append("Total clip duration: ${String.format(Locale.US, "%.1f", durationSec)} seconds. ")
                append("Detected speech windows: $windowsSummary. ")
                if (scriptNotes.isNotBlank()) {
                    append("Creator script reference: \"$scriptNotes\". ")
                }
                append("Produce accurate, natural subtitle cues (<= 8 words per cue) with non-overlapping timestamps within 0..${String.format(Locale.US, "%.1f", durationSec)}s.")
            }

            val outcome = gateway.streamStructuredJson(
                schema = subtitleSchema,
                requestContent = content {
                    text(prompt)
                    if (wavBytes != null) {
                        inlineData(wavBytes, "audio/wav")
                    }
                },
                maxOutputTokens = 6144
            )
            val rawJson = when (outcome) {
                is com.kimo.core.ai.GeminiGatewayOutcome.Success -> outcome.data
                is com.kimo.core.ai.GeminiGatewayOutcome.Unavailable ->
                    return CloudSubtitleOutcome.Unavailable("Gemini Assist unavailable (${outcome.reason}) — showing offline subtitles.")
            }

            val parsed = parseStructuredSubtitlesJson(
                jsonText = rawJson,
                fallbackLanguage = language,
                totalDurationUs = totalDurationUs,
                speechSegmentsDetected = speechWindows.size
            )
            if (parsed.cues.isEmpty()) {
                CloudSubtitleOutcome.Unavailable("Gemini produced no caption cues — showing offline subtitles.")
            } else {
                CloudSubtitleOutcome.Success(parsed)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini subtitle transcription timed out", e)
            CloudSubtitleOutcome.Unavailable("Gemini transcription timed out after 60s — showing offline subtitles.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini subtitle transcription failed", e)
            val reason = e.localizedMessage?.take(110) ?: "Cloud AI unavailable"
            CloudSubtitleOutcome.Unavailable("Gemini Assist unavailable ($reason) — showing offline subtitles.")
        }
    }

    private fun hasNetworkConnectivity(): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(false)
    }

    companion object {
        private val structuredJson = Json { ignoreUnknownKeys = true }

        fun parseStructuredSubtitlesJson(
            jsonText: String,
            fallbackLanguage: AsrLanguage,
            totalDurationUs: Long,
            speechSegmentsDetected: Int
        ): AsrTranscriptionResult {
            val payload = structuredJson.decodeFromString<GeminiSubtitlesPayload>(jsonText)
            val maxUs = totalDurationUs.coerceAtLeast(2_000_000L)
            val lang = payload.detectedLanguage.ifBlank {
                if (fallbackLanguage == AsrLanguage.AUTO) "en" else fallbackLanguage.code
            }
            val cues = payload.cues
                .mapNotNull { item ->
                    val text = item.text.trim()
                    if (text.isEmpty()) return@mapNotNull null
                    val startUs = (item.startSec * 1_000_000.0).toLong()
                        .coerceIn(0L, (maxUs - 300_000L).coerceAtLeast(0L))
                    val rawEndUs = (item.endSec * 1_000_000.0).toLong()
                    val endUs = rawEndUs.coerceIn((startUs + 350_000L).coerceAtMost(maxUs), maxUs)
                    SubtitleCue(
                        id = "gem_cue_${UUID.randomUUID().toString().take(8)}",
                        startUs = startUs,
                        endUs = endUs,
                        originalText = text,
                        sourceLanguage = lang
                    )
                }
                .sortedBy { it.startUs }

            return AsrTranscriptionResult(
                engineLabel = "Gemini 3.8 Flash Audio Assist",
                usedCloudGemini = true,
                notice = null,
                detectedLanguage = lang,
                cues = cues,
                speechSegmentsDetected = speechSegmentsDetected
            )
        }
    }
}

/**
 * Coordinates Shruti offline transcription and optional Gemini Assist with automatic offline fallback.
 */
class HybridAsrEngine(
    private val context: Context,
    private val localAsrEngine: LocalShrutiAsrEngine,
    private val cloudTranscriber: CloudSubtitleTranscriber
) {
    suspend fun generateSubtitles(
        asset: MediaAsset?,
        mode: AsrEngineMode,
        language: AsrLanguage,
        scriptNotes: String,
        totalDurationUs: Long,
        shrutiModelInstalled: Boolean,
        preferredModelId: String? = null,
        forceRefresh: Boolean = false,
        preExtractedPcmOverride: DecodedAudioPcm? = null
    ): AsrTranscriptionResult {
        val extractedPcm = preExtractedPcmOverride ?: asset?.let { AudioPcmExtractor.extractMono16kPcm(context, it) }
        val speechWindows = extractedPcm?.let {
            AudioPcmExtractor.segmentSpeechWindows(it.samples, it.sampleRateHz)
        }.orEmpty()

        if (mode == AsrEngineMode.GEMINI_ASSIST_WITH_LOCAL_FALLBACK) {
            when (
                val cloudOutcome = cloudTranscriber.transcribe(
                    asset = asset,
                    pcm = extractedPcm,
                    speechWindows = speechWindows,
                    scriptNotes = scriptNotes,
                    language = language,
                    totalDurationUs = totalDurationUs
                )
            ) {
                is CloudSubtitleOutcome.Success -> return cloudOutcome.result
                is CloudSubtitleOutcome.Unavailable -> {
                    val local = localAsrEngine.transcribeOffline(
                        asset = asset,
                        scriptNotes = scriptNotes,
                        language = language,
                        totalDurationUs = totalDurationUs,
                        shrutiModelInstalled = shrutiModelInstalled,
                        preferredModelId = preferredModelId,
                        preExtractedPcm = extractedPcm,
                        forceRefresh = forceRefresh
                    )
                    return local.copy(
                        usedCloudGemini = false,
                        notice = cloudOutcome.notice
                    )
                }
            }
        }

        return localAsrEngine.transcribeOffline(
            asset = asset,
            scriptNotes = scriptNotes,
            language = language,
            totalDurationUs = totalDurationUs,
            shrutiModelInstalled = shrutiModelInstalled,
            preferredModelId = preferredModelId,
            preExtractedPcm = extractedPcm,
            forceRefresh = forceRefresh
        )
    }
}
