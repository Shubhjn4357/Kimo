package com.kimo.core.rendering

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Log
import android.util.LruCache
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.Segmenter
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import com.kimo.core.model.CutoutBrushStroke
import java.io.File
import java.nio.ByteBuffer
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield

private const val TAG = "SubjectCutoutMaskEngine"

/**
 * Paired synchronized cutout output produced in a single zero-churn pass from one video frame.
 * - [cutoutBitmap]: RGBA foreground subject cutout (transparent background) for Standalone Cutout.
 * - [maskBitmap]: Pure white-with-alpha mask for ultra-crisp `BlendMode.DstOut` Depth Text occlusion
 *   so live 60fps HD video shines straight through behind-subject text with zero ghosting or lag.
 * - [trackedOffsetX] / [trackedOffsetY]: Normalized motion-tracking translation applied to manual
 *   +/- brush strokes so drawn subject refinements follow moving subjects across frames.
 */
data class CutoutFrameResult(
    val cutoutBitmap: Bitmap,
    val maskBitmap: Bitmap,
    val width: Int,
    val height: Int,
    val trackedOffsetX: Float = 0f,
    val trackedOffsetY: Float = 0f
)

/**
 * On-device ML Kit Selfie Segmentation + Manual +/- Brush Mask + Optical Subject Motion Tracking
 * engine for real-time & export Behind-Subject Typography and Clip Subject Cutouts.
 *
 * Uses zero-allocation reusable pixel/confidence scratch buffers, fast coarse-to-fine SAD block
 * tracking for user-painted manual strokes, and pooled per-source frame decoding for export.
 */
