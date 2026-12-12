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
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield

private const val TAG = "SubjectCutoutMaskEngine"

/**
 * On-device ML Kit Selfie Segmentation engine for real-time & export Behind-Subject Typography cutouts.
 *
 * Produces a transparent-background foreground subject RGBA bitmap with smoothstep edge feathering
 * so Layer 2 (animated typography) sits cleanly behind Layer 3 (person head/shoulders) on top of
 * Layer 1 (full video frame).
 */
class SubjectCutoutMaskEngine(
    private val context: Context
) {
    private val segmenter: Segmenter by lazy {
        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.STREAM_MODE)
            .build()
        Segmentation.getClient(options)
    }

    // Expanded 24-frame LRU cache (~9MB max at 340px) for zero-stutter scrubbing & lookahead playback
    private val cutoutCache = object : LruCache<String, Bitmap>(24) {
        override fun entryRemoved(evicted: Boolean, key: String?, oldValue: Bitmap?, newValue: Bitmap?) {
            // Keep GC safe while compose/export may still hold a frame reference briefly
        }
    }

    suspend fun extractForegroundCutoutFromMedia(
        uriString: String,
        localPath: String?,
        isImage: Boolean,
        timestampUs: Long,
        confidenceThreshold: Float = 0.52f,
        edgeFeather: Float = 0.18f,
        maxDimension: Int = 360,
        bucketIntervalUs: Long = 250_000L
    ): Bitmap? = withContext(Dispatchers.Default) {
        val safeBucketUs = bucketIntervalUs.coerceAtLeast(100_000L)
        val bucketMs = if (isImage) 0L else (timestampUs / safeBucketUs) * (safeBucketUs / 1_000L)
        val cacheKey = buildCacheKey(uriString, localPath, bucketMs, confidenceThreshold, edgeFeather, maxDimension)
        cutoutCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return@withContext it }

        val sourceBitmap = withContext(Dispatchers.IO) {
            decodeSourceFrame(uriString, localPath, isImage, timestampUs, maxDimension)
        } ?: return@withContext null

        try {
            val cutout = extractForegroundCutout(
                source = sourceBitmap,
                confidenceThreshold = confidenceThreshold,
                edgeFeather = edgeFeather
            )
            if (cutout != null) {
                cutoutCache.put(cacheKey, cutout)
            }
            cutout
        } finally {
            if (!sourceBitmap.isRecycled) sourceBitmap.recycle()
        }
    }

    /**
     * Proactively pre-warms upcoming quantized cutout frames ahead of the playhead so continuous
     * playback and fast scrubbing hit the LRU cache immediately without frame drops.
     */
    suspend fun prewarmCutoutsAround(
        uriString: String,
        localPath: String?,
        isImage: Boolean,
        centerUs: Long,
        durationUs: Long,
        confidenceThreshold: Float = 0.52f,
        edgeFeather: Float = 0.18f,
        maxDimension: Int = 340,
        stepUs: Long = 350_000L,
        lookaheadSteps: Int = 3
    ) = withContext(Dispatchers.Default) {
        if (isImage) return@withContext
        val maxUs = durationUs.coerceAtLeast(centerUs)
        for (step in 1..lookaheadSteps) {
            ensureActive()
            val targetUs = (centerUs + step * stepUs).coerceAtMost(maxUs)
            val bucketMs = (targetUs / 250_000L) * 250L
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
                        maxDimension = maxDimension
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {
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
        timeoutMs: Long = 700L
    ): Bitmap? {
        val bucketMs = if (isImage) 0L else (timestampUs / 200_000L) * 200L
        val cacheKey = buildCacheKey(uriString, localPath, bucketMs, confidenceThreshold, edgeFeather, maxDimension)
        cutoutCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return it }

        return runCatching {
            runBlocking(Dispatchers.Default) {
                withTimeoutOrNull(timeoutMs) {
                    extractForegroundCutoutFromMedia(
                        uriString = uriString,
                        localPath = localPath,
                        isImage = isImage,
                        timestampUs = timestampUs,
                        confidenceThreshold = confidenceThreshold,
                        edgeFeather = edgeFeather,
                        maxDimension = maxDimension,
                        bucketIntervalUs = 200_000L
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

            val confArray = FloatArray(maskW * maskH)
            for (i in confArray.indices) {
                confArray[i] = buffer.float
            }

            var foregroundCount = 0
            for (y in 0 until h) {
                val my = ((y.toFloat() / h) * maskH).toInt().coerceIn(0, maskH - 1)
                val maskRowOffset = my * maskW
                val rowOffset = y * w
                for (x in 0 until w) {
                    val mx = ((x.toFloat() / w) * maskW).toInt().coerceIn(0, maskW - 1)
                    val conf = confArray[maskRowOffset + mx]
                    val t = ((conf - lowEdge) * invSpan).coerceIn(0f, 1f)
                    // Cubic smoothstep for soft anti-aliased hair/shoulder transitions
                    val smoothAlpha = t * t * (3f - 2f * t)
                    val alphaInt = (smoothAlpha * 255f).roundToInt().coerceIn(0, 255)
                    if (alphaInt > 24) foregroundCount++
                    val rgb = srcPixels[rowOffset + x] and 0x00FFFFFF
                    outPixels[rowOffset + x] = (alphaInt shl 24) or rgb
                }
            }

            // If no clear subject was detected (< 2% foreground), return null so text stays cleanly visible
            if (foregroundCount < (w * h * 0.02f).toInt()) {
                return@withContext null
            }

            Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
        } catch (e: Exception) {
            Log.w(TAG, "Cutout compositing failed", e)
            null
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
                val input = InputImage.fromBitmap(bitmap, 0)
                segmenter.process(input)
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
            } catch (e: Exception) {
                Log.w(TAG, "Segmentation invocation failed", e)
                if (cont.isActive) cont.resume(null)
            }
        }

    private fun decodeSourceFrame(
        uriString: String,
        localPath: String?,
        isImage: Boolean,
        timestampUs: Long,
        maxDimension: Int
    ): Bitmap? {
        val localFile = localPath?.let { File(it) }?.takeIf { it.exists() }
        val uri = runCatching { Uri.parse(uriString) }.getOrNull()
        if (isImage) {
            return runCatching {
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                val raw = when {
                    localFile != null -> BitmapFactory.decodeFile(localFile.absolutePath, opts)
                    uri != null -> context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, opts)
                    }
                    else -> null
                } ?: return null
                scaleDown(raw, maxDimension)
            }.getOrNull()
        }

        val retriever = MediaMetadataRetriever()
        return try {
            when {
                localFile != null -> retriever.setDataSource(localFile.absolutePath)
                uri != null -> retriever.setDataSource(context, uri)
                else -> return null
            }
            val safeUs = timestampUs.coerceAtLeast(0L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    safeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    maxDimension,
                    maxDimension
                )
            } else {
                retriever.getFrameAtTime(safeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { raw ->
                    scaleDown(raw, maxDimension)
                }
            }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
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
}
