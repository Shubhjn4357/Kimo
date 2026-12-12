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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

private const val TAG = "SubjectCutoutMaskEngine"

/**
 * On-device ML Kit Selfie Segmentation engine for real-time Behind-Subject Typography cutouts.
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

    // Cache up to 16 cutout frames (~6MB total at 320px) for instant scrubbing & template playback
    private val cutoutCache = object : LruCache<String, Bitmap>(16) {
        override fun entryRemoved(evicted: Boolean, key: String?, oldValue: Bitmap?, newValue: Bitmap?) {
            // Keep GC safe while compose may still hold a frame reference briefly
        }
    }

    suspend fun extractForegroundCutoutFromMedia(
        uriString: String,
        localPath: String?,
        isImage: Boolean,
        timestampUs: Long,
        confidenceThreshold: Float = 0.52f,
        edgeFeather: Float = 0.18f,
        maxDimension: Int = 360
    ): Bitmap? = withContext(Dispatchers.Default) {
        val bucketMs = if (isImage) 0L else (timestampUs / 250_000L) * 250L
        val cacheKey = "$uriString|$bucketMs|${(confidenceThreshold * 100).roundToInt()}|${(edgeFeather * 100).roundToInt()}"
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
