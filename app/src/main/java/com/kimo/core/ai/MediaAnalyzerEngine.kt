package com.kimo.core.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.kimo.core.database.AiCacheDao
import com.kimo.core.database.AiCacheEntity
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.motion.MotionPresetId
import com.kimo.core.motion.VisualEffectPresetId
import java.io.File
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class FrameVisualMetrics(
    val timestampUs: Long,
    val avgLuminance: Float,
    val contrast: Float,
    val warmth: Float,
    val saturation: Float,
    val saliencyCenterX: Float,
    val saliencyCenterY: Float,
    val saliencySpreadX: Float,
    val saliencySpreadY: Float,
    val lumaHistogram: FloatArray
)

/**
 * Clean interface for optional cloud Gemini analysis.
 */
interface CloudGeminiAnalyzer {
    suspend fun analyze(asset: MediaAsset, promptNotes: String): CloudGeminiOutcome
}

sealed interface CloudGeminiOutcome {
    data class Success(val result: MediaAnalysisResult) : CloudGeminiOutcome
    data class Unavailable(val notice: String) : CloudGeminiOutcome
}

/**
 * Active implementation when Firebase AI Logic is not provisioned/declined.
 * Never embeds API keys or performs direct Gemini REST requests; triggers clean local fallback.
 */
class FirebaseUnavailableGeminiAnalyzer : CloudGeminiAnalyzer {
    override suspend fun analyze(asset: MediaAsset, promptNotes: String): CloudGeminiOutcome {
        return CloudGeminiOutcome.Unavailable(
            "Cloud Gemini analysis requires Firebase AI Logic. Showing on-device local analysis instead."
        )
    }
}

/**
 * Strictly offline on-device visual & scene analyzer (Mirage Vision pack aware) with Room caching.
 */
