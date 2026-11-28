package com.kimo.core.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.motion.MotionPresetId
import com.kimo.core.motion.VisualEffectPresetId
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val TAG = "FirebaseGeminiAnalyzer"
private const val GEMINI_MODEL_NAME = "gemini-3.8-flash"

@Serializable
private data class GeminiSmartCutPayload(
    val title: String = "Highlight",
    val startSec: Double = 0.0,
    val endSec: Double = 1.5,
    val energyScore: Double = 0.85,
    val reason: String = "Strong visual beat"
)

@Serializable
private data class GeminiAnalysisPayload(
    val summary: String = "Analyzed with Gemini 3.8 Flash for framing, look, and pacing cuts.",
    val recommendedMotionPreset: String = MotionPresetId.KEN_BURNS.name,
    val recommendedLook: String = "NONE",
    val subjectLeft: Double = 0.2,
    val subjectTop: Double = 0.18,
    val subjectRight: Double = 0.8,
    val subjectBottom: Double = 0.82,
    val averageLuminance: Double = 0.5,
    val contrastScore: Double = 0.3,
    val warmthScore: Double = 0.0,
    val smartCuts: List<GeminiSmartCutPayload> = emptyList()
)

/**
 * Optional cloud multimodal analyzer backed by Firebase AI Logic (`gemini-3.8-flash`).
 * Uses strict JSON schema output, lazy model initialization, 60s timeout, and returns
 * transparent diagnostics on failure so HybridMediaAnalyzer can fall back cleanly to local AI.
 */
