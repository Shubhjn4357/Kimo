package com.kimo.core.ai

import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.kimo.core.model.SubtitleCue
import com.kimo.core.motion.MotionPresetId
import com.kimo.core.motion.VisualEffectPresetId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val TAG = "KimoGeminiGateway"
const val PRIMARY_GEMINI_MODEL = "gemini-4-hydrogen"
const val FALLBACK_GEMINI_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

sealed interface GeminiGatewayOutcome<out T> {
    data class Success<T>(
        val data: T,
        val modelUsed: String
    ) : GeminiGatewayOutcome<T>

    data class Unavailable(
        val reason: String,
        val isOffline: Boolean = false
    ) : GeminiGatewayOutcome<Nothing>
}

@Serializable
data class DepthTypographySuggestion(
    val headline: String = "MAKE IT COUNT",
    val kicker: String = "STUDIO EDITION",
    val fontId: String = "anton",
    val revealStyle: String = "RISE_BEHIND",
    val primaryColorHex: String = "#FFFFFF",
    val accentColorHex: String = "#60A5FA",
    val verticalBias: Double = 0.28,
    val scaleFactor: Double = 1.0,
    val letterSpacingEm: Double = 0.04,
    val rationale: String = "Bold vertical headline framed cleanly behind the speaker."
)

@Serializable
data class CanvasAiEditPlan(
    val summary: String = "Applied balanced studio polish.",
    val applyDepthTypography: Boolean = false,
    val depthTypography: DepthTypographySuggestion? = null,
    val motionPreset: String = MotionPresetId.KEN_BURNS.name,
    val visualLook: String = "NONE",
    val enableVoiceDenoise: Boolean = true,
    val voiceDenoisePreset: String = "STUDIO_SPEECH",
    val captionStyleId: String = "hormozi",
    val targetSpeed: Double = 1.0,
    val exposureDelta: Double = 0.0,
    val contrastDelta: Double = 0.08,
    val saturationDelta: Double = 0.06,
    val warmthDelta: Double = 0.0
)

@Serializable
data class SmartClipAiSelectionItem(
    val assetId: String = "",
    val startSec: Double = 0.0,
    val endSec: Double = 6.0,
    val hookTitle: String = "Key Moment",
    val rationale: String = "High-energy speaking beat with strong framing.",
    val motionPreset: String = MotionPresetId.KEN_BURNS.name,
    val transitionType: String = "CROSS_DISSOLVE",
    val reframeTarget: String = "ACTIVE_SPEAKER"
)

@Serializable
data class SmartClipAiPlanPayload(
    val summary: String = "Gemini highlight montage ready.",
    val aspectRatioLabel: String = "9:16",
    val subtitleTemplateId: String = "hormozi",
    val introHeadline: String = "",
    val clips: List<SmartClipAiSelectionItem> = emptyList()
)

@Serializable
data class PolishedCaptionItem(
    val id: String = "",
    val text: String = "",
    val highlightWord: String = ""
)

@Serializable
data class CaptionPolishPayload(
    val summary: String = "Captions tightened for short-form clarity.",
    val items: List<PolishedCaptionItem> = emptyList()
)

@Serializable
data class GeneratedScriptScene(
    val section: String = "Hook",
    val durationSec: Int = 4,
    val voiceover: String = "",
    val onScreenTitle: String = ""
)

@Serializable
data class GeneratedScriptPayload(
    val title: String = "Creator Script",
    val hookHeadline: String = "WATCH THIS FIRST",
    val summary: String = "Structured short-form script built from your notes.",
    val fullScript: String = "",
    val scenes: List<GeneratedScriptScene> = emptyList()
)

@Serializable
data class BeatSyncCutPlan(
    val summary: String = "Snapped pacing and transitions to your audio beat drops.",
    val transitionType: String = "cross_dissolve",
    val transitionDurationMs: Int = 360,
    val primaryDropSec: Double = 1.2,
    val speedRampStyle: String = "PULSE_DROP",
    val motionPreset: String = MotionPresetId.KEN_BURNS.name,
    val accentBeatSecs: List<Double> = emptyList(),
    val depthTitleStartSec: Double = 0.25
)

@Serializable
data class PunchInBrollSuggestion(
    val timeSec: Double = 1.5,
    val durationSec: Double = 1.6,
    val actionType: String = "PUNCH_IN",
    val zoomScale: Double = 1.14,
    val calloutText: String = "",
    val brollAssetId: String = "",
    val rationale: String = "Emphasizes key spoken hook."
)

@Serializable
data class BrollPunchInPlan(
    val summary: String = "Added dynamic punch-ins and editorial callouts on key beats.",
    val items: List<PunchInBrollSuggestion> = emptyList()
)

@Serializable
data class CoverHookSuggestionsPayload(
    val hooks: List<String> = emptyList()
)

/**
 * Unified Firebase AI Logic gateway for Kimo Editor.
 * - Primary model: `gemini-4-hydrogen` with `ThinkingLevel.LOW`
 * - Automatic split-timeout failover: `gemini-3.5-flash-lite` with `ThinkingLevel.MINIMAL`
 * - Uses `generateContentStream()` for low TTFT and live UI progress signals.
 * - Evaluates `Firebase.ai` lazily and never fails over on 400/401/403 or coroutine cancellation.
 */