class SubjectCutoutMaskEngine(
    private val context: Context
) {
    private val segmenter: Segmenter? by lazy {
        runCatching {
            val options = SelfieSegmenterOptions.Builder()
                .setDetectorMode(SelfieSegmenterOptions.STREAM_MODE)
                .build()
            Segmentation.getClient(options)
        }.onFailure { err ->
            Log.w(TAG, "ML Kit Selfie Segmenter unavailable on this device", err)
        }.getOrNull()
    }

    // Reusable per-source retriever protected by a Mutex so we never open/close codec sessions per frame
    private val retrieverMutex = Mutex()
    private var pooledRetriever: MediaMetadataRetriever? = null
    private var pooledSourceKey: String? = null

    // Reusable scratch buffers guarded by computeMutex to eliminate per-frame GC stalls during playback
    private val computeMutex = Mutex()
    private var scratchSrcPixels = IntArray(0)
    private var scratchOutPixels = IntArray(0)
    private var scratchMaskPixels = IntArray(0)
    private var scratchRawConf = FloatArray(0)
    private var scratchSmoothConf = FloatArray(0)
    private var scratchManualBias = FloatArray(0)

    // Real-time optical block tracker state for Manual +/- brush strokes
    private val trackerLock = Any()
    private var trackerStrokeSignature: String? = null
    private var refPatchLuma: IntArray? = null
    private var refPatchW = 0
    private var refPatchH = 0
    private var refAnchorNormX = 0.5f
    private var refAnchorNormY = 0.5f
    private var trackedNormX = 0.5f
    private var trackedNormY = 0.5f
    private var refAutoCentroidX: Float? = null
    private var refAutoCentroidY: Float? = null
    private var smoothedOffsetX = 0f
    private var smoothedOffsetY = 0f

    // 40-frame LRU cache for instant paused/export cache hits
    private val cutoutCache = object : LruCache<String, Bitmap>(40) {
        override fun entryRemoved(evicted: Boolean, key: String?, oldValue: Bitmap?, newValue: Bitmap?) {
            // Keep GC safe while Compose/export may still hold a reference briefly
        }
    }

    /**
     * Resets the optical motion tracker reference (e.g. when switching clips or clearing strokes).
     */
    fun resetManualTracker() {
        synchronized(trackerLock) {
            trackerStrokeSignature = null
            refPatchLuma = null
            refPatchW = 0
            refPatchH = 0
            refAnchorNormX = 0.5f
            refAnchorNormY = 0.5f
            trackedNormX = 0.5f
            trackedNormY = 0.5f
            refAutoCentroidX = null
            refAutoCentroidY = null
            smoothedOffsetX = 0f
            smoothedOffsetY = 0f
        }
    }

    /**
     * Captures the reference visual patch around the user's painted manual strokes on the current
     * video frame so subsequent frames automatically track the subject as it moves.
     */
    fun anchorManualTrackerToFrame(
        frame: Bitmap,
        strokes: List<CutoutBrushStroke>
    ) {
        if (frame.isRecycled || frame.width < 16 || frame.height < 16 || strokes.isEmpty()) {
            resetManualTracker()
            return
        }
        val (cx, cy) = computeStrokeAnchorCentroid(strokes) ?: run {
            resetManualTracker()
            return
        }
        val w = frame.width
        val h = frame.height
        val pixels = IntArray(w * h)
        runCatching { frame.getPixels(pixels, 0, w, 0, 0, w, h) }.onFailure { return }
        val sig = buildStrokeSignature(strokes)
        val patchSide = TRACK_PATCH_SIZE
        val patch = extractLumaPatch(pixels, w, h, cx, cy, patchSide)
        synchronized(trackerLock) {
            trackerStrokeSignature = sig
            refPatchLuma = patch
            refPatchW = patchSide
            refPatchH = patchSide
            refAnchorNormX = cx
            refAnchorNormY = cy
            trackedNormX = cx
            trackedNormY = cy
            refAutoCentroidX = null
            refAutoCentroidY = null
            smoothedOffsetX = 0f
            smoothedOffsetY = 0f
        }
    }

    fun peekCachedCutout(
        uriString: String,
        localPath: String?,
        isImage: Boolean,
        timestampUs: Long,
        confidenceThreshold: Float = 0.52f,
        edgeFeather: Float = 0.18f,
        maxDimension: Int = DEFAULT_PREVIEW_MAX_DIM,
        bucketIntervalUs: Long = DEFAULT_BUCKET_INTERVAL_US
    ): Bitmap? {
        val bucketMs = if (isImage) 0L else quantizeTimestampBucketUs(timestampUs, bucketIntervalUs) / 1_000L
        val cacheKey = buildCacheKey(uriString, localPath, bucketMs, confidenceThreshold, edgeFeather, maxDimension)
        return cutoutCache.get(cacheKey)?.takeIf { !it.isRecycled }
    }

    suspend fun extractForegroundCutoutFromMedia(
        uriString: String,
        localPath: String?,
        isImage: Boolean,
        timestampUs: Long,
        confidenceThreshold: Float = 0.52f,
        edgeFeather: Float = 0.18f,
        maxDimension: Int = DEFAULT_PREVIEW_MAX_DIM,
        bucketIntervalUs: Long = DEFAULT_BUCKET_INTERVAL_US,
        manualStrokes: List<CutoutBrushStroke> = emptyList(),
        baseOnAutoMask: Boolean = true,
        trackSubjectMotion: Boolean = true
    ): Bitmap? = withContext(Dispatchers.Default) {
        val safeUs = timestampUs.coerceAtLeast(0L)
        val bucketUs = if (isImage) 0L else quantizeTimestampBucketUs(safeUs, bucketIntervalUs)
        val bucketMs = bucketUs / 1_000L
        val strokeSig = if (manualStrokes.isEmpty()) "" else "|${buildStrokeSignature(manualStrokes)}|$baseOnAutoMask"
        val cacheKey = buildCacheKey(uriString, localPath, bucketMs, confidenceThreshold, edgeFeather, maxDimension) + strokeSig
        cutoutCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return@withContext it }

        val sourceBitmap = decodeSourceFramePooled(
            uriString = uriString,
            localPath = localPath,
            isImage = isImage,
            timestampUs = bucketUs,
            maxDimension = maxDimension
        ) ?: return@withContext null

        try {
            ensureActive()
            val result = extractCutoutAndMask(
                source = sourceBitmap,
                confidenceThreshold = confidenceThreshold,
                edgeFeather = edgeFeather,
                manualStrokes = manualStrokes,
                baseOnAutoMask = baseOnAutoMask,
                trackSubjectMotion = trackSubjectMotion
            )
            if (result != null) {
                cutoutCache.put(cacheKey, result.cutoutBitmap)
                if (!result.maskBitmap.isRecycled) result.maskBitmap.recycle()
            }
            result?.cutoutBitmap
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.w(TAG, "Cutout extraction from media failed", t)
            null
        } finally {
            if (!sourceBitmap.isRecycled) sourceBitmap.recycle()
        }
    }

    suspend fun extractCutoutAndMaskFromMedia(
        uriString: String,
        localPath: String?,
        isImage: Boolean,
        timestampUs: Long,
        confidenceThreshold: Float = 0.52f,
        edgeFeather: Float = 0.18f,
        maxDimension: Int = DEFAULT_PREVIEW_MAX_DIM,
        bucketIntervalUs: Long = DEFAULT_BUCKET_INTERVAL_US,
        manualStrokes: List<CutoutBrushStroke> = emptyList(),
        baseOnAutoMask: Boolean = true,
        trackSubjectMotion: Boolean = true
    ): CutoutFrameResult? = withContext(Dispatchers.Default) {
        val safeUs = timestampUs.coerceAtLeast(0L)
        val bucketUs = if (isImage) 0L else quantizeTimestampBucketUs(safeUs, bucketIntervalUs)
        val sourceBitmap = decodeSourceFramePooled(
            uriString = uriString,
            localPath = localPath,
            isImage = isImage,
            timestampUs = bucketUs,
            maxDimension = maxDimension
        ) ?: return@withContext null

        try {
            ensureActive()
            extractCutoutAndMask(
                source = sourceBitmap,
                confidenceThreshold = confidenceThreshold,
                edgeFeather = edgeFeather,
                manualStrokes = manualStrokes,
                baseOnAutoMask = baseOnAutoMask,
                trackSubjectMotion = trackSubjectMotion
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.w(TAG, "Cutout+mask extraction from media failed", t)
            null
        } finally {
            if (!sourceBitmap.isRecycled) sourceBitmap.recycle()
        }
    }

    suspend fun prewarmCutoutsAround(
        uriString: String,
        localPath: String?,
        isImage: Boolean,
        centerUs: Long,
        durationUs: Long,
        confidenceThreshold: Float = 0.52f,
        edgeFeather: Float = 0.18f,
        maxDimension: Int = DEFAULT_PREVIEW_MAX_DIM,
        stepUs: Long = DEFAULT_BUCKET_INTERVAL_US,
        lookaheadSteps: Int = 4
    ) = withContext(Dispatchers.Default) {
        if (isImage) return@withContext
        val safeStepUs = stepUs.coerceAtLeast(MIN_BUCKET_INTERVAL_US)
        val maxUs = durationUs.coerceAtLeast(centerUs)
        for (step in 1..lookaheadSteps) {
            ensureActive()
            val targetUs = quantizeTimestampBucketUs(
                (centerUs + step * safeStepUs).coerceAtMost(maxUs),
                safeStepUs
            )
            val bucketMs = targetUs / 1_000L
            val cacheKey = buildCacheKey(uriString, localPath, bucketMs, confidenceThreshold, edgeFeather, maxDimension)
            if (cutoutCache.get(cacheKey)?.takeIf { !it.isRecycled } == null) {
                try {
                    extractForegroundCutoutFromMedia(
                        uriString = uriString,
                        localPath = localPath,
                        isImage = false,
                        timestampUs = targetUs,
                        confidenceThreshold = confidenceThreshold,
                        edgeFeather = edgeFeather,
                        maxDimension = maxDimension,
                        bucketIntervalUs = safeStepUs
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    // Best-effort prefetch only
                }
                yield()
            }
        }
    }

    fun extractForegroundCutoutBlocking(
        uriString: String,
        localPath: String?,
        isImage: Boolean,
        timestampUs: Long,
        confidenceThreshold: Float = 0.52f,
        edgeFeather: Float = 0.18f,
        maxDimension: Int = 420,
        timeoutMs: Long = 800L,
        manualStrokes: List<CutoutBrushStroke> = emptyList(),
        baseOnAutoMask: Boolean = true,
        trackSubjectMotion: Boolean = true
    ): Bitmap? {
        val bucketUs = if (isImage) 0L else quantizeTimestampBucketUs(timestampUs, EXPORT_BUCKET_INTERVAL_US)
        val bucketMs = bucketUs / 1_000L
        val strokeSig = if (manualStrokes.isEmpty()) "" else "|${buildStrokeSignature(manualStrokes)}|$baseOnAutoMask"
        val cacheKey = buildCacheKey(uriString, localPath, bucketMs, confidenceThreshold, edgeFeather, maxDimension) + strokeSig
        cutoutCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return it }

        return runCatching {
            runBlocking(Dispatchers.Default) {
                withTimeoutOrNull(timeoutMs) {
                    extractForegroundCutoutFromMedia(
                        uriString = uriString,
                        localPath = localPath,
                        isImage = isImage,
                        timestampUs = bucketUs,
                        confidenceThreshold = confidenceThreshold,
                        edgeFeather = edgeFeather,
                        maxDimension = maxDimension,
                        bucketIntervalUs = EXPORT_BUCKET_INTERVAL_US,
                        manualStrokes = manualStrokes,
                        baseOnAutoMask = baseOnAutoMask,
                        trackSubjectMotion = trackSubjectMotion
                    )
                }
            }
        }.getOrNull()
    }

    suspend fun extractForegroundCutout(
        source: Bitmap,
        confidenceThreshold: Float = 0.52f,
        edgeFeather: Float = 0.18f,
        manualStrokes: List<CutoutBrushStroke> = emptyList(),
        baseOnAutoMask: Boolean = true,
        trackSubjectMotion: Boolean = true
    ): Bitmap? {
        val res = extractCutoutAndMask(
            source = source,
            confidenceThreshold = confidenceThreshold,
            edgeFeather = edgeFeather,
            manualStrokes = manualStrokes,
            baseOnAutoMask = baseOnAutoMask,
            trackSubjectMotion = trackSubjectMotion
        ) ?: return null
        if (!res.maskBitmap.isRecycled) res.maskBitmap.recycle()
        return res.cutoutBitmap
    }

    /**
     * Single-pass fast cutout & alpha-mask compositor supporting BOTH:
     * 1. Auto AI Subject Segmentation (ML Kit Selfie Segmenter)
     * 2. Manual +/- Gesture Brush Strokes with Optical Subject Motion Tracking
     */
    suspend fun extractCutoutAndMask(
        source: Bitmap,
        confidenceThreshold: Float = 0.52f,
        edgeFeather: Float = 0.18f,
        manualStrokes: List<CutoutBrushStroke> = emptyList(),
        baseOnAutoMask: Boolean = true,
        trackSubjectMotion: Boolean = true
    ): CutoutFrameResult? = withContext(Dispatchers.Default) {
        if (source.isRecycled || source.width < 4 || source.height < 4) return@withContext null
        val runAuto = baseOnAutoMask || manualStrokes.isEmpty()
        val mask = if (runAuto) runSegmentationMask(source) else null
        if (mask == null && manualStrokes.isEmpty()) return@withContext null

        computeMutex.withLock {
            try {
                val w = source.width
                val h = source.height
                val pixelCount = w * h
                if (scratchSrcPixels.size < pixelCount) {
                    scratchSrcPixels = IntArray(pixelCount)
                    scratchOutPixels = IntArray(pixelCount)
                    scratchMaskPixels = IntArray(pixelCount)
                }
                val srcPixels = scratchSrcPixels
                val outPixels = scratchOutPixels
                val maskPixels = scratchMaskPixels
                source.getPixels(srcPixels, 0, w, 0, 0, w, h)

                val lowEdge = (confidenceThreshold - edgeFeather).coerceIn(0.05f, 0.90f)
                val highEdge = (confidenceThreshold + edgeFeather).coerceIn(lowEdge + 0.05f, 0.99f)
                val invSpan = 1f / (highEdge - lowEdge)

                var smoothConf: FloatArray? = null
                var maskW = 0
                var maskH = 0
                var autoCentroidX: Float? = null
                var autoCentroidY: Float? = null

                if (mask != null) {
                    maskW = mask.width
                    maskH = mask.height
                    val maskCount = maskW * maskH
                    if (scratchRawConf.size < maskCount) {
                        scratchRawConf = FloatArray(maskCount)
                        scratchSmoothConf = FloatArray(maskCount)
                    }
                    val rawConf = scratchRawConf
                    val buffer = mask.buffer
                    buffer.rewind()
                    var sumX = 0f
                    var sumY = 0f
                    var sumW = 0f
                    for (i in 0 until maskCount) {
                        val c = buffer.float
                        rawConf[i] = c
                        if (c > 0.55f) {
                            val mx = i % maskW
                            val my = i / maskW
                            sumX += mx * c
                            sumY += my * c
                            sumW += c
                        }
                    }
                    if (sumW > 12f && maskW > 0 && maskH > 0) {
                        autoCentroidX = (sumX / sumW) / maskW.toFloat()
                        autoCentroidY = (sumY / sumW) / maskH.toFloat()
                    }

                    // Fast 3x3 cross-weighted smoothing pass eliminates jagged edges & speckles
                    smoothConf = if (edgeFeather > 0.02f && maskW >= 3 && maskH >= 3) {
                        val dst = scratchSmoothConf
                        for (y in 0 until maskH) {
                            val yUp = (y - 1).coerceAtLeast(0) * maskW
                            val yMid = y * maskW
                            val yDown = (y + 1).coerceAtMost(maskH - 1) * maskW
                            for (x in 0 until maskW) {
                                val xLeft = (x - 1).coerceAtLeast(0)
                                val xRight = (x + 1).coerceAtMost(maskW - 1)
                                val center = rawConf[yMid + x]
                                val sum = center * 4f +
                                    rawConf[yUp + x] + rawConf[yDown + x] +
                                    rawConf[yMid + xLeft] + rawConf[yMid + xRight]
                                dst[yMid + x] = sum * 0.125f
                            }
                        }
                        dst
                    } else {
                        rawConf
                    }
                }

                // Track manual +/- strokes across moving video frames
                var trackedDx = 0f
                var trackedDy = 0f
                val hasManual = manualStrokes.isNotEmpty()
                if (hasManual) {
                    if (trackSubjectMotion) {
                        val offset = updateAndResolveManualTrackingOffset(
                            srcPixels = srcPixels,
                            width = w,
                            height = h,
                            strokes = manualStrokes,
                            autoCentroidX = autoCentroidX,
                            autoCentroidY = autoCentroidY
                        )
                        trackedDx = offset.first
                        trackedDy = offset.second
                    }
                    if (scratchManualBias.size < pixelCount) {
                        scratchManualBias = FloatArray(pixelCount)
                    }
                    rasterizeManualStrokes(
                        strokes = manualStrokes,
                        width = w,
                        height = h,
                        offsetXNorm = trackedDx,
                        offsetYNorm = trackedDy,
                        outBias = scratchManualBias
                    )
                }

                var foregroundCount = 0
                val scaleX = if (maskW > 0) maskW.toFloat() / w.toFloat().coerceAtLeast(1f) else 0f
                val scaleY = if (maskH > 0) maskH.toFloat() / h.toFloat().coerceAtLeast(1f) else 0f
                val manualBias = if (hasManual) scratchManualBias else null

                for (y in 0 until h) {
                    val rowOffset = y * w
                    var y0 = 0
                    var y1 = 0
                    var wy = 0f
                    var row0 = 0
                    var row1 = 0
                    if (smoothConf != null && maskH > 0) {
                        val fy = (y * scaleY).coerceIn(0f, (maskH - 1).toFloat())
                        y0 = fy.toInt()
                        y1 = (y0 + 1).coerceAtMost(maskH - 1)
                        wy = fy - y0
                        row0 = y0 * maskW
                        row1 = y1 * maskW
                    }
                    for (x in 0 until w) {
                        val idx = rowOffset + x
                        var alphaF = if (smoothConf != null && maskW > 0) {
                            val fx = (x * scaleX).coerceIn(0f, (maskW - 1).toFloat())
                            val x0 = fx.toInt()
                            val x1 = (x0 + 1).coerceAtMost(maskW - 1)
                            val wx = fx - x0
                            val c00 = smoothConf[row0 + x0]
                            val c10 = smoothConf[row0 + x1]
                            val c01 = smoothConf[row1 + x0]
                            val c11 = smoothConf[row1 + x1]
                            val top = c00 + (c10 - c00) * wx
                            val bot = c01 + (c11 - c01) * wx
                            val conf = top + (bot - top) * wy
                            val t = ((conf - lowEdge) * invSpan).coerceIn(0f, 1f)
                            t * t * (3f - 2f * t)
                        } else {
                            0f
                        }

                        if (manualBias != null) {
                            val mb = manualBias[idx]
                            if (mb > 0f) {
                                alphaF = max(alphaF, mb.coerceAtMost(1f))
                            } else if (mb < 0f) {
                                alphaF = min(alphaF, (1f + mb).coerceAtLeast(0f))
                            }
                        }

                        val alphaInt = (alphaF * 255f).roundToInt().coerceIn(0, 255)
                        if (alphaInt <= 6) {
                            outPixels[idx] = 0
                            maskPixels[idx] = 0
                        } else {
                            if (alphaInt > 28) foregroundCount++
                            val rgb = srcPixels[idx] and 0x00FFFFFF
                            outPixels[idx] = (alphaInt shl 24) or rgb
                            maskPixels[idx] = (alphaInt shl 24) or 0x00FFFFFF
                        }
                    }
                }

                // Allow small manual strokes (> 0.3% area) while filtering auto-only noise (< 1.5%)
                val minPixels = if (hasManual) (pixelCount * 0.003f).toInt().coerceAtLeast(12) else (pixelCount * 0.015f).toInt()
                if (foregroundCount < minPixels) {
                    return@withLock null
                }

                val cutoutBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                cutoutBmp.setPixels(outPixels, 0, w, 0, 0, w, h)
                val maskBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                maskBmp.setPixels(maskPixels, 0, w, 0, 0, w, h)

                CutoutFrameResult(
                    cutoutBitmap = cutoutBmp,
                    maskBitmap = maskBmp,
                    width = w,
                    height = h,
                    trackedOffsetX = trackedDx,
                    trackedOffsetY = trackedDy
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.w(TAG, "Cutout compositing failed", t)
                null
            }
        }
    }

    /**
     * Tracks the painted manual subject region across frames using coarse-to-fine SAD luma patch
     * matching (works on ANY object) blended with ML Kit subject centroid tracking when available.
     */
    private fun updateAndResolveManualTrackingOffset(
        srcPixels: IntArray,
        width: Int,
        height: Int,
        strokes: List<CutoutBrushStroke>,
        autoCentroidX: Float?,
        autoCentroidY: Float?
    ): Pair<Float, Float> {
        val sig = buildStrokeSignature(strokes)
        val anchor = computeStrokeAnchorCentroid(strokes) ?: return 0f to 0f

        synchronized(trackerLock) {
            if (trackerStrokeSignature != sig || refPatchLuma == null) {
                trackerStrokeSignature = sig
                refAnchorNormX = anchor.first
                refAnchorNormY = anchor.second
                trackedNormX = anchor.first
                trackedNormY = anchor.second
                refPatchW = TRACK_PATCH_SIZE
                refPatchH = TRACK_PATCH_SIZE
                refPatchLuma = extractLumaPatch(srcPixels, width, height, anchor.first, anchor.second, TRACK_PATCH_SIZE)
                refAutoCentroidX = autoCentroidX
                refAutoCentroidY = autoCentroidY
                smoothedOffsetX = 0f
                smoothedOffsetY = 0f
                return 0f to 0f
            }

            val refPatch = refPatchLuma ?: return 0f to 0f
            val patchSide = refPatchW

            // Verify reference patch has meaningful texture; flat patches stay locked without drifting
            var minLuma = 255
            var maxLuma = 0
            for (v in refPatch) {
                if (v < minLuma) minLuma = v
                if (v > maxLuma) maxLuma = v
            }
            val hasPatchTexture = (maxLuma - minLuma) >= 10

            // Search window around previous tracked center (~18% of frame)
            val searchRadiusPx = (min(width, height) * 0.18f).roundToInt().coerceIn(8, 28)
            val curCxPx = (trackedNormX * width).roundToInt()
            val curCyPx = (trackedNormY * height).roundToInt()

            var bestX = curCxPx
            var bestY = curCyPx
            var bestSad = if (hasPatchTexture) {
                computePatchSad(srcPixels, width, height, curCxPx, curCyPx, refPatch, patchSide)
            } else {
                Long.MAX_VALUE
            }
            var bestDistSq = 0

            if (hasPatchTexture) {
                // Coarse pass (step = 3px) with minimum-displacement tie breaking
                var dy = -searchRadiusPx
                while (dy <= searchRadiusPx) {
                    var dx = -searchRadiusPx
                    while (dx <= searchRadiusPx) {
                        val candX = curCxPx + dx
                        val candY = curCyPx + dy
                        val sad = computePatchSad(srcPixels, width, height, candX, candY, refPatch, patchSide)
                        val distSq = dx * dx + dy * dy
                        if (sad < bestSad || (sad == bestSad && distSq < bestDistSq)) {
                            bestSad = sad
                            bestX = candX
                            bestY = candY
                            bestDistSq = distSq
                        }
                        dx += 3
                    }
                    dy += 3
                }

                // Fine 1px refinement around coarse winner
                val fineBaseX = bestX
                val fineBaseY = bestY
                for (fy in -2..2) {
                    for (fx in -2..2) {
                        val candX = fineBaseX + fx
                        val candY = fineBaseY + fy
                        val sad = computePatchSad(srcPixels, width, height, candX, candY, refPatch, patchSide)
                        val distSq = (candX - curCxPx) * (candX - curCxPx) + (candY - curCyPx) * (candY - curCyPx)
                        if (sad < bestSad || (sad == bestSad && distSq < bestDistSq)) {
                            bestSad = sad
                            bestX = candX
                            bestY = candY
                            bestDistSq = distSq
                        }
                    }
                }
            }

            val patchNewX = (bestX.toFloat() / width.toFloat().coerceAtLeast(1f)).coerceIn(0.05f, 0.95f)
            val patchNewY = (bestY.toFloat() / height.toFloat().coerceAtLeast(1f)).coerceIn(0.05f, 0.95f)
            val avgPixelDiff = if (hasPatchTexture) {
                bestSad.toFloat() / (patchSide * patchSide).coerceAtLeast(1).toFloat()
            } else {
                999f
            }

            var rawOffsetX = if (hasPatchTexture && avgPixelDiff < 44f) patchNewX - refAnchorNormX else smoothedOffsetX
            var rawOffsetY = if (hasPatchTexture && avgPixelDiff < 44f) patchNewY - refAnchorNormY else smoothedOffsetY

            // Blend with ML Kit subject centroid delta when available for rock-solid person tracking
            val baseAutoX = refAutoCentroidX
            val baseAutoY = refAutoCentroidY
            if (autoCentroidX != null && autoCentroidY != null) {
                if (baseAutoX == null || baseAutoY == null) {
                    refAutoCentroidX = autoCentroidX
                    refAutoCentroidY = autoCentroidY
                } else {
                    val autoDx = (autoCentroidX - baseAutoX).coerceIn(-0.45f, 0.45f)
                    val autoDy = (autoCentroidY - baseAutoY).coerceIn(-0.45f, 0.45f)
                    rawOffsetX = if (hasPatchTexture) rawOffsetX * 0.55f + autoDx * 0.45f else autoDx
                    rawOffsetY = if (hasPatchTexture) rawOffsetY * 0.55f + autoDy * 0.45f else autoDy
                }
            }

            // Responsive exponential smoothing locks tightly onto motion while damping 1px jitter
            smoothedOffsetX = (smoothedOffsetX * 0.30f + rawOffsetX * 0.70f).coerceIn(-0.45f, 0.45f)
            smoothedOffsetY = (smoothedOffsetY * 0.30f + rawOffsetY * 0.70f).coerceIn(-0.45f, 0.45f)
            trackedNormX = (refAnchorNormX + smoothedOffsetX).coerceIn(0.05f, 0.95f)
            trackedNormY = (refAnchorNormY + smoothedOffsetY).coerceIn(0.05f, 0.95f)

            return smoothedOffsetX to smoothedOffsetY
        }
    }

    private fun extractLumaPatch(
        pixels: IntArray,
        w: Int,
        h: Int,
        normX: Float,
        normY: Float,
        patchSide: Int
    ): IntArray {
        val out = IntArray(patchSide * patchSide)
        val cx = (normX * w).roundToInt()
        val cy = (normY * h).roundToInt()
        val half = patchSide / 2
        for (py in 0 until patchSide) {
            val sy = (cy - half + py).coerceIn(0, h - 1)
            val row = sy * w
            val pRow = py * patchSide
            for (px in 0 until patchSide) {
                val sx = (cx - half + px).coerceIn(0, w - 1)
                val c = pixels[row + sx]
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                out[pRow + px] = (r * 77 + g * 150 + b * 29) ushr 8
            }
        }
        return out
    }

    private fun computePatchSad(
        pixels: IntArray,
        w: Int,
        h: Int,
        cx: Int,
        cy: Int,
        refPatch: IntArray,
        patchSide: Int
    ): Long {
        val half = patchSide / 2
        var sad = 0L
        var py = 0
        while (py < patchSide) {
            val sy = (cy - half + py).coerceIn(0, h - 1)
            val row = sy * w
            val pRow = py * patchSide
            var px = 0
            while (px < patchSide) {
                val sx = (cx - half + px).coerceIn(0, w - 1)
                val c = pixels[row + sx]
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                val luma = (r * 77 + g * 150 + b * 29) ushr 8
                sad += abs(luma - refPatch[pRow + px])
                px += 2
            }
            py += 2
        }
        // Scale back to full patch area equivalent for threshold consistency
        return sad * 4L
    }

    suspend fun releaseRetriever() {
        retrieverMutex.withLock {
            runCatching { pooledRetriever?.release() }
            pooledRetriever = null
            pooledSourceKey = null
        }
    }

    private fun buildCacheKey(
        uriString: String,
        localPath: String?,
        bucketMs: Long,
        confidenceThreshold: Float,
        edgeFeather: Float,
        maxDimension: Int
    ): String {
        val sourceId = localPath?.takeIf { it.isNotBlank() } ?: uriString
        return "$sourceId|$bucketMs|${(confidenceThreshold * 100).roundToInt()}|${(edgeFeather * 100).roundToInt()}|$maxDimension"
    }

    private suspend fun runSegmentationMask(bitmap: Bitmap): MaskData? =
        suspendCancellableCoroutine { cont ->
            try {
                val activeSegmenter = segmenter
                if (activeSegmenter == null) {
                    if (cont.isActive) cont.resume(null)
                    return@suspendCancellableCoroutine
                }
                val input = InputImage.fromBitmap(bitmap, 0)
                activeSegmenter.process(input)
                    .addOnSuccessListener { result ->
                        if (cont.isActive) {
                            cont.resume(
                                MaskData(
                                    buffer = result.buffer,
                                    width = result.width,
                                    height = result.height
                                )
                            )
                        }
                    }
                    .addOnFailureListener { err ->
                        Log.w(TAG, "ML Kit Selfie Segmentation failed: ${err.message}")
                        if (cont.isActive) cont.resume(null)
                    }
            } catch (t: Throwable) {
                Log.w(TAG, "Segmentation invocation failed", t)
                if (cont.isActive) cont.resume(null)
            }
        }

    private suspend fun decodeSourceFramePooled(
        uriString: String,
        localPath: String?,
        isImage: Boolean,
        timestampUs: Long,
        maxDimension: Int
    ): Bitmap? {
        val localFile = localPath?.let { File(it) }?.takeIf { it.exists() }
        val uri = runCatching { Uri.parse(uriString) }.getOrNull()
        if (isImage) {
            return withContext(Dispatchers.IO) {
                runCatching {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                    val raw = when {
                        localFile != null -> BitmapFactory.decodeFile(localFile.absolutePath, opts)
                        uri != null -> context.contentResolver.openInputStream(uri)?.use {
                            BitmapFactory.decodeStream(it, null, opts)
                        }
                        else -> null
                    } ?: return@runCatching null
                    scaleDown(raw, maxDimension)
                }.getOrNull()
            }
        }

        val sourceKey = localFile?.absolutePath ?: uri?.toString() ?: return null
        return retrieverMutex.withLock {
            withContext(Dispatchers.IO) {
                try {
                    var retriever = pooledRetriever
                    if (retriever == null || pooledSourceKey != sourceKey) {
                        runCatching { retriever?.release() }
                        retriever = MediaMetadataRetriever()
                        when {
                            localFile != null -> retriever.setDataSource(localFile.absolutePath)
                            uri != null -> retriever.setDataSource(context, uri)
                            else -> return@withContext null
                        }
                        pooledRetriever = retriever
                        pooledSourceKey = sourceKey
                    }

                    val safeUs = timestampUs.coerceAtLeast(0L)
                    decodeFrameExactWithFallback(retriever, safeUs, maxDimension)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Log.w(TAG, "Frame decode for cutout failed", t)
                    runCatching { pooledRetriever?.release() }
                    pooledRetriever = null
                    pooledSourceKey = null
                    null
                }
            }
        }
    }

    private fun decodeFrameExactWithFallback(
        retriever: MediaMetadataRetriever,
        safeUs: Long,
        maxDimension: Int
    ): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            return retriever.getScaledFrameAtTime(
                safeUs,
                MediaMetadataRetriever.OPTION_CLOSEST,
                maxDimension,
                maxDimension
            ) ?: retriever.getScaledFrameAtTime(
                safeUs,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                maxDimension,
                maxDimension
            )
        }
        val raw = retriever.getFrameAtTime(safeUs, MediaMetadataRetriever.OPTION_CLOSEST)
            ?: retriever.getFrameAtTime(safeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            ?: return null
        return scaleDown(raw, maxDimension)
    }

    private fun scaleDown(src: Bitmap, maxDim: Int): Bitmap {
        val largest = maxOf(src.width, src.height)
        if (largest <= maxDim || largest <= 0) return src
        val ratio = maxDim.toFloat() / largest.toFloat()
        val w = (src.width * ratio).roundToInt().coerceAtLeast(1)
        val h = (src.height * ratio).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(src, w, h, true)
        if (scaled !== src) src.recycle()
        return scaled
    }

    private data class MaskData(
        val buffer: ByteBuffer,
        val width: Int,
        val height: Int
    )

    companion object {
        const val LIVE_PLAYBACK_MAX_DIM = 160
        const val DEFAULT_PREVIEW_MAX_DIM = 288
        const val DEFAULT_BUCKET_INTERVAL_US = 100_000L
        const val PAUSED_BUCKET_INTERVAL_US = 50_000L
        const val EXPORT_BUCKET_INTERVAL_US = 80_000L
        const val MIN_BUCKET_INTERVAL_US = 40_000L
        private const val TRACK_PATCH_SIZE = 20

        fun buildStrokeSignature(strokes: List<CutoutBrushStroke>): String {
            if (strokes.isEmpty()) return ""
            return strokes.joinToString(";") { s ->
                "${s.id}:${if (s.isAdd) "+" else "-"}:${s.points.size}:${(s.radiusNorm * 1000).roundToInt()}"
            }
        }

        fun computeStrokeAnchorCentroid(strokes: List<CutoutBrushStroke>): Pair<Float, Float>? {
            val addPoints = strokes.filter { it.isAdd }.flatMap { it.points }
            val pts = if (addPoints.isNotEmpty()) addPoints else strokes.flatMap { it.points }
            if (pts.isEmpty()) return null
            var sx = 0f
            var sy = 0f
            for (p in pts) {
                sx += p.x.coerceIn(0f, 1f)
                sy += p.y.coerceIn(0f, 1f)
            }
            return (sx / pts.size).coerceIn(0.05f, 0.95f) to (sy / pts.size).coerceIn(0.05f, 0.95f)
        }

        /**
         * Rasterizes manual +/- brush strokes (shifted by the tracked motion offset) into a
         * signed bias buffer: positive (0..+1) adds subject, negative (-1..0) erases subject,
         * with smooth radial falloff at brush edges.
         */
        fun rasterizeManualStrokes(
            strokes: List<CutoutBrushStroke>,
            width: Int,
            height: Int,
            offsetXNorm: Float,
            offsetYNorm: Float,
            outBias: FloatArray
        ) {
            val count = width * height
            for (i in 0 until count) outBias[i] = 0f
            if (strokes.isEmpty() || width <= 0 || height <= 0) return

            val minDim = min(width, height).toFloat().coerceAtLeast(1f)
            for (stroke in strokes) {
                val pts = stroke.points
                if (pts.isEmpty()) continue
                val radiusPx = (stroke.radiusNorm.coerceIn(0.015f, 0.25f) * minDim).coerceAtLeast(2.5f)
                val innerR = radiusPx * 0.65f
                val featherSpan = (radiusPx - innerR).coerceAtLeast(1f)
                val radiusSq = radiusPx * radiusPx
                val sign = if (stroke.isAdd) 1f else -1f

                // Stamp along every segment so fast drags never leave gaps
                val segmentCount = if (pts.size == 1) 1 else pts.size - 1
                for (segIdx in 0 until segmentCount) {
                    val p0 = pts[segIdx]
                    val p1 = if (pts.size == 1) p0 else pts[segIdx + 1]
                    val x0 = (p0.x + offsetXNorm) * width
                    val y0 = (p0.y + offsetYNorm) * height
                    val x1 = (p1.x + offsetXNorm) * width
                    val y1 = (p1.y + offsetYNorm) * height
                    val segLen = hypot((x1 - x0).toDouble(), (y1 - y0).toDouble()).toFloat()
                    val stepPx = (radiusPx * 0.35f).coerceAtLeast(1.5f)
                    val steps = max(1, (segLen / stepPx).roundToInt())

                    for (s in 0..steps) {
                        val t = if (steps == 0) 0f else s.toFloat() / steps.toFloat()
                        val cx = x0 + (x1 - x0) * t
                        val cy = y0 + (y1 - y0) * t
                        val minX = (cx - radiusPx).toInt().coerceIn(0, width - 1)
                        val maxX = (cx + radiusPx).toInt().coerceIn(0, width - 1)
                        val minY = (cy - radiusPx).toInt().coerceIn(0, height - 1)
                        val maxY = (cy + radiusPx).toInt().coerceIn(0, height - 1)

                        for (py in minY..maxY) {
                            val dy = py - cy
                            val dySq = dy * dy
                            val row = py * width
                            for (px in minX..maxX) {
                                val dx = px - cx
                                val dSq = dx * dx + dySq
                                if (dSq <= radiusSq) {
                                    val strength = if (dSq <= innerR * innerR) {
                                        1f
                                    } else {
                                        val dist = sqrt(dSq)
                                        val u = (1f - (dist - innerR) / featherSpan).coerceIn(0f, 1f)
                                        u * u * (3f - 2f * u)
                                    }
                                    val idx = row + px
                                    val signed = sign * strength
                                    if (stroke.isAdd) {
                                        if (signed > outBias[idx]) outBias[idx] = signed
                                    } else {
                                        if (signed < outBias[idx]) outBias[idx] = signed
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        fun computeClipSourceTimestampUs(
            playheadUs: Long,
            clipTimelineStartUs: Long,
            clipSourceStartUs: Long,
            clipSpeed: Float,
            clipSourceEndUs: Long? = null
        ): Long {
            val localElapsedUs = (playheadUs - clipTimelineStartUs).coerceAtLeast(0L)
            val safeSpeed = clipSpeed.coerceIn(0.1f, 8f)
            val rawSourceUs = (clipSourceStartUs + (localElapsedUs * safeSpeed).toLong()).coerceAtLeast(0L)
            val maxUs = clipSourceEndUs?.takeIf { it > clipSourceStartUs }
            return if (maxUs != null) rawSourceUs.coerceAtMost(maxUs) else rawSourceUs
        }

        fun quantizeTimestampBucketUs(
            timestampUs: Long,
            bucketIntervalUs: Long = DEFAULT_BUCKET_INTERVAL_US
        ): Long {
            val safeBucket = bucketIntervalUs.coerceAtLeast(MIN_BUCKET_INTERVAL_US)
            val safeUs = timestampUs.coerceAtLeast(0L)
            return (safeUs / safeBucket) * safeBucket
        }
    }
}
