package com.kimo.engine.scenedetection

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.kimo.core.dispatchers.DispatcherProvider
import com.kimo.domain.analysis.MediaProbeReport
import com.kimo.domain.analysis.SceneBoundary
import com.kimo.domain.analysis.SceneTransitionType
import com.kimo.domain.media.MediaKind
import com.kimo.domain.media.StudioMediaAsset
import com.kimo.engine.SceneDetectionEngine
import android.os.SystemClock
import kotlin.math.abs
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

data class SampledLumaFrame(
    val timestampMs: Long,
    val width: Int,
    val height: Int,
    val luma: FloatArray,
    val histogram16: FloatArray,
    val avgLuminance: Float
)

class AdaptiveSceneDetector(
    private val context: Context,
    private val dispatchers: DispatcherProvider
) : SceneDetectionEngine {

    override suspend fun detectScenes(
        asset: StudioMediaAsset,
        probe: MediaProbeReport,
        detailedMode: Boolean
    ): List<SceneBoundary> = withContext(dispatchers.default) {
        if (asset.mediaKind != MediaKind.VIDEO || probe.durationMs <= 800L) {
            return@withContext listOf(
                SceneBoundary(
                    id = "${asset.id}_scene_0",
                    assetId = asset.id,
                    startMs = 0L,
                    endMs = probe.durationMs.coerceAtLeast(1_000L),
                    transitionType = SceneTransitionType.ABRUPT_CUT,
                    confidence = 1.0f,
                    histogramDelta = 0f,
                    motionDelta = 0f
                )
            )
        }

        val sampledFrames = withContext(dispatchers.io) {
            extractAdaptiveFrames(asset.uri, probe.durationMs, detailedMode)
        }
        if (sampledFrames.size < 2) {
            return@withContext listOf(
                SceneBoundary(
                    id = "${asset.id}_scene_0",
                    assetId = asset.id,
                    startMs = 0L,
                    endMs = probe.durationMs,
                    transitionType = SceneTransitionType.ABRUPT_CUT,
                    confidence = 0.7f,
                    histogramDelta = 0f,
                    motionDelta = 0f
                )
            )
        }
        detectScenesFromFrames(asset.id, probe.durationMs, sampledFrames)
    }

    private suspend fun extractAdaptiveFrames(
        uriString: String,
        durationMs: Long,
        detailedMode: Boolean
    ): List<SampledLumaFrame> {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return emptyList()
        val maxSamples = if (detailedMode) 48 else 24
        val minStepMs = if (detailedMode) 500L else 1200L
        val stepMs = maxOf(minStepMs, durationMs / maxSamples)
        val decodeBudgetMs = if (detailedMode) 9_000L else 6_000L
        val startedAtMs = SystemClock.elapsedRealtime()
        val frames = mutableListOf<SampledLumaFrame>()

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            var tMs = 200L
            while (tMs < durationMs && frames.size < maxSamples) {
                currentCoroutineContext().ensureActive()
                if (frames.size >= 3 && (SystemClock.elapsedRealtime() - startedAtMs) >= decodeBudgetMs) {
                    break
                }
                val bmp = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        retriever.getScaledFrameAtTime(
                            tMs * 1000L,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            96,
                            72
                        )
                    } else {
                        retriever.getFrameAtTime(tMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { raw ->
                            Bitmap.createScaledBitmap(raw, 96, 72, true).also { if (it !== raw) raw.recycle() }
                        }
                    }
                }.getOrNull()
                if (bmp != null) {
                    frames.add(bitmapToSampledFrame(tMs, bmp))
                    if (!bmp.isRecycled) bmp.recycle()
                }
                tMs += stepMs
                yield()
            }
        } catch (_: Exception) {
            // Gracefully return collected samples
        } finally {
            runCatching { retriever.release() }
        }
        return frames
    }

    companion object {
        fun bitmapToSampledFrame(timestampMs: Long, bitmap: Bitmap): SampledLumaFrame {
            val w = bitmap.width.coerceAtLeast(1)
            val h = bitmap.height.coerceAtLeast(1)
            val pixels = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
            return argbToSampledFrame(timestampMs, w, h, pixels)
        }

        fun argbToSampledFrame(
            timestampMs: Long,
            width: Int,
            height: Int,
            argbPixels: IntArray
        ): SampledLumaFrame {
            val count = (width * height).coerceAtLeast(1)
            val luma = FloatArray(count)
            val hist = FloatArray(16)
            var sumY = 0f
            for (i in 0 until count) {
                val c = argbPixels[i]
                val r = ((c shr 16) and 0xFF) / 255f
                val g = ((c shr 8) and 0xFF) / 255f
                val b = (c and 0xFF) / 255f
                val y = (0.299f * r + 0.587f * g + 0.114f * b).coerceIn(0f, 1f)
                luma[i] = y
                sumY += y
                hist[(y * 15.99f).toInt().coerceIn(0, 15)] += 1f
            }
            for (b in hist.indices) hist[b] /= count.toFloat()
            return SampledLumaFrame(timestampMs, width, height, luma, hist, sumY / count)
        }

        fun detectScenesFromFrames(
            assetId: String,
            durationMs: Long,
            frames: List<SampledLumaFrame>
        ): List<SceneBoundary> {
            if (frames.size < 2) {
                return listOf(
                    SceneBoundary(
                        id = "${assetId}_scene_0",
                        assetId = assetId,
                        startMs = 0L,
                        endMs = durationMs.coerceAtLeast(1_000L),
                        transitionType = SceneTransitionType.ABRUPT_CUT,
                        confidence = 0.8f,
                        histogramDelta = 0f,
                        motionDelta = 0f
                    )
                )
            }

            val cutPoints = mutableListOf<Triple<Long, SceneTransitionType, Pair<Float, Float>>>()
            var lastCutMs = 0L

            for (i in 1 until frames.size) {
                val prev = frames[i - 1]
                val curr = frames[i]
                var histDiff = 0f
                for (b in curr.histogram16.indices) {
                    histDiff += abs(curr.histogram16[b] - prev.histogram16[b])
                }
                histDiff *= 0.5f // normalized [0..1]

                val n = minOf(curr.luma.size, prev.luma.size).coerceAtLeast(1)
                var mad = 0f
                for (p in 0 until n) {
                    mad += abs(curr.luma[p] - prev.luma[p])
                }
                mad /= n.toFloat()

                val lumaDip = prev.avgLuminance < 0.08f && curr.avgLuminance > 0.18f ||
                    curr.avgLuminance < 0.08f && prev.avgLuminance > 0.18f

                val sinceLastCut = curr.timestampMs - lastCutMs
                if (sinceLastCut >= 1_200L) {
                    val transition = when {
                        lumaDip -> SceneTransitionType.FADE_TRANSITION
                        histDiff >= 0.36f || mad >= 0.28f -> SceneTransitionType.ABRUPT_CUT
                        i >= 2 && histDiff >= 0.22f && mad >= 0.18f -> SceneTransitionType.GRADUAL_DISSOLVE
                        else -> null
                    }
                    if (transition != null) {
                        cutPoints.add(Triple(curr.timestampMs, transition, histDiff to mad))
                        lastCutMs = curr.timestampMs
                    }
                }
            }

            if (cutPoints.isEmpty()) {
                return listOf(
                    SceneBoundary(
                        id = "${assetId}_scene_0",
                        assetId = assetId,
                        startMs = 0L,
                        endMs = durationMs,
                        transitionType = SceneTransitionType.MOTION_SHIFT,
                        confidence = 0.85f,
                        histogramDelta = 0.05f,
                        motionDelta = 0.05f
                    )
                )
            }

            val boundaries = mutableListOf<SceneBoundary>()
            var startMs = 0L
            cutPoints.forEachIndexed { idx, (cutMs, type, metrics) ->
                boundaries.add(
                    SceneBoundary(
                        id = "${assetId}_scene_$idx",
                        assetId = assetId,
                        startMs = startMs,
                        endMs = cutMs,
                        transitionType = type,
                        confidence = (metrics.first + metrics.second).coerceIn(0.45f, 0.99f),
                        histogramDelta = metrics.first,
                        motionDelta = metrics.second
                    )
                )
                startMs = cutMs
            }
            if (durationMs - startMs >= 400L) {
                boundaries.add(
                    SceneBoundary(
                        id = "${assetId}_scene_${cutPoints.size}",
                        assetId = assetId,
                        startMs = startMs,
                        endMs = durationMs,
                        transitionType = SceneTransitionType.ABRUPT_CUT,
                        confidence = 0.9f,
                        histogramDelta = 0f,
                        motionDelta = 0f
                    )
                )
            }
            return boundaries
        }
    }
}