class KimoGeminiGateway(
    private val context: Context
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun hasNetworkConnectivity(): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(false)
    }

    /**
     * Streams a structured JSON response using `gemini-4-hydrogen` (ThinkingLevel.LOW)
     * with automatic split-timeout failover to `gemini-3.5-flash-lite` (ThinkingLevel.MINIMAL)
     * on transient timeouts, 429 quota, or 503/504 overload errors.
     */
    suspend fun streamStructuredJson(
        schema: Schema,
        requestContent: Content,
        maxOutputTokens: Int = 4096,
        temperature: Float? = null,
        onStatusUpdate: ((String) -> Unit)? = null
    ): GeminiGatewayOutcome<String> {
        if (!hasNetworkConnectivity()) {
            return GeminiGatewayOutcome.Unavailable(
                reason = "Device is offline.",
                isOffline = true
            )
        }

        val primaryModel = createModel(
            modelName = PRIMARY_GEMINI_MODEL,
            thinkingLevel = ThinkingLevel.LOW,
            schema = schema,
            maxOutputTokens = maxOutputTokens,
            temperature = temperature
        )
        val fallbackModel = createModel(
            modelName = FALLBACK_GEMINI_MODEL,
            thinkingLevel = ThinkingLevel.MINIMAL,
            schema = schema,
            maxOutputTokens = maxOutputTokens,
            temperature = temperature
        )

        var usedFallback = false
        return try {
            val raw = try {
                onStatusUpdate?.invoke("Gemini is analyzing your scene…")
                withTimeout(PRIMARY_TIMEOUT_MS) {
                    collectStreamedText(primaryModel, requestContent, onStatusUpdate)
                }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                usedFallback = true
                Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to $FALLBACK_GEMINI_MODEL")
                onStatusUpdate?.invoke("Switching to fast Gemini model…")
                withTimeout(FALLBACK_TIMEOUT_MS) {
                    collectStreamedText(fallbackModel, requestContent, onStatusUpdate)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isTransientAiFailure(e)) {
                    currentCoroutineContext().ensureActive()
                    usedFallback = true
                    Log.w(TAG, "Primary model hit transient error; failing over to $FALLBACK_GEMINI_MODEL", e)
                    onStatusUpdate?.invoke("Switching to fast Gemini model…")
                    withTimeout(FALLBACK_TIMEOUT_MS) {
                        collectStreamedText(fallbackModel, requestContent, onStatusUpdate)
                    }
                } else {
                    throw e
                }
            }

            if (raw.isBlank()) {
                GeminiGatewayOutcome.Unavailable("Gemini returned an empty response.")
            } else {
                GeminiGatewayOutcome.Success(
                    data = raw,
                    modelUsed = if (usedFallback) FALLBACK_GEMINI_MODEL else PRIMARY_GEMINI_MODEL
                )
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini request timed out across primary and fallback models", e)
            GeminiGatewayOutcome.Unavailable("Gemini timed out — try again or continue locally.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI Logic request failed", e)
            val detail = e.localizedMessage?.take(120) ?: "Cloud AI unavailable"
            GeminiGatewayOutcome.Unavailable(detail)
        }
    }

    private fun createModel(
        modelName: String,
        thinkingLevel: ThinkingLevel,
        schema: Schema,
        maxOutputTokens: Int,
        temperature: Float?
    ): GenerativeModel {
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                this.maxOutputTokens = maxOutputTokens
                if (temperature != null) {
                    this.temperature = temperature
                }
                thinkingConfig = thinkingConfig {
                    this.thinkingLevel = thinkingLevel
                }
            }
        )
    }

    private suspend fun collectStreamedText(
        model: GenerativeModel,
        requestContent: Content,
        onStatusUpdate: ((String) -> Unit)?
    ): String {
        val builder = StringBuilder()
        var chunkCount = 0
        model.generateContentStream(requestContent).collect { chunk ->
            val piece = chunk.text
            if (!piece.isNullOrEmpty()) {
                builder.append(piece)
                chunkCount++
                if (chunkCount == 1) {
                    onStatusUpdate?.invoke("Streaming Gemini creative plan…")
                }
            }
        }
        return builder.toString().trim()
    }

    // -------------------------------------------------------------------------
    // 1. One-Tap AI Edit Director on Video Canvas
    // -------------------------------------------------------------------------

    private val depthTypographySchema by lazy {
        Schema.obj(
            properties = mapOf(
                "headline" to Schema.string(description = "Punchy 1-3 word uppercase headline placed behind subject"),
                "kicker" to Schema.string(description = "Short 2-3 word editorial kicker above headline"),
                "fontId" to Schema.enumeration(
                    values = listOf("anton", "oswald", "syne", "playfair_display", "bebas_neue"),
                    description = "Bundled editorial font ID"
                ),
                "revealStyle" to Schema.enumeration(
                    values = listOf("RISE_BEHIND", "SPLIT_HORIZON", "KINETIC_ZOOM", "MASKED_SLIDE"),
                    description = "Behind-subject typography animation reveal style"
                ),
                "primaryColorHex" to Schema.string(description = "Primary headline hex color e.g. #FFFFFF or #FDE047"),
                "accentColorHex" to Schema.string(description = "Accent kicker/glow hex color e.g. #60A5FA"),
                "verticalBias" to Schema.double(description = "Vertical position 0.16 top to 0.58 middle"),
                "scaleFactor" to Schema.double(description = "Headline scale 0.85 to 1.35"),
                "letterSpacingEm" to Schema.double(description = "Letter spacing in em -0.02 to 0.14"),
                "rationale" to Schema.string(description = "One-sentence explanation of visual pairing")
            )
        )
    }

    private val canvasEditSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "summary" to Schema.string(description = "Concise 1-sentence description of the applied AI edit"),
                "applyDepthTypography" to Schema.boolean(description = "Whether to enable behind-subject cutout typography"),
                "depthTypography" to depthTypographySchema,
                "motionPreset" to Schema.enumeration(
                    values = MotionPresetId.entries.map { it.name },
                    description = "Recommended camera motion preset"
                ),
                "visualLook" to Schema.enumeration(
                    values = listOf("NONE") + VisualEffectPresetId.entries.map { it.name },
                    description = "Color look preset or NONE"
                ),
                "enableVoiceDenoise" to Schema.boolean(description = "Enable studio voice denoise"),
                "voiceDenoisePreset" to Schema.enumeration(
                    values = listOf("LIGHT", "STUDIO_SPEECH", "MAX_CROWD_CUT"),
                    description = "Voice denoise preset"
                ),
                "captionStyleId" to Schema.enumeration(
                    values = listOf("hormozi", "minimal", "neon", "cinema_sub", "editorial_serif", "newspaper_cutout"),
                    description = "Recommended caption style"
                ),
                "targetSpeed" to Schema.double(description = "Playback speed multiplier 0.75 to 1.35"),
                "exposureDelta" to Schema.double(description = "Exposure tweak -0.2 to 0.25"),
                "contrastDelta" to Schema.double(description = "Contrast tweak -0.15 to 0.30"),
                "saturationDelta" to Schema.double(description = "Saturation tweak -0.25 to 0.30"),
                "warmthDelta" to Schema.double(description = "Warmth tweak -0.25 to 0.25")
            )
        )
    }

    suspend fun planCanvasAiEdit(
        prompt: String,
        projectName: String,
        durationSec: Double,
        existingSubtitleSample: String,
        previewFrames: List<Bitmap>,
        onStatusUpdate: ((String) -> Unit)? = null
    ): GeminiGatewayOutcome<CanvasAiEditPlan> {
        val instruction = buildString {
            append("You are Kimo Editor's One-Tap AI Edit Director. ")
            append("Creator request: \"$prompt\". ")
            append("Project: \"$projectName\" (${String.format("%.1f", durationSec)}s vertical/mobile edit). ")
            if (existingSubtitleSample.isNotBlank()) {
                append("Spoken context: \"${existingSubtitleSample.take(280)}\". ")
            }
            append("Return a cohesive, tasteful studio edit plan: color tweaks, motion preset, voice denoise, caption look, ")
            append("and behind-subject cutout typography whenever the prompt mentions title, hook, cutout, typography, editorial, or opener.")
        }
        val req = content {
            text(instruction)
            previewFrames.take(2).forEach { image(it) }
        }
        val outcome = streamStructuredJson(
            schema = canvasEditSchema,
            requestContent = req,
            maxOutputTokens = 4096,
            onStatusUpdate = onStatusUpdate
        )
        return when (outcome) {
            is GeminiGatewayOutcome.Success -> runCatching {
                GeminiGatewayOutcome.Success(
                    data = json.decodeFromString<CanvasAiEditPlan>(outcome.data),
                    modelUsed = outcome.modelUsed
                )
            }.getOrElse {
                Log.e(TAG, "Failed to parse CanvasAiEditPlan JSON", it)
                GeminiGatewayOutcome.Unavailable("Could not parse AI Edit plan.")
            }
            is GeminiGatewayOutcome.Unavailable -> outcome
        }
    }

    // -------------------------------------------------------------------------
    // 2. Behind-Subject Typography & Template Styler
    // -------------------------------------------------------------------------

    suspend fun styleBehindSubjectTypography(
        topicOrNotes: String,
        currentHeadline: String,
        previewFrame: Bitmap?,
        onStatusUpdate: ((String) -> Unit)? = null
    ): GeminiGatewayOutcome<DepthTypographySuggestion> {
        val instruction = buildString {
            append("You are an editorial motion designer specializing in behind-subject typography cutouts for 9:16 reels. ")
            if (topicOrNotes.isNotBlank()) {
                append("Video context or creator note: \"${topicOrNotes.take(300)}\". ")
            }
            if (currentHeadline.isNotBlank()) {
                append("Current headline: \"$currentHeadline\". ")
            }
            append("Design a clean 1-3 word uppercase headline that sits boldly behind the subject's head/shoulders, ")
            append("pick the best bundled display font (anton, oswald, syne, playfair_display, bebas_neue), ")
            append("choose a reveal animation (RISE_BEHIND, SPLIT_HORIZON, KINETIC_ZOOM, MASKED_SLIDE), ")
            append("and pick high-contrast colors that harmonize with the frame.")
        }
        val req = content {
            text(instruction)
            if (previewFrame != null) image(previewFrame)
        }
        val outcome = streamStructuredJson(
            schema = depthTypographySchema,
            requestContent = req,
            maxOutputTokens = 2048,
            onStatusUpdate = onStatusUpdate
        )
        return when (outcome) {
            is GeminiGatewayOutcome.Success -> runCatching {
                GeminiGatewayOutcome.Success(
                    data = json.decodeFromString<DepthTypographySuggestion>(outcome.data),
                    modelUsed = outcome.modelUsed
                )
            }.getOrElse {
                Log.e(TAG, "Failed to parse DepthTypographySuggestion JSON", it)
                GeminiGatewayOutcome.Unavailable("Could not parse typography suggestion.")
            }
            is GeminiGatewayOutcome.Unavailable -> outcome
        }
    }

    // -------------------------------------------------------------------------
    // 3. Smart Clip Studio Highlight & Montage Planner
    // -------------------------------------------------------------------------

    private val smartClipPlanSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "summary" to Schema.string(description = "1-2 sentence montage summary explaining hook & pacing"),
                "aspectRatioLabel" to Schema.enumeration(
                    values = listOf("9:16", "16:9", "1:1", "4:5"),
                    description = "Target aspect ratio"
                ),
                "subtitleTemplateId" to Schema.enumeration(
                    values = listOf("hormozi", "minimal", "neon", "cinema_sub", "podcast", "tiktok"),
                    description = "Subtitle preset ID"
                ),
                "introHeadline" to Schema.string(description = "Short 2-3 word behind-subject opening hook title"),
                "clips" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "assetId" to Schema.string(description = "Exact source assetId from provided candidate list"),
                            "startSec" to Schema.double(description = "Segment start in seconds"),
                            "endSec" to Schema.double(description = "Segment end in seconds"),
                            "hookTitle" to Schema.string(description = "3-5 word clip highlight title"),
                            "rationale" to Schema.string(description = "Short reason why this moment hooks viewers"),
                            "motionPreset" to Schema.enumeration(
                                values = MotionPresetId.entries.map { it.name },
                                description = "Motion preset for this cut"
                            ),
                            "transitionType" to Schema.enumeration(
                                values = listOf("NONE", "CROSS_DISSOLVE", "FADE_BLACK", "SMOOTH_CUT"),
                                description = "Transition into this cut"
                            ),
                            "reframeTarget" to Schema.enumeration(
                                values = listOf("FACE_CENTERED", "PERSON_CENTERED", "ACTIVE_SPEAKER", "CENTER"),
                                description = "Smart framing target"
                            )
                        )
                    ),
                    description = "Ordered list of 1 to 6 best highlight segments"
                )
            )
        )
    }

    suspend fun planSmartClipHighlights(
        prompt: String,
        candidateSummaryLines: String,
        onStatusUpdate: ((String) -> Unit)? = null
    ): GeminiGatewayOutcome<SmartClipAiPlanPayload> {
        val instruction = buildString {
            append("You are Kimo Smart Clip Studio's AI Montage Director. ")
            append("Creator goal: \"$prompt\". ")
            append("Pick and sequence the strongest 1-6 non-overlapping highlight segments ONLY from the provided assetIds and time bounds below. ")
            append("Give each clip a crisp hookTitle and rationale, plus a 2-3 word behind-subject introHeadline.\n")
            append("CANDIDATES:\n")
            append(candidateSummaryLines.take(3600))
        }
        val outcome = streamStructuredJson(
            schema = smartClipPlanSchema,
            requestContent = content { text(instruction) },
            maxOutputTokens = 6144,
            onStatusUpdate = onStatusUpdate
        )
        return when (outcome) {
            is GeminiGatewayOutcome.Success -> runCatching {
                GeminiGatewayOutcome.Success(
                    data = json.decodeFromString<SmartClipAiPlanPayload>(outcome.data),
                    modelUsed = outcome.modelUsed
                )
            }.getOrElse {
                Log.e(TAG, "Failed to parse SmartClipAiPlanPayload JSON", it)
                GeminiGatewayOutcome.Unavailable("Could not parse Smart Clip montage plan.")
            }
            is GeminiGatewayOutcome.Unavailable -> outcome
        }
    }

    // -------------------------------------------------------------------------
    // 4. Caption Polish & Script Generation
    // -------------------------------------------------------------------------

    private val captionPolishSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "summary" to Schema.string(description = "One-line summary of improvements"),
                "items" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "id" to Schema.string(description = "Exact input cue ID"),
                            "text" to Schema.string(description = "Clean, punchy caption line (max 8 words, no filler ums/uhs)"),
                            "highlightWord" to Schema.string(description = "Single strongest emphasis word in this line")
                        )
                    ),
                    description = "Polished captions preserving every input cue ID"
                )
            )
        )
    }

    private val scriptGeneratorSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "title" to Schema.string(description = "Short project title (3-6 words)"),
                "hookHeadline" to Schema.string(description = "2-3 word uppercase behind-subject hook title"),
                "summary" to Schema.string(description = "One-sentence pacing overview"),
                "fullScript" to Schema.string(description = "Ready-to-read teleprompter script combining the notes naturally"),
                "scenes" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "section" to Schema.string(description = "Hook, Value, Proof, or CTA"),
                            "durationSec" to Schema.integer(description = "Estimated duration in seconds"),
                            "voiceover" to Schema.string(description = "Spoken line for this beat"),
                            "onScreenTitle" to Schema.string(description = "Short 2-4 word visual text cue")
                        )
                    ),
                    description = "3 to 5 tightly paced vertical video beats"
                )
            )
        )
    }

    suspend fun polishCaptions(
        cues: List<SubtitleCue>,
        toneHint: String = "punchy short-form creator",
        onStatusUpdate: ((String) -> Unit)? = null
    ): GeminiGatewayOutcome<CaptionPolishPayload> {
        if (cues.isEmpty()) {
            return GeminiGatewayOutcome.Unavailable("Add captions first before polishing.")
        }
        val lines = cues.take(40).joinToString("\n") { "${it.id} | ${it.originalText}" }
        val instruction = buildString {
            append("Polish these video captions for readability and retention ($toneHint). ")
            append("Remove filler words (um, uh, like), fix punctuation and casing, keep meaning faithful, ")
            append("limit each cue to <= 8 words, and preserve every exact cue ID.\n")
            append(lines)
        }
        val outcome = streamStructuredJson(
            schema = captionPolishSchema,
            requestContent = content { text(instruction) },
            maxOutputTokens = 6144,
            onStatusUpdate = onStatusUpdate
        )
        return when (outcome) {
            is GeminiGatewayOutcome.Success -> runCatching {
                GeminiGatewayOutcome.Success(
                    data = json.decodeFromString<CaptionPolishPayload>(outcome.data),
                    modelUsed = outcome.modelUsed
                )
            }.getOrElse {
                Log.e(TAG, "Failed to parse CaptionPolishPayload JSON", it)
                GeminiGatewayOutcome.Unavailable("Could not parse polished captions.")
            }
            is GeminiGatewayOutcome.Unavailable -> outcome
        }
    }

    suspend fun generateScriptFromNotes(
        notes: List<String>,
        targetDurationSec: Int = 30,
        onStatusUpdate: ((String) -> Unit)? = null
    ): GeminiGatewayOutcome<GeneratedScriptPayload> {
        val mergedNotes = notes.filter { it.isNotBlank() }.take(12).mapIndexed { i, n ->
            "Note ${i + 1}: ${n.trim().take(280)}"
        }.joinToString("\n")
        if (mergedNotes.isBlank()) {
            return GeminiGatewayOutcome.Unavailable("Select at least one note with text.")
        }
        val instruction = buildString {
            append("Turn these creator sticky notes into a crisp ~${targetDurationSec}s vertical video script ")
            append("with a thumb-stopping 3-second hook, tight spoken pacing, a 2-3 word behind-subject hookHeadline, ")
            append("and clean scene beats.\n")
            append(mergedNotes)
        }
        val outcome = streamStructuredJson(
            schema = scriptGeneratorSchema,
            requestContent = content { text(instruction) },
            maxOutputTokens = 4096,
            onStatusUpdate = onStatusUpdate
        )
        return when (outcome) {
            is GeminiGatewayOutcome.Success -> runCatching {
                GeminiGatewayOutcome.Success(
                    data = json.decodeFromString<GeneratedScriptPayload>(outcome.data),
                    modelUsed = outcome.modelUsed
                )
            }.getOrElse {
                Log.e(TAG, "Failed to parse GeneratedScriptPayload JSON", it)
                GeminiGatewayOutcome.Unavailable("Could not parse generated script.")
            }
            is GeminiGatewayOutcome.Unavailable -> outcome
        }
    }

    // -------------------------------------------------------------------------
    // 5. AI Beat-Sync & Auto-Pacing Planner
    // -------------------------------------------------------------------------

    private val beatSyncPlanSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "summary" to Schema.string(description = "One-sentence explanation of how cuts and energy were synced to beats"),
                "transitionType" to Schema.enumeration(
                    values = listOf("cross_dissolve", "zoom_in", "slide_left", "flash", "whip_pan"),
                    description = "Best transition style for the beat energy"
                ),
                "transitionDurationMs" to Schema.integer(description = "Transition duration in ms (180 to 520)"),
                "primaryDropSec" to Schema.double(description = "Main energy drop timestamp in seconds"),
                "speedRampStyle" to Schema.enumeration(
                    values = listOf("PULSE_DROP", "SMOOTH_SURGE", "HERO_SLOWMO", "NONE"),
                    description = "Speed ramp energy curve to pair with the beat"
                ),
                "motionPreset" to Schema.enumeration(
                    values = MotionPresetId.entries.map { it.name },
                    description = "Camera motion preset aligned with the tempo"
                ),
                "accentBeatSecs" to Schema.array(
                    items = Schema.double(description = "Key beat drop timestamp in seconds"),
                    description = "Up to 6 strongest beat drop moments to accent"
                ),
                "depthTitleStartSec" to Schema.double(description = "Best timestamp in seconds to trigger the behind-subject title reveal")
            )
        )
    }

    suspend fun planBeatSyncedEdit(
        beatTimesSec: List<Double>,
        totalDurationSec: Double,
        clipCount: Int,
        projectName: String,
        onStatusUpdate: ((String) -> Unit)? = null
    ): GeminiGatewayOutcome<BeatSyncCutPlan> {
        val beatList = beatTimesSec.take(32).joinToString(", ") { String.format("%.2fs", it) }
        val instruction = buildString {
            append("You are Kimo Editor's AI Beat-Sync & Pacing Director. ")
            append("Project: \"$projectName\" (${String.format("%.1f", totalDurationSec)}s across $clipCount clip(s)). ")
            append("Detected audio beat timestamps: [$beatList]. ")
            append("Pick the strongest drop moments, a crisp transition style and duration, a tasteful speedRampStyle, ")
            append("a motionPreset that matches the rhythm, and the ideal depthTitleStartSec right before or on the first punchy beat.")
        }
        val outcome = streamStructuredJson(
            schema = beatSyncPlanSchema,
            requestContent = content { text(instruction) },
            maxOutputTokens = 2048,
            onStatusUpdate = onStatusUpdate
        )
        return when (outcome) {
            is GeminiGatewayOutcome.Success -> runCatching {
                GeminiGatewayOutcome.Success(
                    data = json.decodeFromString<BeatSyncCutPlan>(outcome.data),
                    modelUsed = outcome.modelUsed
                )
            }.getOrElse {
                Log.e(TAG, "Failed to parse BeatSyncCutPlan JSON", it)
                GeminiGatewayOutcome.Unavailable("Could not parse Beat-Sync pacing plan.")
            }
            is GeminiGatewayOutcome.Unavailable -> outcome
        }
    }

    // -------------------------------------------------------------------------
    // 6. Smart AI B-Roll & Punch-In Director
    // -------------------------------------------------------------------------

    private val brollPunchInSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "summary" to Schema.string(description = "One-sentence overview of inserted punch-ins, callouts, and B-roll"),
                "items" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "timeSec" to Schema.double(description = "Timeline start time in seconds"),
                            "durationSec" to Schema.double(description = "Duration in seconds (1.0 to 3.0)"),
                            "actionType" to Schema.enumeration(
                                values = listOf("PUNCH_IN", "CALLOUT", "BROLL_CUTAWAY"),
                                description = "PUNCH_IN zooms main clip subtly; CALLOUT adds a punchy text overlay; BROLL_CUTAWAY overlays an unused library clip"
                            ),
                            "zoomScale" to Schema.double(description = "Zoom multiplier for PUNCH_IN (1.08 to 1.22)"),
                            "calloutText" to Schema.string(description = "2-4 word crisp uppercase callout text if CALLOUT, else empty"),
                            "brollAssetId" to Schema.string(description = "Exact assetId from available B-roll list if BROLL_CUTAWAY, else empty"),
                            "rationale" to Schema.string(description = "Short reason this emphasis boosts retention")
                        )
                    ),
                    description = "2 to 5 well-spaced retention moments across the timeline"
                )
            )
        )
    }

    suspend fun planPunchInsAndCallouts(
        cues: List<SubtitleCue>,
        notes: String,
        totalDurationSec: Double,
        availableBrollAssets: List<Pair<String, String>>,
        projectName: String,
        onStatusUpdate: ((String) -> Unit)? = null
    ): GeminiGatewayOutcome<BrollPunchInPlan> {
        val transcriptLines = cues.take(28).joinToString("\n") { cue ->
            "${String.format("%.1fs", cue.startUs / 1_000_000.0)}-${String.format("%.1fs", cue.endUs / 1_000_000.0)}: ${cue.originalText}"
        }
        val brollList = availableBrollAssets.take(8).joinToString(", ") { (id, name) -> "$id ($name)" }
        val instruction = buildString {
            append("You are Kimo Editor's Smart B-Roll & Punch-In Retention Director. ")
            append("Project: \"$projectName\" (duration ${String.format("%.1f", totalDurationSec)}s). ")
            if (transcriptLines.isNotBlank()) {
                append("Timed spoken cues:\n$transcriptLines\n")
            } else if (notes.isNotBlank()) {
                append("Creator notes: ${notes.take(320)}\n")
            }
            if (brollList.isNotBlank()) {
                append("Available unused B-roll assets you MAY reference for BROLL_CUTAWAY: $brollList\n")
            } else {
                append("No unused B-roll assets exist — focus on PUNCH_IN and CALLOUT moments.\n")
            }
            append("Plan 2 to 5 well-spaced moments within 0.4s..${String.format("%.1f", (totalDurationSec - 0.8).coerceAtLeast(1.5))}s ")
            append("that combine subtle 1.12x-1.18x PUNCH_IN zooms with crisp 2-4 word CALLOUTs (and BROLL_CUTAWAY only if assetIds were listed).")
        }
        val outcome = streamStructuredJson(
            schema = brollPunchInSchema,
            requestContent = content { text(instruction) },
            maxOutputTokens = 4096,
            onStatusUpdate = onStatusUpdate
        )
        return when (outcome) {
            is GeminiGatewayOutcome.Success -> runCatching {
                GeminiGatewayOutcome.Success(
                    data = json.decodeFromString<BrollPunchInPlan>(outcome.data),
                    modelUsed = outcome.modelUsed
                )
            }.getOrElse {
                Log.e(TAG, "Failed to parse BrollPunchInPlan JSON", it)
                GeminiGatewayOutcome.Unavailable("Could not parse B-Roll & Punch-In plan.")
            }
            is GeminiGatewayOutcome.Unavailable -> outcome
        }
    }

    // -------------------------------------------------------------------------
    // 7. Full Autonomous AI Video Director (Context + Motion + Assets + Audio)
    // -------------------------------------------------------------------------

    private val autonomousEditBlueprintSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "summary" to Schema.string(description = "One-sentence creator-friendly summary of the full autonomous edit"),
                "detectedTopic" to Schema.string(description = "2-4 word topic detected from video frames and speech"),
                "detectedMood" to Schema.string(description = "1-2 word emotional mood of the video"),
                "colorPresetId" to Schema.string(description = "Exact preset ID from the provided unified ColorGradingEngine catalog"),
                "colorIntensity" to Schema.double(description = "Color grade intensity from 0.45 to 0.95"),
                "cameraGpuFx" to Schema.enumeration(
                    values = listOf("NONE") + VisualEffectPresetId.entries.map { it.name },
                    description = "Optional shared Camera/Editor GPU visual effect"
                ),
                "cameraGpuFxIntensity" to Schema.double(description = "GPU FX intensity from 0.25 to 0.80"),
                "motionPreset" to Schema.enumeration(
                    values = MotionPresetId.entries.map { it.name },
                    description = "Primary camera motion preset tailored to the video motion intensity"
                ),
                "transitionType" to Schema.enumeration(
                    values = listOf("CROSS_DISSOLVE", "WHIP_PAN", "ZOOM_BURST", "FLASH_CUT", "SLIDE_LEFT"),
                    description = "Cut transition style synced to pacing and beats"
                ),
                "speedRampStyle" to Schema.enumeration(
                    values = listOf("PULSE_DROP", "SMOOTH_SURGE", "HERO_SLOWMO", "NONE"),
                    description = "Optional speed ramp energy curve"
                ),
                "enableVoiceDenoise" to Schema.boolean(description = "Whether to enable Pro Voice Denoise on dialogue clips"),
                "captionStyleId" to Schema.enumeration(
                    values = listOf("hormozi", "minimal_cinema", "clean_box", "neon_pop", "editorial_serif"),
                    description = "Caption visual style matched to vibe"
                ),
                "musicMood" to Schema.enumeration(
                    values = listOf("CINEMATIC", "LOFI", "UPBEAT", "AMBIENT", "ACOUSTIC"),
                    description = "Background music mood category"
                ),
                "musicSearchQuery" to Schema.string(description = "2-4 word search query for matching royalty-free background music"),
                "musicVolume" to Schema.double(description = "Background music base volume (0.18 to 0.42)"),
                "applyDepthTypography" to Schema.boolean(description = "Whether to add an opening behind-subject display headline"),
                "depthTypography" to depthTypographySchema,
                "punchIns" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "timeSec" to Schema.double(description = "Start time in seconds"),
                            "durationSec" to Schema.double(description = "Duration in seconds (1.0 to 2.6)"),
                            "zoomScale" to Schema.double(description = "Subtle zoom scale (1.08 to 1.22)")
                        )
                    ),
                    description = "0 to 4 zoom punch-ins placed on static or emphasis beats"
                ),
                "brollCues" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "timeSec" to Schema.double(description = "Start time in seconds"),
                            "durationSec" to Schema.double(description = "Duration in seconds (1.5 to 3.2)"),
                            "searchQuery" to Schema.string(description = "2-3 concrete visual words for free stock B-roll footage"),
                            "styleMode" to Schema.enumeration(
                                values = listOf("FULL_CUTAWAY", "PIP_CORNER"),
                                description = "Full-screen B-roll cutaway or picture-in-picture overlay"
                            )
                        )
                    ),
                    description = "0 to 3 context-matched B-roll video insertions"
                ),
                "gifStickerCues" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "timeSec" to Schema.double(description = "Start time in seconds"),
                            "durationSec" to Schema.double(description = "Duration in seconds (1.2 to 2.4)"),
                            "searchQuery" to Schema.string(description = "1-2 word reaction or icon query for GIPHY/animated sticker"),
                            "preferSticker" to Schema.boolean(description = "True for transparent animated sticker, false for reaction GIF"),
                            "anchorX" to Schema.double(description = "Normalized X position 0.18..0.82 away from subject face"),
                            "anchorY" to Schema.double(description = "Normalized Y position 0.16..0.78 away from subject face")
                        )
                    ),
                    description = "0 to 3 animated GIF or sticker accents timed to key moments"
                ),
                "sfxCues" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "timeSec" to Schema.double(description = "Timestamp in seconds"),
                            "soundQuery" to Schema.string(description = "1-3 word SFX description (e.g. whoosh, pop, bass hit, riser)"),
                            "category" to Schema.enumeration(
                                values = listOf("WHOOSHES", "IMPACTS", "TRANSITIONS", "UI_SOUNDS", "CINEMATIC"),
                                description = "SFX category matching SoundLibraryCatalog"
                            ),
                            "volume" to Schema.double(description = "SFX volume 0.35 to 0.85")
                        )
                    ),
                    description = "1 to 5 sound effects aligned with transitions, hook reveals, and pop-ins"
                ),
                "textCallouts" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "timeSec" to Schema.double(description = "Timestamp in seconds"),
                            "durationSec" to Schema.double(description = "Duration in seconds (1.4 to 2.8)"),
                            "text" to Schema.string(description = "Short punchy 2-4 word on-screen callout text"),
                            "anchorY" to Schema.double(description = "Normalized vertical anchor 0.18..0.82")
                        )
                    ),
                    description = "0 to 3 short editorial on-screen callout titles"
                )
            ),
            optionalProperties = listOf("depthTypography")
        )
    }

    suspend fun planAutonomousVideoEdit(
        projectName: String,
        options: AiAutoEditOptions,
        digest: VideoContextDigest,
        previewFrames: List<Bitmap>,
        availableColorPresetIds: List<String>,
        onStatusUpdate: ((String) -> Unit)? = null
    ): GeminiGatewayOutcome<AutonomousAiEditBlueprint> {
        val motionSummary = digest.motionSegments.take(8).joinToString("; ") { seg ->
            "${String.format("%.1fs", seg.startSec)}-${String.format("%.1fs", seg.endSec)}: " +
                "motion=${String.format("%.2f", seg.motionIntensity)}, luma=${String.format("%.2f", seg.avgLuminance)}" +
                if (seg.isSceneCut) " [CUT]" else ""
        }
        val beatsSummary = digest.beatTimesSec.take(16).joinToString(", ") { String.format("%.2fs", it) }
        val presetsList = availableColorPresetIds.take(36).joinToString(", ")
        val maxTime = (digest.durationSec - 0.6).coerceAtLeast(1.5)

        val instruction = buildString {
            append("You are Kimo Editor's Autonomous Full-Pipeline AI Video Director. ")
            append("Analyze the attached video frames, motion curve, lighting, audio beats, and transcript to direct a complete, cohesive, publish-ready edit. ")
            append("Project: \"$projectName\" | Duration: ${String.format("%.1f", digest.durationSec)}s across ${digest.clipCount} clip(s). ")
            append("Selected Vibe: ${options.vibe.label} (${options.vibe.description}). ")
            if (options.customPrompt.isNotBlank()) {
                append("Creator custom instruction: \"${options.customPrompt.take(280)}\". ")
            }
            append("\nEnabled layers: ")
            append("colorAndFx=${options.autoColorAndFx}, motion=${options.autoMotionAndCuts}, ")
            append("music=${options.autoMusic}, sfx=${options.autoSfx}, broll=${options.autoBroll}, ")
            append("gifsAndStickers=${options.autoGifsAndStickers}, titles=${options.autoTitles}, captions=${options.autoCaptions}. ")
            append("\nMotion & lighting telemetry (avgMotion=${String.format("%.2f", digest.avgMotionIntensity)}, avgLuma=${String.format("%.2f", digest.avgLuminance)}): ")
            append(motionSummary.ifBlank { "steady handheld clip" })
            append("\nFace/subject-safe overlay anchor: x=${String.format("%.2f", digest.safeOverlayAnchorX)}, y=${String.format("%.2f", digest.safeOverlayAnchorY)}. ")
            if (beatsSummary.isNotBlank()) {
                append("\nDetected audio/rhythm beats: [$beatsSummary]. ")
            }
            if (digest.transcriptExcerpt.isNotBlank()) {
                append("\nSpoken transcript / notes:\n${digest.transcriptExcerpt.take(700)}\n")
            }
            append("\nAvailable colorPresetId choices (pick one exact ID): $presetsList. ")
            append("\nRules: Keep all timestamps strictly within 0.2s..${String.format("%.1f", maxTime)}s. ")
            append("If avgMotion > 0.55, choose smoother motion (KEN_BURNS or NONE) instead of shaky zoom. ")
            append("Place gifStickerCues near the face-safe anchor so stickers never cover the subject's face. ")
            append("Use concrete 2-3 word visual queries for brollCues (e.g. 'city night lights', 'coffee pour', 'ocean waves') and 1-2 word queries for gifStickerCues (e.g. 'fire', 'mind blown', 'sparkles'). ")
            append("Sync sfxCues to cut transitions, hook reveal, and sticker/callout entrances.")
        }

        val request = content {
            previewFrames.take(4).forEach { bitmap ->
                image(bitmap)
            }
            text(instruction)
        }

        val outcome = streamStructuredJson(
            schema = autonomousEditBlueprintSchema,
            requestContent = request,
            maxOutputTokens = 8192,
            onStatusUpdate = onStatusUpdate
        )

        return when (outcome) {
            is GeminiGatewayOutcome.Success -> runCatching {
                GeminiGatewayOutcome.Success(
                    data = json.decodeFromString<AutonomousAiEditBlueprint>(outcome.data),
                    modelUsed = outcome.modelUsed
                )
            }.getOrElse {
                Log.e(TAG, "Failed to parse AutonomousAiEditBlueprint JSON", it)
                GeminiGatewayOutcome.Unavailable("Could not parse the AI Auto-Edit blueprint. Please try again.")
            }
            is GeminiGatewayOutcome.Unavailable -> outcome
        }
    }

    suspend fun suggestCoverHeadlines(
        projectName: String,
        transcriptExcerpt: String,
        brandName: String
    ): List<String> {
        val schema = Schema.obj(
            properties = mapOf(
                "hooks" to Schema.array(
                    items = Schema.string(description = "Short punchy 2-5 word cover headline"),
                    description = "Exactly 4 distinct high-CTR thumbnail / cover headline options"
                )
            )
        )
        val prompt = buildString {
            append("You are an elite YouTube & Reels thumbnail copywriter. ")
            append("Write 4 short, punchy, scroll-stopping cover headlines (2 to 5 words each, no quotes, no hashtags, no emojis). ")
            append("Project title: \"${projectName.take(120)}\". ")
            if (brandName.isNotBlank()) {
                append("Creator / Brand: \"${brandName.take(60)}\". ")
            }
            if (transcriptExcerpt.isNotBlank()) {
                append("Spoken transcript / notes: \"${transcriptExcerpt.take(500)}\". ")
            }
            append("Make them varied: one curiosity hook, one bold editorial title, one concise guide/listicle hook, and one high-energy punchline.")
        }
        val outcome = streamStructuredJson(
            schema = schema,
            requestContent = content { text(prompt) },
            maxOutputTokens = 512,
            temperature = 0.8f
        )
        return when (outcome) {
            is GeminiGatewayOutcome.Success -> runCatching {
                json.decodeFromString<CoverHookSuggestionsPayload>(outcome.data)
                    .hooks
                    .map { it.trim().trim('"', '\'') }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .take(4)
            }.getOrDefault(emptyList())
            is GeminiGatewayOutcome.Unavailable -> emptyList()
        }
    }

    companion object {
        fun isTransientAiFailure(e: Exception): Boolean {
            if (e is RequestTimeoutException || e is QuotaExceededException) {
                return true
            }
            if (e is ServerException) {
                val msg = e.message.orEmpty().lowercase()
                if (NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
                if (TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return true
                return TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
            }
            return false
        }
    }
}