class LocalMediaAnalyzer(
    private val context: Context,
    private val aiCacheDao: AiCacheDao,
    private val neuralVisionRuntime: com.kimo.engine.vision.MediaPipeNeuralVisionRuntime? = null
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    suspend fun analyzeAsset(
        asset: MediaAsset,
        mirageInstalled: Boolean,
        forceRefresh: Boolean = false
    ): MediaAnalysisResult = withContext(Dispatchers.Default) {
        val neuralAvailable = neuralVisionRuntime?.hasAnyInstalledVisionModel() == true
        val modelId = when {
            neuralAvailable -> "mediapipe_neural_vision"
            mirageInstalled -> "mirage_v1_local"
            else -> "kimo_local_vision"
        }
        val cacheKey = "${asset.id}_${modelId}_v2"

        if (!forceRefresh) {
            val cached = aiCacheDao.getByKey(cacheKey)
            if (cached != null) {
                runCatching { json.decodeFromString<MediaAnalysisResult>(cached.payloadJson) }
                    .getOrNull()
                    ?.let { return@withContext it }
            }
        }

        val sampledFrames = extractSampledFrames(asset, useHighRes = neuralAvailable)
        val result = try {
            val durationUs = (asset.durationUs ?: 5_000_000L).coerceAtLeast(1_500_000L)
            var neuralRuntimeLabel: String? = null
            val metrics = sampledFrames.map { (ts, bmp) ->
                val base = computeFrameMetrics(ts, bmp)
                val neural = neuralVisionRuntime?.analyzeFrame(bmp)
                if (neural != null && neural.usedAnyNeuralModel) {
                    neuralRuntimeLabel = neural.activeRuntimeSummary()
                    val bestBox = neural.faces.firstOrNull()
                        ?: neural.persons.firstOrNull()
                        ?: neural.foregroundBox
                    if (bestBox != null) {
                        base.copy(
                            saliencyCenterX = bestBox.centerX.coerceIn(0.08f, 0.92f),
                            saliencyCenterY = bestBox.centerY.coerceIn(0.08f, 0.92f),
                            saliencySpreadX = bestBox.width.coerceIn(0.14f, 0.88f),
                            saliencySpreadY = bestBox.height.coerceIn(0.14f, 0.88f)
                        )
                    } else {
                        base
                    }
                } else {
                    base
                }
            }
            val built = buildResultFromMetrics(
                assetId = asset.id,
                displayName = asset.displayName,
                mediaType = asset.mediaType,
                durationUs = durationUs,
                metrics = metrics,
                mirageInstalled = mirageInstalled || neuralAvailable
            )
            if (neuralRuntimeLabel != null) {
                built.copy(engineLabel = "$neuralRuntimeLabel (Offline)")
            } else {
                built
            }
        } finally {
            sampledFrames.forEach { (_, bmp) ->
                if (!bmp.isRecycled) bmp.recycle()
            }
        }

        runCatching {
            aiCacheDao.upsert(
                AiCacheEntity(
                    cacheKey = cacheKey,
                    assetId = asset.id,
                    modelId = modelId,
                    modelVersion = "2.0",
                    payloadJson = json.encodeToString(result),
                    createdAt = System.currentTimeMillis()
                )
            )
        }
        result
    }

    private fun extractSampledFrames(asset: MediaAsset, useHighRes: Boolean = false): List<Pair<Long, Bitmap>> {
        val uri = runCatching { Uri.parse(asset.uri) }.getOrNull()
        val localFile = asset.localPath?.let { File(it) }?.takeIf { it.exists() }
        val targetDim = if (useHighRes) 256 else 96

        return when (asset.mediaType) {
            MediaType.IMAGE -> {
                val bmp = decodeScaledImage(localFile, uri, targetDim)
                if (bmp != null) listOf(0L to bmp) else emptyList()
            }
            MediaType.VIDEO -> {
                val retriever = MediaMetadataRetriever()
                val frames = mutableListOf<Pair<Long, Bitmap>>()
                try {
                    if (localFile != null) {
                        retriever.setDataSource(localFile.absolutePath)
                    } else if (uri != null) {
                        retriever.setDataSource(context, uri)
                    } else {
                        return emptyList()
                    }
                    val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull()
                        ?: ((asset.durationUs ?: 5_000_000L) / 1000L)
                    val totalUs = (durationMs * 1000L).coerceAtLeast(1_000_000L)
                    val sampleCount = 6
                    for (i in 0 until sampleCount) {
                        val ts = ((i + 0.5) / sampleCount * totalUs).toLong()
                        val raw = retriever.getFrameAtTime(ts, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        if (raw != null) {
                            val scaled = Bitmap.createScaledBitmap(raw, targetDim, targetDim, true)
                            if (scaled !== raw) raw.recycle()
                            frames.add(ts to scaled)
                        }
                    }
                } catch (_: Exception) {
                    // Falls back to metadata-driven local metrics below
                } finally {
                    runCatching { retriever.release() }
                }
                frames
            }
            MediaType.AUDIO -> emptyList()
        }
    }

    private fun decodeScaledImage(localFile: File?, uri: Uri?, targetDim: Int): Bitmap? {
        return runCatching {
            val opts = BitmapFactory.Options().apply {
                inSampleSize = if (targetDim > 128) 2 else 4
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = when {
                localFile != null -> BitmapFactory.decodeFile(localFile.absolutePath, opts)
                uri != null -> context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
                else -> null
            } ?: return null
            val scaled = Bitmap.createScaledBitmap(raw, targetDim, targetDim, true)
            if (scaled !== raw) raw.recycle()
            scaled
        }.getOrNull()
    }

    companion object {
        fun computeFrameMetrics(timestampUs: Long, bitmap: Bitmap): FrameVisualMetrics {
            val w = bitmap.width.coerceAtLeast(1)
            val h = bitmap.height.coerceAtLeast(1)
            val pixels = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
            return computePixelArrayMetrics(timestampUs, pixels, w, h)
        }

        /**
         * Pure-Kotlin pixel analyzer (JVM testable without Android Bitmap) measuring luminance,
         * RMS contrast, warmth, saturation, and edge-saliency subject centroid + bounding spread.
         */
        fun computePixelArrayMetrics(
            timestampUs: Long,
            argbPixels: IntArray,
            width: Int,
            height: Int
        ): FrameVisualMetrics {
            val count = (width * height).coerceAtLeast(1)
            val luma = FloatArray(count)
            val histogram = FloatArray(8)
            var sumLuma = 0f
            var sumWarmth = 0f
            var sumSat = 0f

            for (i in 0 until count) {
                val c = argbPixels[i]
                val r = ((c shr 16) and 0xFF) / 255f
                val g = ((c shr 8) and 0xFF) / 255f
                val b = (c and 0xFF) / 255f
                val y = (0.299f * r + 0.587f * g + 0.114f * b).coerceIn(0f, 1f)
                luma[i] = y
                sumLuma += y
                sumWarmth += (r - b)
                val maxC = maxOf(r, g, b)
                val minC = minOf(r, g, b)
                sumSat += if (maxC > 0.001f) (maxC - minC) / maxC else 0f
                val bin = (y * 7.99f).toInt().coerceIn(0, 7)
                histogram[bin] += 1f
            }
            for (b in histogram.indices) histogram[b] /= count.toFloat()

            val avgLuma = sumLuma / count
            var varSum = 0f
            for (y in luma) {
                val d = y - avgLuma
                varSum += d * d
            }
            val contrast = sqrt(varSum / count).coerceIn(0f, 1f)

            // Gradient-weighted saliency centroid for subject focus detection
            var weightSum = 0f
            var weightedX = 0f
            var weightedY = 0f
            for (py in 1 until (height - 1)) {
                for (px in 1 until (width - 1)) {
                    val idx = py * width + px
                    val gx = abs(luma[idx + 1] - luma[idx - 1])
                    val gy = abs(luma[idx + width] - luma[idx - width])
                    val mag = (gx + gy)
                    if (mag > 0.08f) {
                        weightSum += mag
                        weightedX += (px.toFloat() / width.toFloat()) * mag
                        weightedY += (py.toFloat() / height.toFloat()) * mag
                    }
                }
            }
            val cx = if (weightSum > 0.01f) (weightedX / weightSum).coerceIn(0.15f, 0.85f) else 0.5f
            val cy = if (weightSum > 0.01f) (weightedY / weightSum).coerceIn(0.15f, 0.85f) else 0.5f

            var spreadXSum = 0f
            var spreadYSum = 0f
            if (weightSum > 0.01f) {
                for (py in 1 until (height - 1)) {
                    for (px in 1 until (width - 1)) {
                        val idx = py * width + px
                        val mag = abs(luma[idx + 1] - luma[idx - 1]) + abs(luma[idx + width] - luma[idx - width])
                        if (mag > 0.08f) {
                            spreadXSum += abs((px.toFloat() / width.toFloat()) - cx) * mag
                            spreadYSum += abs((py.toFloat() / height.toFloat()) - cy) * mag
                        }
                    }
                }
            }
            val spreadX = if (weightSum > 0.01f) (spreadXSum / weightSum * 2.2f).coerceIn(0.24f, 0.72f) else 0.52f
            val spreadY = if (weightSum > 0.01f) (spreadYSum / weightSum * 2.2f).coerceIn(0.24f, 0.72f) else 0.52f

            return FrameVisualMetrics(
                timestampUs = timestampUs,
                avgLuminance = avgLuma,
                contrast = contrast,
                warmth = (sumWarmth / count).coerceIn(-1f, 1f),
                saturation = (sumSat / count).coerceIn(0f, 1f),
                saliencyCenterX = cx,
                saliencyCenterY = cy,
                saliencySpreadX = spreadX,
                saliencySpreadY = spreadY,
                lumaHistogram = histogram
            )
        }

        fun buildResultFromMetrics(
            assetId: String,
            displayName: String,
            mediaType: MediaType,
            durationUs: Long,
            metrics: List<FrameVisualMetrics>,
            mirageInstalled: Boolean,
            cloudNotice: String? = null
        ): MediaAnalysisResult {
            val engineLabel = if (mirageInstalled) {
                "Mirage Local Vision (Offline)"
            } else {
                "Kimo On-Device Analyzer (Offline)"
            }

            if (metrics.isEmpty()) {
                val defaultCuts = buildDefaultSmartCuts(durationUs, mediaType)
                return MediaAnalysisResult(
                    assetId = assetId,
                    engineLabel = engineLabel,
                    usedCloudGemini = false,
                    cloudNotice = cloudNotice,
                    summary = "Analyzed \"$displayName\" offline using timeline structure heuristics. Ready for subject framing and smart pacing cuts.",
                    subjectBox = NormalizedBoundingBox(0.22f, 0.18f, 0.78f, 0.82f),
                    averageLuminance = 0.5f,
                    contrastScore = 0.24f,
                    warmthScore = 0.0f,
                    recommendedMotionPresetName = MotionPresetId.KEN_BURNS.name,
                    recommendedLookName = VisualEffectPresetId.CINEMA_CONTRAST.name,
                    smartCutSegments = defaultCuts
                )
            }

            val avgLuma = metrics.map { it.avgLuminance }.average().toFloat()
            val avgContrast = metrics.map { it.contrast }.average().toFloat()
            val avgWarmth = metrics.map { it.warmth }.average().toFloat()
            val avgSat = metrics.map { it.saturation }.average().toFloat()
            val cx = metrics.map { it.saliencyCenterX }.average().toFloat()
            val cy = metrics.map { it.saliencyCenterY }.average().toFloat()
            val halfW = (metrics.map { it.saliencySpreadX }.average().toFloat() * 0.5f).coerceIn(0.12f, 0.42f)
            val halfH = (metrics.map { it.saliencySpreadY }.average().toFloat() * 0.5f).coerceIn(0.12f, 0.42f)

            val subjectBox = NormalizedBoundingBox(
                left = (cx - halfW).coerceIn(0.04f, 0.88f),
                top = (cy - halfH).coerceIn(0.04f, 0.88f),
                right = (cx + halfW).coerceIn(0.12f, 0.96f),
                bottom = (cy + halfH).coerceIn(0.12f, 0.96f)
            )

            val offCenter = abs(cx - 0.5f) > 0.12f || abs(cy - 0.5f) > 0.12f
            val recommendedMotion = when {
                mediaType == MediaType.IMAGE && offCenter -> MotionPresetId.ZOOM_IN_FOCUS
                mediaType == MediaType.IMAGE -> MotionPresetId.KEN_BURNS
                avgSat > 0.42f && avgContrast > 0.22f -> MotionPresetId.SPRING_POP
                offCenter -> MotionPresetId.PAN_LEFT
                else -> MotionPresetId.ZOOM_OUT_REVEAL
            }

            val recommendedLook: VisualEffectPresetId? = when {
                avgContrast < 0.16f -> VisualEffectPresetId.CINEMA_CONTRAST
                avgWarmth < -0.08f -> VisualEffectPresetId.WARM_BLOOM
                avgWarmth > 0.16f -> VisualEffectPresetId.COOL_STUDIO
                avgSat < 0.22f -> VisualEffectPresetId.VIVID_POP
                else -> null
            }

            val smartCuts = detectSmartCuts(metrics, durationUs, mediaType)
            val lightingDesc = when {
                avgLuma < 0.32f -> "low-key moody lighting"
                avgLuma > 0.70f -> "bright high-key lighting"
                else -> "balanced studio exposure"
            }
            val framingDesc = if (offCenter) "off-center focal subject" else "centered primary subject"

            val summary = "Detected $framingDesc with $lightingDesc (${(avgContrast * 100).toInt()}% contrast). " +
                "Recommended ${recommendedMotion.label} motion" +
                (recommendedLook?.let { " + ${it.label} grade." } ?: ".")

            return MediaAnalysisResult(
                assetId = assetId,
                engineLabel = engineLabel,
                usedCloudGemini = false,
                cloudNotice = cloudNotice,
                summary = summary,
                subjectBox = subjectBox,
                averageLuminance = avgLuma,
                contrastScore = avgContrast,
                warmthScore = avgWarmth,
                recommendedMotionPresetName = recommendedMotion.name,
                recommendedLookName = recommendedLook?.name,
                smartCutSegments = smartCuts
            )
        }

        private fun detectSmartCuts(
            metrics: List<FrameVisualMetrics>,
            durationUs: Long,
            mediaType: MediaType
        ): List<SmartClipSuggestion> {
            if (mediaType != MediaType.VIDEO || metrics.size < 2 || durationUs < 1_500_000L) {
                return buildDefaultSmartCuts(durationUs, mediaType)
            }
            val suggestions = mutableListOf<SmartClipSuggestion>()
            val stepUs = (durationUs / metrics.size).coerceAtLeast(600_000L)

            for (i in 0 until metrics.lastIndex) {
                val curr = metrics[i]
                val next = metrics[i + 1]
                var histDiff = 0f
                for (b in curr.lumaHistogram.indices) {
                    histDiff += abs(curr.lumaHistogram[b] - next.lumaHistogram[b])
                }
                val shift = abs(curr.saliencyCenterX - next.saliencyCenterX) +
                    abs(curr.saliencyCenterY - next.saliencyCenterY)
                val energy = (histDiff * 0.65f + shift * 0.85f + next.contrast * 0.5f).coerceIn(0.15f, 1f)
                val segStart = curr.timestampUs.coerceIn(0L, (durationUs - 500_000L).coerceAtLeast(0L))
                val segEnd = (segStart + stepUs).coerceAtMost(durationUs)
                val reason = when {
                    histDiff > 0.35f -> "Scene transition & lighting shift"
                    shift > 0.14f -> "High subject motion peak"
                    else -> "Strong visual framing beat"
                }
                suggestions.add(
                    SmartClipSuggestion(
                        id = "cut_${i + 1}",
                        title = "Highlight Cut ${i + 1}",
                        startUs = segStart,
                        endUs = segEnd,
                        energyScore = energy,
                        reason = reason
                    )
                )
            }
            return suggestions
                .sortedByDescending { it.energyScore }
                .take(3)
                .sortedBy { it.startUs }
        }

        private fun buildDefaultSmartCuts(durationUs: Long, mediaType: MediaType): List<SmartClipSuggestion> {
            if (mediaType == MediaType.IMAGE || durationUs < 2_000_000L) {
                return listOf(
                    SmartClipSuggestion(
                        id = "cut_hero",
                        title = "Hero Motion Window",
                        startUs = 0L,
                        endUs = durationUs.coerceAtLeast(1_500_000L),
                        energyScore = 0.85f,
                        reason = "Full-duration smooth keyframe sweep"
                    )
                )
            }
            val third = durationUs / 3L
            return listOf(
                SmartClipSuggestion(
                    id = "cut_hook",
                    title = "Opening Hook",
                    startUs = 0L,
                    endUs = third,
                    energyScore = 0.90f,
                    reason = "Fast opening retention window"
                ),
                SmartClipSuggestion(
                    id = "cut_peak",
                    title = "Mid-Clip Beat",
                    startUs = third,
                    endUs = third * 2L,
                    energyScore = 0.82f,
                    reason = "Core visual narrative segment"
                )
            )
        }
    }
}

/**
 * Coordinates strictly offline local analysis and optional cloud Gemini analysis with automatic fallback.
 */
class HybridMediaAnalyzer(
    private val localMediaAnalyzer: LocalMediaAnalyzer,
    private val cloudGeminiAnalyzer: CloudGeminiAnalyzer = FirebaseUnavailableGeminiAnalyzer()
) {
    suspend fun analyze(
        asset: MediaAsset,
        mode: AiAnalysisMode,
        promptNotes: String,
        mirageInstalled: Boolean,
        forceRefresh: Boolean = false
    ): MediaAnalysisResult {
        if (mode == AiAnalysisMode.GEMINI_WITH_LOCAL_FALLBACK) {
            when (val cloudOutcome = cloudGeminiAnalyzer.analyze(asset, promptNotes)) {
                is CloudGeminiOutcome.Success -> return cloudOutcome.result
                is CloudGeminiOutcome.Unavailable -> {
                    val local = localMediaAnalyzer.analyzeAsset(
                        asset = asset,
                        mirageInstalled = mirageInstalled,
                        forceRefresh = forceRefresh
                    )
                    return local.copy(
                        usedCloudGemini = false,
                        cloudNotice = cloudOutcome.notice
                    )
                }
            }
        }
        return localMediaAnalyzer.analyzeAsset(
            asset = asset,
            mirageInstalled = mirageInstalled,
            forceRefresh = forceRefresh
        )
    }
}