class FirebaseGeminiMediaAnalyzer(
    private val context: Context
) : CloudGeminiAnalyzer {

    private val analysisSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "summary" to Schema.string(description = "Concise 1-2 sentence studio framing, lighting, and pacing summary"),
                "recommendedMotionPreset" to Schema.enumeration(
                    values = MotionPresetId.entries.filter { it != MotionPresetId.NONE }.map { it.name },
                    description = "Best OpenMotion preset for this visual clip"
                ),
                "recommendedLook" to Schema.enumeration(
                    values = listOf("NONE") + VisualEffectPresetId.entries.map { it.name },
                    description = "Optional GL look preset or NONE"
                ),
                "subjectLeft" to Schema.double(description = "Normalized focal subject left edge 0.0-1.0"),
                "subjectTop" to Schema.double(description = "Normalized focal subject top edge 0.0-1.0"),
                "subjectRight" to Schema.double(description = "Normalized focal subject right edge 0.0-1.0"),
                "subjectBottom" to Schema.double(description = "Normalized focal subject bottom edge 0.0-1.0"),
                "averageLuminance" to Schema.double(description = "Estimated luminance 0.0-1.0"),
                "contrastScore" to Schema.double(description = "Estimated contrast 0.0-1.0"),
                "warmthScore" to Schema.double(description = "Color temperature -1.0 cool to 1.0 warm"),
                "smartCuts" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "title" to Schema.string(description = "Short highlight segment title"),
                            "startSec" to Schema.double(description = "Segment start in seconds"),
                            "endSec" to Schema.double(description = "Segment end in seconds"),
                            "energyScore" to Schema.double(description = "Visual energy score 0.0-1.0"),
                            "reason" to Schema.string(description = "Why this beat works as a cut")
                        )
                    ),
                    description = "1 to 3 ranked highlight clip windows"
                )
            )
        )
    }

    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = GEMINI_MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = analysisSchema
            }
        )
    }

    override suspend fun analyze(asset: MediaAsset, promptNotes: String): CloudGeminiOutcome {
        if (!hasNetworkConnectivity()) {
            return CloudGeminiOutcome.Unavailable(
                "Device is offline — analyzed locally with on-device AI."
            )
        }

        val bitmaps = withContext(Dispatchers.IO) {
            extractPreviewFrames(asset, maxFrames = 3, maxDimension = 384)
        }

        return try {
            val durationSec = ((asset.durationUs ?: 5_000_000L).coerceAtLeast(1_500_000L)) / 1_000_000.0
            val instruction = buildString {
                append("You are an expert mobile video editor and motion director for Kimo Editor. ")
                append("Analyze the provided media asset (${asset.mediaType.name}: \"${asset.displayName}\", ")
                append("duration ${String.format("%.1f", durationSec)}s). ")
                if (promptNotes.isNotBlank()) {
                    append("Creator script/notes: \"$promptNotes\". ")
                }
                append("Identify the primary subject bounding box (normalized 0..1), lighting/contrast/warmth, ")
                append("best motion preset, optional color look, and 1 to 3 highlight cut segments within 0..")
                append("${String.format("%.1f", durationSec)} seconds.")
            }

            val response = withTimeout(60_000L) {
                model.generateContent(
                    content {
                        text(instruction)
                        bitmaps.forEach { frame -> image(frame) }
                    }
                )
            }

            val rawJson = response.text
                ?: return CloudGeminiOutcome.Unavailable("Gemini returned an empty response — using local analysis.")

            val parsed = parseStructuredAnalysisJson(
                jsonText = rawJson,
                asset = asset
            )
            CloudGeminiOutcome.Success(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini analysis timed out after 60s", e)
            CloudGeminiOutcome.Unavailable(
                "Gemini request timed out after 60s — showing local on-device analysis."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI Logic analysis failed", e)
            val reason = e.localizedMessage?.take(120) ?: "Cloud AI unavailable"
            CloudGeminiOutcome.Unavailable(
                "Gemini Assist unavailable ($reason) — showing local on-device analysis."
            )
        } finally {
            bitmaps.forEach { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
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

    private fun extractPreviewFrames(
        asset: MediaAsset,
        maxFrames: Int,
        maxDimension: Int
    ): List<Bitmap> {
        val uri = runCatching { Uri.parse(asset.uri) }.getOrNull()
        val localFile = asset.localPath?.let { File(it) }?.takeIf { it.exists() }
        return when (asset.mediaType) {
            MediaType.IMAGE -> {
                val bmp = decodeResizedBitmap(localFile, uri, maxDimension)
                if (bmp != null) listOf(bmp) else emptyList()
            }
            MediaType.VIDEO -> {
                val retriever = MediaMetadataRetriever()
                val frames = mutableListOf<Bitmap>()
                try {
                    when {
                        localFile != null -> retriever.setDataSource(localFile.absolutePath)
                        uri != null -> retriever.setDataSource(context, uri)
                        else -> return emptyList()
                    }
                    val durationMs = retriever
                        .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull()
                        ?: ((asset.durationUs ?: 5_000_000L) / 1000L)
                    val totalUs = (durationMs * 1000L).coerceAtLeast(1_000_000L)
                    for (i in 0 until maxFrames) {
                        val ts = ((i + 0.5) / maxFrames * totalUs).toLong()
                        val raw = retriever.getFrameAtTime(ts, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        if (raw != null) {
                            val scaled = scaleBitmapDown(raw, maxDimension)
                            if (scaled !== raw) raw.recycle()
                            frames.add(scaled)
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Frame extraction skipped for Gemini request", e)
                } finally {
                    runCatching { retriever.release() }
                }
                frames
            }
            MediaType.AUDIO -> emptyList()
        }
    }

    private fun decodeResizedBitmap(localFile: File?, uri: Uri?, maxDimension: Int): Bitmap? {
        return runCatching {
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            val raw = when {
                localFile != null -> BitmapFactory.decodeFile(localFile.absolutePath, opts)
                uri != null -> context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
                else -> null
            } ?: return null
            val scaled = scaleBitmapDown(raw, maxDimension)
            if (scaled !== raw) raw.recycle()
            scaled
        }.getOrNull()
    }

    private fun scaleBitmapDown(src: Bitmap, maxDimension: Int): Bitmap {
        val maxSide = maxOf(src.width, src.height)
        if (maxSide <= maxDimension || maxSide <= 0) return src
        val ratio = maxDimension.toFloat() / maxSide.toFloat()
        val w = (src.width * ratio).roundToInt().coerceAtLeast(1)
        val h = (src.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, w, h, true)
    }

    companion object {
        private val structuredJson = Json { ignoreUnknownKeys = true }

        fun parseStructuredAnalysisJson(
            jsonText: String,
            asset: MediaAsset
        ): MediaAnalysisResult {
            val payload = structuredJson.decodeFromString<GeminiAnalysisPayload>(jsonText)
            val durationUs = (asset.durationUs ?: 5_000_000L).coerceAtLeast(1_500_000L)

            val left = payload.subjectLeft.toFloat().coerceIn(0.02f, 0.85f)
            val top = payload.subjectTop.toFloat().coerceIn(0.02f, 0.85f)
            val right = payload.subjectRight.toFloat().coerceIn(left + 0.1f, 0.98f)
            val bottom = payload.subjectBottom.toFloat().coerceIn(top + 0.1f, 0.98f)

            val validMotion = runCatching { MotionPresetId.valueOf(payload.recommendedMotionPreset) }
                .getOrDefault(MotionPresetId.KEN_BURNS)

            val lookRaw = payload.recommendedLook
            val validLook = if (lookRaw.equals("NONE", ignoreCase = true) || lookRaw.isBlank()) {
                null
            } else {
                runCatching { VisualEffectPresetId.valueOf(lookRaw) }.getOrNull()
            }

            val cuts = payload.smartCuts.take(4).mapIndexed { i, item ->
                val startUs = (item.startSec * 1_000_000.0).toLong()
                    .coerceIn(0L, (durationUs - 400_000L).coerceAtLeast(0L))
                val rawEndUs = (item.endSec * 1_000_000.0).toLong()
                val endUs = rawEndUs.coerceIn((startUs + 400_000L).coerceAtMost(durationUs), durationUs)
                SmartClipSuggestion(
                    id = "gemini_cut_${i + 1}",
                    title = item.title.ifBlank { "Highlight ${i + 1}" },
                    startUs = startUs,
                    endUs = endUs,
                    energyScore = item.energyScore.toFloat().coerceIn(0.1f, 1f),
                    reason = item.reason.ifBlank { "Strong visual beat" }
                )
            }

            return MediaAnalysisResult(
                assetId = asset.id,
                engineLabel = "Gemini 3.8 Flash (Firebase AI Logic)",
                usedCloudGemini = true,
                cloudNotice = null,
                summary = payload.summary.ifBlank {
                    "Analyzed with Gemini 3.8 Flash for framing, look, and pacing cuts."
                },
                subjectBox = NormalizedBoundingBox(left, top, right, bottom),
                averageLuminance = payload.averageLuminance.toFloat().coerceIn(0f, 1f),
                contrastScore = payload.contrastScore.toFloat().coerceIn(0f, 1f),
                warmthScore = payload.warmthScore.toFloat().coerceIn(-1f, 1f),
                recommendedMotionPresetName = validMotion.name,
                recommendedLookName = validLook?.name,
                smartCutSegments = cuts
            )
        }
    }
}
