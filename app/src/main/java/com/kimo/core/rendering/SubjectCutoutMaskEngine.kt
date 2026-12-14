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
import java.io.File
import java.nio.ByteBuffer
import kotlin.coroutines.resume
import kotlin.math.roundToInt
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
 * On-device ML Kit Selfie Segmentation engine for real-time & export Behind-Subject Typography
 * and Clip Subject Cutouts.
 *
 * Uses a pooled per-source [MediaMetadataRetriever] with `OPTION_CLOSEST` frame-accurate decoding,
 * unified quantization buckets, 3x3 edge alpha smoothing, and clean transparent-pixel zeroing so
 * foreground subjects stay tightly locked to live playback with zero keyframe jumping or halo glitching.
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

    // 40-frame LRU cache (~8-10MB max at 288px) for instant playback & scrubbing cache hits
    private val cutoutCache = object : LruCache<String, Bitmap>(40) {
        override fun entryRemoved(evicted: Boolean, key: String?, oldValue: Bitmap?, newValue: Bitmap?) {
            // Keep GC safe while Compose/export may still hold a reference briefly
        }
    }

    /**
     * Synchronous zero-latency RAM cache lookup so Compose can immediately swap to cached cutout
     * frames without suspending or flashing a stale frame.
     */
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
        bucketIntervalUs: Long = DEFAULT_BUCKET_INTERVAL_US
    ): Bitmap? = withContext(Dispatchers.Default) {
        val safeUs = timestampUs.coerceAtLeast(0L)
        val bucketUs = if (isImage) 0L else quantizeTimestampBucketUs(safeUs, bucketIntervalUs)
        val bucketMs = bucketUs / 1_000L
        val cacheKey = buildCacheKey(uriString, localPath, bucketMs, confidenceThreshold, edgeFeather, maxDimension)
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
            val cutout = extractForegroundCutout(
                source = sourceBitmap,
                confidenceThreshold = confidenceThreshold,
                edgeFeather = edgeFeather
            )
            if (cutout != null) {
                cutoutCache.put(cacheKey, cutout)
            }
            cutout
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.w(TAG, "Cutout extraction from media failed", t)
            null
        } finally {
            if (!sourceBitmap.isRecycled) sourceBitmap.recycle()
        }
    }

    /**
     * Proactively pre-warms upcoming quantized cutout frames ahead of the playhead using the
     * exact same [bucketIntervalUs] quantization so playback hits the LRU cache seamlessly.
     */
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

    /**
     * Blocking bounded helper for Media3 Transformer export BitmapOverlay off-main-thread rendering.
     */
    fun extractForegroundCutoutBlocking(
        uriString: String,
        localPath: String?,
        isImage: Boolean,
        timestampUs: Long,
        confidenceThreshold: Float = 0.52f,
        edgeFeather: Float = 0.18f,
        maxDimension: Int = 420,
        timeoutMs: Long = 800L
    ): Bitmap? {
        val bucketUs = if (isImage) 0L else quantizeTimestampBucketUs(timestampUs, EXPORT_BUCKET_INTERVAL_US)
        val bucketMs = bucketUs / 1_000L
        val cacheKey = buildCacheKey(uriString, localPath, bucketMs, confidenceThreshold, edgeFeather, maxDimension)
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
                        bucketIntervalUs = EXPORT_BUCKET_INTERVAL_US
                    )
                }
            }
        }.getOrNull()
    }

    suspend fun extractForegroundCutout(
        source: Bitmap,
        confidenceThreshold: Float = 0.52f,
        edgeFeather: Float = 0.18f
    ): Bitmap? = withContext(Dispatchers.Default) {
        val mask = runSegmentationMask(source) ?: return@withContext null
        try {
            val w = source.width
            val h = source.height
            val maskW = mask.width
            val maskH = mask.height
            val buffer = mask.buffer
            buffer.rewind()

            val srcPixels = IntArray(w * h)
            source.getPixels(srcPixels, 0, w, 0, 0, w, h)
            val outPixels = IntArray(w * h)

            val lowEdge = (confidenceThreshold - edgeFeather).coerceIn(0.05f, 0.90f)
            val highEdge = (confidenceThreshold + edgeFeather).coerceIn(lowEdge + 0.05f, 0.99f)
            val invSpan = 1f / (highEdge - lowEdge)

            val rawConf = FloatArray(maskW * maskH)
            for (i in rawConf.indices) {
                rawConf[i] = buffer.float
            }

            // Fast 3x3 cross-weighted smoothing pass on the confidence mask eliminates jagged pixel blocks
            // and background speckles around hair/shoulders.
            val smoothConf = if (edgeFeather > 0.02f && maskW >= 3 && maskH >= 3) {
                val dst = FloatArray(maskW * maskH)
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

            var foregroundCount = 0
            val scaleX = maskW.toFloat() / w.toFloat().coerceAtLeast(1f)
            val scaleY = maskH.toFloat() / h.toFloat().coerceAtLeast(1f)
            for (y in 0 until h) {
                val fy = (y * scaleY).coerceIn(0f, (maskH - 1).toFloat())
                val y0 = fy.toInt()
                val y1 = (y0 + 1).coerceAtMost(maskH - 1)
                val wy = fy - y0
                val row0 = y0 * maskW
                val row1 = y1 * maskW
                val rowOffset = y * w
                for (x in 0 until w) {
                    val fx = (x * scaleX).coerceIn(0f, (maskW - 1).toFloat())
                    val x0 = fx.toInt()
                    val x1 = (x0 + 1).coerceAtMost(maskW - 1)
                    val wx = fx - x0
                    // Bilinear mask sampling prevents blocky stair-step edges when mask != source size
                    val c00 = smoothConf[row0 + x0]
                    val c10 = smoothConf[row0 + x1]
                    val c01 = smoothConf[row1 + x0]
                    val c11 = smoothConf[row1 + x1]
                    val top = c00 + (c10 - c00) * wx
                    val bot = c01 + (c11 - c01) * wx
                    val conf = top + (bot - top) * wy

                    val t = ((conf - lowEdge) * invSpan).coerceIn(0f, 1f)
                    val smoothAlpha = t * t * (3f - 2f * t)
                    val alphaInt = (smoothAlpha * 255f).roundToInt().coerceIn(0, 255)
                    if (alphaInt <= 6) {
                        // Strictly zero transparent pixels so GPU linear filtering never bleeds background fringe
                        outPixels[rowOffset + x] = 0
                    } else {
                        if (alphaInt > 28) foregroundCount++
                        val rgb = srcPixels[rowOffset + x] and 0x00FFFFFF
                        outPixels[rowOffset + x] = (alphaInt shl 24) or rgb
                    }
                }
            }

            // If no clear subject was detected (< 2% foreground), return null so text stays cleanly visible
            if (foregroundCount < (w * h * 0.02f).toInt()) {
                return@withContext null
            }

            Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.w(TAG, "Cutout compositing failed", t)
            null
        }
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
                    // Reset broken retriever session on error so next request recovers cleanly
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
        const val DEFAULT_PREVIEW_MAX_DIM = 288
        const val DEFAULT_BUCKET_INTERVAL_US = 100_000L
        const val PAUSED_BUCKET_INTERVAL_US = 50_000L
        const val EXPORT_BUCKET_INTERVAL_US = 80_000L
        const val MIN_BUCKET_INTERVAL_US = 40_000L

        /**
         * Maps timeline [playheadUs] to the clip's exact underlying media source timestamp,
         * accounting for clip placement, trim start (`sourceStartUs`), playback `speed`, and
         * optional trim end (`sourceEndUs`).
         */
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

        /**
         * Quantizes a source timestamp onto a deterministic bucket boundary so live requests
         * and prewarm lookahead always share the exact same cache keys.
         */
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
