package com.kimo.engine.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.kimo.core.dispatchers.DispatcherProvider
import com.kimo.domain.analysis.MediaProbeReport
import com.kimo.domain.analysis.NormalizedRect
import com.kimo.domain.analysis.VisualQualitySummary
import com.kimo.domain.media.MediaKind
import com.kimo.domain.media.StudioMediaAsset
import com.kimo.engine.FrameDetectionSample
import com.kimo.engine.VisionIntelligenceEngine
import android.os.SystemClock
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

/**
 * Task-routed offline Computer Vision engine computing sharpness, exposure, contrast,
 * composition balance, camera/subject motion, and candidate subject/face boxes.
 * Ready to plug in downloaded Mirage / MediaPipe / LiteRT weights via task routing.
 */
class LocalVisionIntelligenceEngine(
    private val context: Context,
    private val dispatchers: DispatcherProvider,
    private val isMiragePackReady: () -> Boolean = { false },
    private val neuralVisionRuntime: MediaPipeNeuralVisionRuntime? = null
) : VisionIntelligenceEngine {

    override suspend fun analyzeVisual(
        asset: StudioMediaAsset,
        probe: MediaProbeReport,
        detailedMode: Boolean
    ): Pair<VisualQualitySummary, List<FrameDetectionSample>> = withContext(dispatchers.default) {
        if (asset.mediaKind == MediaKind.AUDIO) {
            return@withContext VisualQualitySummary(
                assetId = asset.id,
                sharpness = 0f,
                exposure = 0f,
                contrast = 0f,
                compositionScore = 0f,
                motionIntensity = 0f,
                cameraMotionScore = 0f
            ) to emptyList()
        }

        val uri = runCatching { Uri.parse(asset.uri) }.getOrNull()
        val frames = if (uri != null) {
            withContext(dispatchers.io) {
                sampleVisualFrames(uri, asset.mediaKind, probe.durationMs, detailedMode)
            }
        } else {
            emptyList()
        }

        try {
            if (frames.isEmpty()) {
                return@withContext VisualQualitySummary(
                    assetId = asset.id,
                    sharpness = 0.5f,
                    exposure = 0.5f,
                    contrast = 0.25f,
                    compositionScore = 0.5f,
                    motionIntensity = 0f,
                    cameraMotionScore = 0f,
                    hasForegroundMask = false,
                    dominantSubjectBox = NormalizedRect(0.25f, 0.2f, 0.75f, 0.8f)
                ) to emptyList()
            }

            val mirageActive = isMiragePackReady()
            var anyNeuralForegroundMask = false
            var prevLuma: FloatArray? = null
            val analysisStartMs = SystemClock.elapsedRealtime()
            val neuralTimeBudgetMs = if (detailedMode) 9_000L else 5_500L
            val samples = mutableListOf<FrameDetectionSample>()

            for ((tsMs, bmp) in frames) {
                currentCoroutineContext().ensureActive()
                val w = bmp.width.coerceAtLeast(1)
                val h = bmp.height.coerceAtLeast(1)
                val pixels = IntArray(w * h)
                bmp.getPixels(pixels, 0, w, 0, 0, w, h)
                val (pixelSample, currentLuma) = analyzePixelBuffer(
                    timestampMs = tsMs,
                    pixels = pixels,
                    width = w,
                    height = h,
                    prevLuma = prevLuma,
                    hasForegroundMask = mirageActive
                )
                prevLuma = currentLuma

                // Run MediaPipe neural inference within strict time budget so analysis never stalls at ~78%
                val withinNeuralBudget = (SystemClock.elapsedRealtime() - analysisStartMs) < neuralTimeBudgetMs
                val neural = if (withinNeuralBudget) {
                    runCatching { neuralVisionRuntime?.analyzeFrame(bmp) }.getOrNull()
                } else {
                    null
                }
                val finalSample = if (neural != null && neural.usedAnyNeuralModel) {
                    if (neural.hasForegroundMask) anyNeuralForegroundMask = true
                    pixelSample.copy(
                        faces = if (neural.usedFaceDetector) neural.faces else pixelSample.faces,
                        persons = if (neural.usedObjectDetector || neural.usedFaceDetector || neural.usedSegmenter) {
                            neural.persons.ifEmpty { pixelSample.persons }
                        } else {
                            pixelSample.persons
                        },
                        objects = if (neural.usedObjectDetector) neural.objects else pixelSample.objects,
                        hasMask = neural.hasForegroundMask || mirageActive
                    )
                } else {
                    pixelSample
                }
                samples.add(finalSample)
                yield()
            }

            val avgSharp = samples.map { it.sharpness }.average().toFloat()
            val avgExp = samples.map { it.exposure }.average().toFloat()
            val avgContrast = samples.map { it.contrast }.average().toFloat()
            val avgMotion = samples.map { it.motionIntensity }.average().toFloat()
            val dominant = samples.firstOrNull { it.faces.isNotEmpty() }?.faces?.firstOrNull()
                ?: samples.firstOrNull { it.persons.isNotEmpty() }?.persons?.firstOrNull()

            val compScore = if (dominant != null) {
                val dx = abs(dominant.centerX - 0.5f)
                val dy = abs(dominant.centerY - 0.42f)
                (1.0f - (dx + dy)).coerceIn(0.3f, 0.98f)
            } else {
                0.55f
            }

            VisualQualitySummary(
                assetId = asset.id,
                sharpness = avgSharp,
                exposure = avgExp,
                contrast = avgContrast,
                compositionScore = compScore,
                motionIntensity = avgMotion,
                cameraMotionScore = (avgMotion * 0.75f).coerceIn(0f, 1f),
                hasForegroundMask = anyNeuralForegroundMask || mirageActive,
                dominantSubjectBox = dominant
            ) to samples
        } finally {
            frames.forEach { (_, bmp) -> if (!bmp.isRecycled) bmp.recycle() }
        }
    }

    private suspend fun sampleVisualFrames(
        uri: Uri,
        kind: MediaKind,
        durationMs: Long,
        detailedMode: Boolean
    ): List<Pair<Long, Bitmap>> {
        val targetSize = if (neuralVisionRuntime?.hasAnyInstalledVisionModel() == true) 224 else 128
        if (kind == MediaKind.IMAGE) {
            val bmp = runCatching {
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = 2
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
            }.getOrNull() ?: return emptyList()
            val scaled = Bitmap.createScaledBitmap(bmp, targetSize, targetSize, true)
            if (scaled !== bmp) bmp.recycle()
            return listOf(0L to scaled)
        }

        val safeDurationMs = durationMs.coerceAtLeast(500L)
        val maxFrames = if (detailedMode) 22 else 12
        val stepMs = maxOf(800L, safeDurationMs / maxFrames)
        val decodeBudgetMs = if (detailedMode) 11_000L else 7_000L
        val startedAtMs = SystemClock.elapsedRealtime()
        val retriever = MediaMetadataRetriever()
        val list = mutableListOf<Pair<Long, Bitmap>>()
        try {
            retriever.setDataSource(context, uri)
            var tMs = 250L
            while (tMs < safeDurationMs && list.size < maxFrames) {
                currentCoroutineContext().ensureActive()
                if (list.size >= 2 && (SystemClock.elapsedRealtime() - startedAtMs) >= decodeBudgetMs) {
                    break
                }
                val bmp = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        retriever.getScaledFrameAtTime(
                            tMs * 1000L,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            targetSize,
                            targetSize
                        )
                    } else {
                        retriever.getFrameAtTime(tMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { raw ->
                            Bitmap.createScaledBitmap(raw, targetSize, targetSize, true)
                                .also { if (it !== raw) raw.recycle() }
                        }
                    }
                }.getOrNull()
                if (bmp != null) list.add(tMs to bmp)
                tMs += stepMs
                yield()
            }
        } catch (_: Exception) {
        } finally {
            runCatching { retriever.release() }
        }
        return list
    }

    companion object {
        fun analyzePixelBuffer(
            timestampMs: Long,
            pixels: IntArray,
            width: Int,
            height: Int,
            prevLuma: FloatArray? = null,
            hasForegroundMask: Boolean = false
        ): Pair<FrameDetectionSample, FloatArray> {
            val count = (width * height).coerceAtLeast(1)
            val luma = FloatArray(count)
            var sumY = 0f
            var skinCount = 0
            var skinSumX = 0f
            var skinSumY = 0f
            var skinMinX = 1f
            var skinMaxX = 0f
            var skinMinY = 1f
            var skinMaxY = 0f

            for (y in 0 until height) {
                for (x in 0 until width) {
                    val idx = y * width + x
                    val c = pixels[idx]
                    val r = ((c shr 16) and 0xFF) / 255f
                    val g = ((c shr 8) and 0xFF) / 255f
                    val b = (c and 0xFF) / 255f
                    val lum = (0.299f * r + 0.587f * g + 0.114f * b).coerceIn(0f, 1f)
                    luma[idx] = lum
                    sumY += lum

                    // YCbCr-inspired skin region heuristic for offline face/person anchor candidate
                    val cb = 128f - 37.797f * r - 74.203f * g + 112f * b
                    val cr = 128f + 112f * r - 93.786f * g - 18.214f * b
                    if (cb in 77f..127f && cr in 133f..173f && lum > 0.16f) {
                        val nx = x.toFloat() / width
                        val ny = y.toFloat() / height
                        skinCount++
                        skinSumX += nx
                        skinSumY += ny
                        if (nx < skinMinX) skinMinX = nx
                        if (nx > skinMaxX) skinMaxX = nx
                        if (ny < skinMinY) skinMinY = ny
                        if (ny > skinMaxY) skinMaxY = ny
                    }
                }
            }

            val avgLuma = sumY / count
            var varSum = 0f
            for (v in luma) {
                val d = v - avgLuma
                varSum += d * d
            }
            val contrast = sqrt(varSum / count).coerceIn(0f, 1f)

            // Laplacian sharpness + saliency centroid
            var lapSum = 0f
            var edgeWeight = 0f
            var edgeX = 0f
            var edgeY = 0f
            for (py in 1 until (height - 1)) {
                for (px in 1 until (width - 1)) {
                    val i = py * width + px
                    val lap = abs(4f * luma[i] - luma[i - 1] - luma[i + 1] - luma[i - width] - luma[i + width])
                    lapSum += lap
                    if (lap > 0.12f) {
                        edgeWeight += lap
                        edgeX += (px.toFloat() / width) * lap
                        edgeY += (py.toFloat() / height) * lap
                    }
                }
            }
            val sharpness = (lapSum / count * 4.5f).coerceIn(0f, 1f)
            val exposure = (1f - abs(avgLuma - 0.52f) * 1.8f).coerceIn(0f, 1f)

            val motion = if (prevLuma != null && prevLuma.size == luma.size) {
                var diff = 0f
                for (i in luma.indices) diff += abs(luma[i] - prevLuma[i])
                (diff / count * 4f).coerceIn(0f, 1f)
            } else {
                0f
            }

            val faces = mutableListOf<NormalizedRect>()
            val persons = mutableListOf<NormalizedRect>()
            if (skinCount > count * 0.015f) {
                val cx = (skinSumX / skinCount).coerceIn(0.1f, 0.9f)
                val cy = (skinSumY / skinCount).coerceIn(0.1f, 0.9f)
                val halfW = ((skinMaxX - skinMinX) * 0.55f).coerceIn(0.08f, 0.28f)
                val halfH = ((skinMaxY - skinMinY) * 0.55f).coerceIn(0.10f, 0.34f)
                val faceBox = NormalizedRect(
                    left = (cx - halfW).coerceIn(0.02f, 0.92f),
                    top = (cy - halfH).coerceIn(0.02f, 0.92f),
                    right = (cx + halfW).coerceIn(0.08f, 0.98f),
                    bottom = (cy + halfH).coerceIn(0.08f, 0.98f)
                )
                faces.add(faceBox)
                persons.add(
                    NormalizedRect(
                        left = (faceBox.left - 0.08f).coerceIn(0f, 0.95f),
                        top = faceBox.top,
                        right = (faceBox.right + 0.08f).coerceIn(0.05f, 1f),
                        bottom = (faceBox.bottom + 0.32f).coerceIn(faceBox.bottom, 1f)
                    )
                )
            } else if (edgeWeight > 0.05f) {
                val cx = (edgeX / edgeWeight).coerceIn(0.15f, 0.85f)
                val cy = (edgeY / edgeWeight).coerceIn(0.15f, 0.85f)
                persons.add(
                    NormalizedRect(
                        left = (cx - 0.18f).coerceIn(0.02f, 0.94f),
                        top = (cy - 0.22f).coerceIn(0.02f, 0.94f),
                        right = (cx + 0.18f).coerceIn(0.06f, 0.98f),
                        bottom = (cy + 0.26f).coerceIn(0.06f, 0.98f)
                    )
                )
            }

            return FrameDetectionSample(
                timestampMs = timestampMs,
                faces = faces,
                persons = persons,
                objects = emptyList(),
                sharpness = sharpness,
                exposure = exposure,
                contrast = contrast,
                motionIntensity = motion,
                hasMask = hasForegroundMask
            ) to luma
        }
    }
}
