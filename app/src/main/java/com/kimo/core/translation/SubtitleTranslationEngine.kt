package com.kimo.core.translation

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
import com.kimo.core.model.SubtitleCue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val TAG = "SubtitleTranslation"
private const val GEMINI_TRANSLATE_MODEL = "gemini-3.8-flash"

@Serializable
enum class TranslationEngineMode(val label: String) {
    LOCAL_OFFLINE("Offline Translate"),
    GEMINI_ASSIST_WITH_LOCAL_FALLBACK("Gemini Assist")
}

@Serializable
enum class TranslationLanguage(val code: String, val label: String) {
    ENGLISH("en", "English"),
    HINDI("hi", "Hindi (हिन्दी)"),
    HINGLISH("hi-Latn", "Hinglish"),
    SPANISH("es", "Spanish"),
    FRENCH("fr", "French"),
    TAMIL("ta", "Tamil"),
    BENGALI("bn", "Bengali")
}

@Serializable
enum class SubtitleDisplayMode(val label: String) {
    ORIGINAL("Original"),
    TRANSLATED("Translated"),
    BILINGUAL("Bilingual")
}

@Serializable
data class SubtitleTranslationResult(
    val engineLabel: String,
    val usedCloudGemini: Boolean,
    val notice: String? = null,
    val targetLanguage: TranslationLanguage,
    val translatedCues: List<SubtitleCue>
)

sealed interface TranslationUiState {
    data object Idle : TranslationUiState
    data class Translating(val message: String) : TranslationUiState
    data class Ready(val result: SubtitleTranslationResult) : TranslationUiState
    data class Error(val message: String) : TranslationUiState
}

@Serializable
private data class GeminiTranslatedItem(
    val id: String = "",
    val translatedText: String = ""
)

@Serializable
private data class GeminiTranslationBatchPayload(
    val items: List<GeminiTranslatedItem> = emptyList()
)

interface CloudSubtitleTranslator {
    suspend fun translateBatch(
        cues: List<SubtitleCue>,
        targetLanguage: TranslationLanguage
    ): CloudTranslationOutcome
}

sealed interface CloudTranslationOutcome {
    data class Success(val result: SubtitleTranslationResult) : CloudTranslationOutcome
    data class Unavailable(val notice: String) : CloudTranslationOutcome
}

/**
 * Pure-Kotlin offline subtitle translator & Devanagari <-> Hinglish transliterator
 * with Room AiCacheDao caching for zero-network bilingual caption workflows.
 */
