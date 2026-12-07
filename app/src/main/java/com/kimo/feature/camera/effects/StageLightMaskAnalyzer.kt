package com.kimo.feature.camera.effects

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.ByteBufferExtractor
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.imagesegmenter.ImageSegmenter
import com.google.mediapipe.tasks.vision.imagesegmenter.ImageSegmenterResult
import java.io.File
import java.io.FileInputStream
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Decoupled CameraX [ImageAnalysis.Analyzer] running MediaPipe [ImageSegmenter] in
 * [RunningMode.LIVE_STREAM] (~20–30 FPS with GPU delegate -> CPU fallback) and writing
 * single-channel uint8 person confidence masks + smoothed spotlight centroids into
 * [DoubleBufferedMaskStore] with zero per-frame allocations.
 *
 * - Supports both on-demand installed model files (`modelFile`) and bundled `assets/selfie_segmenter.tflite`.
 * - Thermal guard: when [isEnabled] is false, closes [ImageProxy] immediately with 0 CPU/NPU work.
 */
class StageLightMaskAnalyzer(
    context: Context,
    private val maskStore: DoubleBufferedMaskStore,
    private val modelFile: File? = null,
    isFrontCamera: Boolean = false,
    private val maxMaskDim: Int = 256
) : ImageAnalysis.Analyzer {

    @Volatile
    var isEnabled: Boolean = false

    @Volatile
    var isFrontCamera: Boolean = isFrontCamera

    private val segmenter: ImageSegmenter? = createSegmenter(context)

    val isModelReady: Boolean
        get() = segmenter != null

    // Pre-allocated alternating upright bitmaps prevent GC churn and mid-inference mutation
    private var rawBitmap: Bitmap? = null
    private val inputRing = arrayOfNulls<Bitmap>(2)
    private val inputCanvas = arrayOfNulls<Canvas>(2)
    private var ringIndex = 0
    private val drawMatrix = Matrix()
    private val bilinearPaint = Paint(Paint.FILTER_BITMAP_FLAG)

    private var lastSubmittedMs = 0L
    private var prevMask: FloatArray? = null

    private fun createSegmenter(context: Context): ImageSegmenter? {
        val hasModelFile = modelFile != null && modelFile.exists() && modelFile.length() > 16_384L
        val hasAssetModel = !hasModelFile && runCatching {
            context.assets.open(MODEL_ASSET).use { true }
        }.getOrDefault(false)
        if (!hasModelFile && !hasAssetModel) return null

        return try {
            buildSegmenter(context, Delegate.GPU, hasModelFile)
        } catch (gpuErr: Throwable) {
            Log.d(TAG, "MediaPipe GPU delegate unavailable, falling back to CPU: ${gpuErr.message}")
            try {
                buildSegmenter(context, Delegate.CPU, hasModelFile)
            } catch (cpuErr: Throwable) {
                Log.w(TAG, "Failed to initialize LIVE_STREAM ImageSegmenter: ${cpuErr.message}")
                null
            }
        }
    }

    private fun buildSegmenter(
        context: Context,
        delegate: Delegate,
        useModelFile: Boolean
    ): ImageSegmenter {
        val baseBuilder = BaseOptions.builder().setDelegate(delegate)
        if (useModelFile && modelFile != null) {
            baseBuilder.setModelAssetBuffer(mapFileReadOnly(modelFile))
        } else {
            baseBuilder.setModelAssetPath(MODEL_ASSET)
        }
        val options = ImageSegmenter.ImageSegmenterOptions.builder()
            .setBaseOptions(baseBuilder.build())
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setOutputCategoryMask(false)
            .setOutputConfidenceMasks(true)
            .setResultListener(::onSegmentationResult)
            .setErrorListener { err -> Log.w(TAG, "Live segmentation frame error: ${err.message}") }
            .build()
        return ImageSegmenter.createFromOptions(context, options)
    }

    override fun analyze(imageProxy: ImageProxy) {
        try {
            val seg = segmenter
            if (!isEnabled || seg == null) return

            val srcW = imageProxy.width
            val srcH = imageProxy.height
            if (srcW <= 0 || srcH <= 0) return
            val rotDeg = imageProxy.imageInfo.rotationDegrees

            // 1. Copy RGBA_8888 plane into reusable bitmap (handles rowStride padding safely)
            val plane = imageProxy.planes[0]
            var ownedTempBitmap: Bitmap? = null
            val srcBitmap = if (plane.rowStride == srcW * 4) {
                val bmp = rawBitmap?.takeIf { it.width == srcW && it.height == srcH && !it.isRecycled }
                    ?: Bitmap.createBitmap(srcW, srcH, Bitmap.Config.ARGB_8888).also { rawBitmap = it }
                plane.buffer.rewind()
                bmp.copyPixelsFromBuffer(plane.buffer)
                bmp
            } else {
                imageProxy.toBitmap().also { ownedTempBitmap = it }
            }

            try {
                // 2. Compute upright downscaled dimensions (max 256px) matching 16:9 screen aspect
                val rotated = (rotDeg == 90 || rotDeg == 270)
                val uprightW = if (rotated) srcH else srcW
                val uprightH = if (rotated) srcW else srcH
                val scale = maxMaskDim.toFloat() / max(uprightW, uprightH).toFloat()
                val dstW = (uprightW * scale).roundToInt().coerceAtLeast(16)
                val dstH = (uprightH * scale).roundToInt().coerceAtLeast(16)

                // 3. Alternate between two pre-allocated input bitmaps for async LIVE_STREAM safety
                val slot = ringIndex
                ringIndex = 1 - ringIndex
                val targetBmp = inputRing[slot]?.takeIf { it.width == dstW && it.height == dstH && !it.isRecycled }
                    ?: Bitmap.createBitmap(dstW, dstH, Bitmap.Config.ARGB_8888).also {
                        inputRing[slot]?.recycle()
                        inputRing[slot] = it
                        inputCanvas[slot] = Canvas(it)
                    }

                drawMatrix.reset()
                drawMatrix.postTranslate(-srcW * 0.5f, -srcH * 0.5f)
                drawMatrix.postRotate(rotDeg.toFloat())
                val mirrorX = if (isFrontCamera) -scale else scale
                drawMatrix.postScale(mirrorX, scale)
                drawMatrix.postTranslate(dstW * 0.5f, dstH * 0.5f)

                inputCanvas[slot]?.drawBitmap(srcBitmap, drawMatrix, bilinearPaint)

                // 4. Strictly increasing millisecond timestamp required by MediaPipe LIVE_STREAM mode
                val nowMs = max(SystemClock.uptimeMillis(), lastSubmittedMs + 1L)
                lastSubmittedMs = nowMs

                val mpImage = BitmapImageBuilder(targetBmp).build()
                seg.segmentAsync(mpImage, nowMs)
            } finally {
                ownedTempBitmap?.let { if (!it.isRecycled) it.recycle() }
            }
        } catch (t: Throwable) {
            Log.d(TAG, "Dropped transient mask frame: ${t.message}")
        } finally {
            imageProxy.close()
        }
    }

    private fun onSegmentationResult(result: ImageSegmenterResult, @Suppress("UNUSED_PARAMETER") inputImage: MPImage) {
        try {
            val masksOpt = result.confidenceMasks()
            if (!masksOpt.isPresent) return
            val masks = masksOpt.get()
            if (masks.isEmpty()) return

            // Works cleanly for both 1-channel [person] and 2-channel [background, person] models
            val personMask = masks.last()
            val w = personMask.width
            val h = personMask.height
            if (w <= 0 || h <= 0) return

            val floatBuf = ByteBufferExtractor.extract(personMask)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
            floatBuf.rewind()

            val total = w * h
            val prev = prevMask?.takeIf { it.size == total } ?: FloatArray(total) { -1f }.also { prevMask = it }
            val dst = maskStore.obtainWriteBuffer(w, h)
            var sumX = 0f
            var sumY = 0f
            var sumWeight = 0f

            var idx = 0
            for (y in 0 until h) {
                for (x in 0 until w) {
                    val conf = floatBuf.get(idx).coerceIn(0f, 1f)
                    val p = prev[idx]
                    val smoothed = if (p < 0f) conf else (conf * 0.72f + p * 0.28f)
                    prev[idx] = smoothed
                    idx++
                    dst.put((smoothed * 255f + 0.5f).toInt().coerceIn(0, 255).toByte())

                    // Accumulate spotlight centroid on every 2nd pixel where foreground is confident
                    if ((x and 1) == 0 && (y and 1) == 0 && smoothed > 0.55f) {
                        sumX += x * smoothed
                        sumY += y * smoothed
                        sumWeight += smoothed
                    }
                }
            }

            val hasCentroid = sumWeight > 10f
            val spotX = if (hasCentroid) (sumX / sumWeight) / w.toFloat() else 0.5f
            // Flip Y from Bitmap top-left origin to OpenGL bottom-left origin
            val spotY = if (hasCentroid) 1f - ((sumY / sumWeight) / h.toFloat()) else 0.55f

            maskStore.commitWrite(w, h, spotX, spotY, hasCentroid = hasCentroid)
        } catch (t: Throwable) {
            Log.d(TAG, "Mask extraction skipped: ${t.message}")
        }
    }

    fun close() {
        isEnabled = false
        prevMask = null
        runCatching { segmenter?.close() }
        rawBitmap?.let { if (!it.isRecycled) it.recycle() }
        rawBitmap = null
        for (i in inputRing.indices) {
            inputRing[i]?.let { if (!it.isRecycled) it.recycle() }
            inputRing[i] = null
            inputCanvas[i] = null
        }
    }

    companion object {
        private const val TAG = "StageLightMask"
        private const val MODEL_ASSET = "selfie_segmenter.tflite"

        private fun mapFileReadOnly(file: File): MappedByteBuffer {
            FileInputStream(file).use { fis ->
                return fis.channel.map(FileChannel.MapMode.READ_ONLY, 0L, file.length())
            }
        }
    }
}