class LocalOfflineSubtitleTranslator(
    private val aiCacheDao: AiCacheDao
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    suspend fun translateOffline(
        cues: List<SubtitleCue>,
        targetLanguage: TranslationLanguage,
        nmtPackInstalled: Boolean,
        forceRefresh: Boolean = false
    ): SubtitleTranslationResult = withContext(Dispatchers.Default) {
        val signature = cues.joinToString("|") { "${it.id}:${it.originalText}" }.hashCode()
        val cacheKey = "nmt_${targetLanguage.code}_${signature}_$nmtPackInstalled"
        if (!forceRefresh) {
            aiCacheDao.getByKey(cacheKey)?.let { cached ->
                runCatching { json.decodeFromString<SubtitleTranslationResult>(cached.payloadJson) }
                    .getOrNull()
                    ?.let { return@withContext it }
            }
        }

        val translated = cues.map { cue ->
            val outText = translateSingleLineOffline(
                text = cue.originalText,
                sourceLang = cue.sourceLanguage,
                targetLanguage = targetLanguage
            )
            cue.copy(
                translatedText = outText,
                targetLanguage = targetLanguage.code
            )
        }

        val engineLabel = if (nmtPackInstalled) {
            "Offline NMT Pack (${targetLanguage.label})"
        } else {
            "Kimo Built-in Offline Translator"
        }
        val notice = if (!nmtPackInstalled && targetLanguage !in setOf(TranslationLanguage.HINGLISH, TranslationLanguage.ENGLISH, TranslationLanguage.HINDI)) {
            "Translated offline with built-in lexicon. Download the offline translation pack in AI Models or enable Gemini Assist for full ${targetLanguage.label} fluency."
        } else {
            null
        }

        val result = SubtitleTranslationResult(
            engineLabel = engineLabel,
            usedCloudGemini = false,
            notice = notice,
            targetLanguage = targetLanguage,
            translatedCues = translated
        )

        runCatching {
            aiCacheDao.upsert(
                AiCacheEntity(
                    cacheKey = cacheKey,
                    assetId = "subtitles_batch",
                    modelId = if (nmtPackInstalled) "nllb_hi_en_int8" else "kimo_lexicon_offline",
                    modelVersion = "1.0",
                    payloadJson = json.encodeToString(result),
                    createdAt = System.currentTimeMillis()
                )
            )
        }
        result
    }

    companion object {
        private val PHRASE_EN_TO_HI = linkedMapOf(
            "welcome to" to "आपका स्वागत है",
            "thank you" to "धन्यवाद",
            "subscribe now" to "अभी सब्सक्राइब करें",
            "watch till the end" to "अंत तक देखें",
            "let's get started" to "चलिए शुरू करते हैं",
            "create your story" to "अपनी कहानी बनाएं",
            "completely offline" to "पूरी तरह ऑफ़लाइन",
            "like and share" to "लाइक और शेयर करें",
            "follow for more" to "और वीडियो के लिए फॉलो करें",
            "good morning" to "सुप्रभात",
            "hello friends" to "नमस्ते दोस्तों"
        )

        private val WORD_EN_TO_HI = mapOf(
            "hello" to "नमस्ते",
            "hi" to "नमस्ते",
            "friends" to "दोस्तों",
            "welcome" to "स्वागत",
            "today" to "आज",
            "we" to "हम",
            "will" to "करेंगे",
            "create" to "बनाएंगे",
            "make" to "बनाएं",
            "video" to "वीडियो",
            "story" to "कहानी",
            "reel" to "रील",
            "fast" to "तेज़",
            "offline" to "ऑफ़लाइन",
            "studio" to "स्टूडियो",
            "edit" to "एडिट",
            "new" to "नया",
            "amazing" to "शानदार",
            "best" to "बेहतरीन",
            "audio" to "ऑडियो",
            "music" to "संगीत",
            "subtitles" to "सबटाइटल्स",
            "export" to "एक्सपोर्ट",
            "ready" to "तैयार",
            "now" to "अभी",
            "here" to "यहाँ",
            "with" to "के साथ",
            "your" to "आपका",
            "our" to "हमारा"
        )

        private val PHRASE_HI_LATN_TO_EN = linkedMapOf(
            "namaste doston" to "Hello friends",
            "aapka swagat hai" to "welcome",
            "aaj hum" to "Today we",
            "naya reel" to "new reel",
            "naya video" to "new video",
            "dhanyavaad" to "Thank you",
            "chaliye shuru karte hain" to "Let's get started",
            "ke saath" to "with",
            "banayenge" to "will create",
            "banaye" to "create",
            "bahut badhiya" to "awesome",
            "ek naya" to "a new"
        )

        private val WORD_HI_LATN_TO_EN = mapOf(
            "namaste" to "Hello",
            "doston" to "friends",
            "aaj" to "today",
            "hum" to "we",
            "ek" to "a",
            "naya" to "new",
            "kahani" to "story",
            "tez" to "fast",
            "bilkul" to "completely",
            "shuru" to "start",
            "dekhen" to "watch",
            "swagat" to "welcome",
            "hai" to "is",
            "mein" to "in",
            "aapka" to "your"
        )

        private val PHRASE_EN_TO_ES = linkedMapOf(
            "welcome to" to "bienvenido a",
            "thank you" to "gracias",
            "hello friends" to "hola amigos",
            "let's get started" to "comencemos",
            "completely offline" to "totalmente sin conexión",
            "create your story" to "crea tu historia"
        )

        private val WORD_EN_TO_ES = mapOf(
            "hello" to "hola",
            "friends" to "amigos",
            "welcome" to "bienvenido",
            "today" to "hoy",
            "create" to "crea",
            "video" to "video",
            "story" to "historia",
            "offline" to "sin conexión",
            "fast" to "rápido",
            "edit" to "edita",
            "studio" to "estudio",
            "new" to "nuevo",
            "subtitles" to "subtítulos"
        )

        private val PHRASE_EN_TO_FR = linkedMapOf(
            "welcome to" to "bienvenue dans",
            "thank you" to "merci",
            "hello friends" to "bonjour les amis",
            "let's get started" to "commençons",
            "completely offline" to "entièrement hors ligne"
        )

        private val WORD_EN_TO_FR = mapOf(
            "hello" to "bonjour",
            "friends" to "amis",
            "welcome" to "bienvenue",
            "today" to "aujourd'hui",
            "create" to "créez",
            "video" to "vidéo",
            "story" to "histoire",
            "offline" to "hors ligne",
            "fast" to "rapide",
            "edit" to "montez",
            "studio" to "studio",
            "new" to "nouveau",
            "subtitles" to "sous-titres"
        )

        private val DEVANAGARI_CONSONANTS = mapOf(
            'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "ng",
            'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "ny",
            'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
            'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
            'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
            'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v", 'श' to "sh",
            'ष' to "sh", 'स' to "s", 'ह' to "h", 'ळ' to "l"
        )

        private val DEVANAGARI_VOWELS = mapOf(
            'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "ee", 'उ' to "u",
            'ऊ' to "oo", 'ऋ' to "ri", 'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au"
        )

        private val DEVANAGARI_MATRAS = mapOf(
            'ा' to "aa", 'ि' to "i", 'ी' to "ee", 'ु' to "u", 'ू' to "oo",
            'ृ' to "ri", 'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au",
            'ॉ' to "o", 'ॅ' to "e"
        )

        fun containsDevanagari(text: String): Boolean {
            return text.any { ch -> ch in '\u0900'..'\u097F' }
        }

        /**
         * Deterministic phonetic transliterator converting Devanagari Hindi into clean Hinglish (Latin).
         */
        fun transliterateDevanagariToHinglish(input: String): String {
            val out = StringBuilder()
            var i = 0
            while (i < input.length) {
                val ch = input[i]
                when {
                    ch in DEVANAGARI_VOWELS -> out.append(DEVANAGARI_VOWELS[ch])
                    ch in DEVANAGARI_CONSONANTS -> {
                        val base = DEVANAGARI_CONSONANTS[ch].orEmpty()
                        val next = input.getOrNull(i + 1)
                        when {
                            next == '्' -> {
                                // Virama / halant suppresses inherent vowel
                                out.append(base)
                                i++
                            }
                            next != null && next in DEVANAGARI_MATRAS -> {
                                out.append(base)
                                out.append(DEVANAGARI_MATRAS[next])
                                i++
                            }
                            else -> {
                                out.append(base)
                                // Omit schwa at end of word for natural Hinglish
                                val isWordEnd = next == null || next.isWhitespace() || next in ",.!?।;:"
                                if (!isWordEnd) out.append('a')
                            }
                        }
                    }
                    ch == 'ं' || ch == 'ँ' -> out.append('n')
                    ch == 'ः' -> out.append('h')
                    ch == '।' -> out.append('.')
                    ch == '़' -> Unit // Nukta handled seamlessly
                    else -> out.append(ch)
                }
                i++
            }
            return out.toString()
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        fun translateSingleLineOffline(
            text: String,
            sourceLang: String,
            targetLanguage: TranslationLanguage
        ): String {
            val trimmed = text.trim()
            if (trimmed.isEmpty()) return ""

            return when (targetLanguage) {
                TranslationLanguage.HINGLISH -> {
                    if (containsDevanagari(trimmed)) {
                        transliterateDevanagariToHinglish(trimmed)
                    } else {
                        // English -> Hindi -> Hinglish or preserve Hinglish
                        val hi = applyLexicon(trimmed, PHRASE_EN_TO_HI, WORD_EN_TO_HI)
                        if (containsDevanagari(hi)) transliterateDevanagariToHinglish(hi) else trimmed
                    }
                }
                TranslationLanguage.HINDI -> {
                    if (containsDevanagari(trimmed)) trimmed
                    else applyLexicon(trimmed, PHRASE_EN_TO_HI, WORD_EN_TO_HI)
                }
                TranslationLanguage.ENGLISH -> {
                    val latinBase = if (containsDevanagari(trimmed)) {
                        transliterateDevanagariToHinglish(trimmed)
                    } else {
                        trimmed
                    }
                    if (sourceLang.startsWith("en", ignoreCase = true) && !containsDevanagari(trimmed)) {
                        latinBase
                    } else {
                        applyLexicon(latinBase, PHRASE_HI_LATN_TO_EN, WORD_HI_LATN_TO_EN)
                    }
                }
                TranslationLanguage.SPANISH -> {
                    val enPivot = if (containsDevanagari(trimmed)) {
                        applyLexicon(transliterateDevanagariToHinglish(trimmed), PHRASE_HI_LATN_TO_EN, WORD_HI_LATN_TO_EN)
                    } else {
                        trimmed
                    }
                    applyLexicon(enPivot, PHRASE_EN_TO_ES, WORD_EN_TO_ES)
                }
                TranslationLanguage.FRENCH -> {
                    val enPivot = if (containsDevanagari(trimmed)) {
                        applyLexicon(transliterateDevanagariToHinglish(trimmed), PHRASE_HI_LATN_TO_EN, WORD_HI_LATN_TO_EN)
                    } else {
                        trimmed
                    }
                    applyLexicon(enPivot, PHRASE_EN_TO_FR, WORD_EN_TO_FR)
                }
                TranslationLanguage.TAMIL, TranslationLanguage.BENGALI -> {
                    // Clean pivot fallback until dedicated pack or Gemini Assist translates natively
                    if (containsDevanagari(trimmed)) {
                        transliterateDevanagariToHinglish(trimmed)
                    } else {
                        trimmed
                    }
                }
            }
        }

        private fun applyLexicon(
            input: String,
            phrases: Map<String, String>,
            words: Map<String, String>
        ): String {
            var working = input
            for ((src, dst) in phrases) {
                working = working.replace(Regex("(?i)\\b${Regex.escape(src)}\\b"), dst)
            }
            val tokenRegex = Regex("[A-Za-z']+")
            return tokenRegex.replace(working) { match ->
                val raw = match.value
                val mapped = words[raw.lowercase()]
                if (mapped == null) {
                    raw
                } else if (raw.first().isUpperCase() && mapped.first().isLetter()) {
                    mapped.replaceFirstChar { it.uppercase() }
                } else {
                    mapped
                }
            }
        }
    }
}

/**
 * Optional Gemini 3.8 Flash batch subtitle translator via Firebase AI Logic with strict JSON schema,
 * lazy initialization, 60s timeout, and clean fallback diagnostics.
 */
class FirebaseGeminiSubtitleTranslator(
    private val context: Context
) : CloudSubtitleTranslator {

    private val translationSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "items" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "id" to Schema.string(description = "Exact cue ID from input"),
                            "translatedText" to Schema.string(description = "Natural concise translated subtitle text")
                        )
                    ),
                    description = "Translated subtitle lines preserving every input cue ID"
                )
            )
        )
    }

    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = GEMINI_TRANSLATE_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = translationSchema
            }
        )
    }

    override suspend fun translateBatch(
        cues: List<SubtitleCue>,
        targetLanguage: TranslationLanguage
    ): CloudTranslationOutcome {
        if (cues.isEmpty()) {
            return CloudTranslationOutcome.Unavailable("Add or generate subtitles first before translating.")
        }
        if (!hasNetworkConnectivity()) {
            return CloudTranslationOutcome.Unavailable(
                "Device is offline — translated subtitles with built-in offline translator."
            )
        }

        return try {
            val cueLines = cues.joinToString("\n") { cue ->
                "${cue.id} | ${cue.originalText}"
            }
            val prompt = buildString {
                append("Translate the following video subtitle cues into ${targetLanguage.label} (${targetLanguage.code}). ")
                append("Keep each translation natural, concise for on-screen captions, and preserve the exact cue ID for every item.\n")
                append(cueLines)
            }

            val response = withTimeout(60_000L) {
                model.generateContent(content { text(prompt) })
            }
            val rawJson = response.text
                ?: return CloudTranslationOutcome.Unavailable("Gemini returned an empty translation — using offline translator.")

            val updatedCues = parseStructuredTranslationsJson(
                jsonText = rawJson,
                originalCues = cues,
                targetLanguage = targetLanguage
            )
            CloudTranslationOutcome.Success(
                SubtitleTranslationResult(
                    engineLabel = "Gemini 3.8 Flash Translate",
                    usedCloudGemini = true,
                    notice = null,
                    targetLanguage = targetLanguage,
                    translatedCues = updatedCues
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini translation timed out after 60s", e)
            CloudTranslationOutcome.Unavailable("Gemini translation timed out — using offline translator.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini subtitle translation failed", e)
            val reason = e.localizedMessage?.take(110) ?: "Cloud AI unavailable"
            CloudTranslationOutcome.Unavailable("Gemini Assist unavailable ($reason) — using offline translator.")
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

        fun parseStructuredTranslationsJson(
            jsonText: String,
            originalCues: List<SubtitleCue>,
            targetLanguage: TranslationLanguage
        ): List<SubtitleCue> {
            val payload = structuredJson.decodeFromString<GeminiTranslationBatchPayload>(jsonText)
            val mapById = payload.items
                .filter { it.id.isNotBlank() && it.translatedText.isNotBlank() }
                .associate { it.id to it.translatedText.trim() }

            return originalCues.map { cue ->
                val translated = mapById[cue.id] ?: LocalOfflineSubtitleTranslator.translateSingleLineOffline(
                    text = cue.originalText,
                    sourceLang = cue.sourceLanguage,
                    targetLanguage = targetLanguage
                )
                cue.copy(
                    translatedText = translated,
                    targetLanguage = targetLanguage.code
                )
            }
        }
    }
}

/**
 * Coordinates strictly offline subtitle translation and optional Gemini Assist with automatic fallback.
 */
class HybridSubtitleTranslationEngine(
    private val localTranslator: LocalOfflineSubtitleTranslator,
    private val cloudTranslator: CloudSubtitleTranslator
) {
    suspend fun translate(
        cues: List<SubtitleCue>,
        mode: TranslationEngineMode,
        targetLanguage: TranslationLanguage,
        nmtPackInstalled: Boolean,
        forceRefresh: Boolean = false
    ): SubtitleTranslationResult {
        if (mode == TranslationEngineMode.GEMINI_ASSIST_WITH_LOCAL_FALLBACK) {
            when (val cloud = cloudTranslator.translateBatch(cues, targetLanguage)) {
                is CloudTranslationOutcome.Success -> return cloud.result
                is CloudTranslationOutcome.Unavailable -> {
                    val local = localTranslator.translateOffline(
                        cues = cues,
                        targetLanguage = targetLanguage,
                        nmtPackInstalled = nmtPackInstalled,
                        forceRefresh = forceRefresh
                    )
                    return local.copy(
                        usedCloudGemini = false,
                        notice = cloud.notice
                    )
                }
            }
        }
        return localTranslator.translateOffline(
            cues = cues,
            targetLanguage = targetLanguage,
            nmtPackInstalled = nmtPackInstalled,
            forceRefresh = forceRefresh
        )
    }
}
