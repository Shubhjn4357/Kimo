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
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.SegmentationMask
import com.google.mlkit.vision.segmentation.Segmenter
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import java.io.File
import java.io.FileInputStream
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Decoupled CameraX [ImageAnalysis.Analyzer] powering real-time Portrait AI person segmentation
 * and DSLR bokeh cutouts at ~20–30 FPS into [DoubleBufferedMaskStore].
 *
 * Architecture:
 * - Primary engine (always available out-of-the-box, zero download): bundled Google ML Kit
 *   Selfie Segmentation (`STREAM_MODE`, raw floating-point confidence mask).
 * - Optional override engine: MediaPipe `ImageSegmenter` if `modelFile` or `assets/selfie_segmenter.tflite`
 *   is installed.
 * - Non-blocking inference guard ([isMlKitProcessing]) + 2-slot alternating upright/mirrored bitmap ring
 *   keep CameraX preview/encoding locked at 60 FPS with zero frame drops.
 * - Also exposes [segmentBitmapMask] (`SINGLE_IMAGE_MODE`) for full-quality Portrait still capture baking.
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
    var enableSegmentation: Boolean = false

    @Volatile
    var isFrontCamera: Boolean = isFrontCamera

    @Volatile
    var uprightBitmapListener: ((Bitmap) -> Unit)? = null

    @Volatile
    var onNoPersonDetected: (() -> Unit)? = null

    private val mpSegmenter: ImageSegmenter? = createMediaPipeSegmenter(context)
    private val mlKitSegmenter: Segmenter? = if (mpSegmenter == null) createMlKitStreamSegmenter() else null
    private val isMlKitProcessing = AtomicBoolean(false)

    val isModelReady: Boolean
        get() = mpSegmenter != null || mlKitSegmenter != null

    // Pre-allocated alternating upright bitmaps prevent GC churn and mid-inference mutation
    private var rawBitmap: Bitmap? = null
    private val inputRing = arrayOfNulls<Bitmap>(2)
    private val inputCanvas = arrayOfNulls<Canvas>(2)
    private var ringIndex = 0
    private val drawMatrix = Matrix()
    private val bilinearPaint = Paint(Paint.FILTER_BITMAP_FLAG)

    private var lastSubmittedMs = 0L
    private var prevMask: FloatArray? = null
    private var lastFrontState: Boolean = isFrontCamera
    private var consecutiveEmptyFrames: Int = 0

    private fun createMlKitStreamSegmenter(): Segmenter? {
        return runCatching {
            val options = SelfieSegmenterOptions.Builder()
                .setDetectorMode(SelfieSegmenterOptions.STREAM_MODE)
                .enableRawSizeMask()
                .build()
            Segmentation.getClient(options)
        }.onFailure { err ->
            Log.w(TAG, "ML Kit Selfie Segmentation unavailable: ${err.message}")
        }.getOrNull()
    }

    private fun createMediaPipeSegmenter(context: Context): ImageSegmenter? {
        val hasModelFile = modelFile != null && modelFile.exists() && modelFile.length() > 16_384L
        val hasAssetModel = !hasModelFile && runCatching {
            context.assets.open(MODEL_ASSET).use { true }
        }.getOrDefault(false)
        if (!hasModelFile && !hasAssetModel) return null

        return try {
            buildMediaPipeSegmenter(context, Delegate.GPU, hasModelFile)
        } catch (gpuErr: Throwable) {
            Log.d(TAG, "MediaPipe GPU delegate unavailable, falling back to CPU: ${gpuErr.message}")
            try {
                buildMediaPipeSegmenter(context, Delegate.CPU, hasModelFile)
            } catch (cpuErr: Throwable) {
                Log.w(TAG, "Failed to initialize LIVE_STREAM ImageSegmenter: ${cpuErr.message}")
                null
            }
        }
    }

    private fun buildMediaPipeSegmenter(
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
            .setResultListener(::onMediaPipeResult)
            .setErrorListener { err -> Log.w(TAG, "Live segmentation frame error: ${err.message}") }
            .build()
        return ImageSegmenter.createFromOptions(context, options)
    }

    override fun analyze(imageProxy: ImageProxy) {
        try {
            val mpSeg = mpSegmenter
            val mlSeg = mlKitSegmenter
            val segWanted = enableSegmentation && (mpSeg != null || mlSeg != null)
            val faceWanted = uprightBitmapListener != null
            if (!isEnabled || (!segWanted && !faceWanted)) return

            if (lastFrontState != isFrontCamera || !segWanted) {
                lastFrontState = isFrontCamera
                prevMask = null
                consecutiveEmptyFrames = 0
            }

            if (segWanted && mpSeg == null && !isMlKitProcessing.compareAndSet(false, true)) {
                return
            }

            var mlDispatched = false
            try {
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

                    // 3. Alternate between two pre-allocated upright bitmaps for async safety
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
                    uprightBitmapListener?.invoke(targetBmp)

                    if (segWanted) {
                        if (mpSeg != null) {
                            val nowMs = max(SystemClock.uptimeMillis(), lastSubmittedMs + 1L)
                            lastSubmittedMs = nowMs
                            val mpImage = BitmapImageBuilder(targetBmp).build()
                            mpSeg.segmentAsync(mpImage, nowMs)
                        } else if (mlSeg != null) {
                            val inputImage = InputImage.fromBitmap(targetBmp, 0)
                            mlDispatched = true
                            mlSeg.process(inputImage)
                                .addOnSuccessListener { mask ->
                                    if (isEnabled && enableSegmentation) {
                                        commitMlKitMask(mask)
                                    }
                                }
                                .addOnFailureListener { err ->
                                    Log.d(TAG, "ML Kit frame mask skipped: ${err.message}")
                                }
                                .addOnCompleteListener {
                                    isMlKitProcessing.set(false)
                                }
                        }
                    }
                } finally {
                    ownedTempBitmap?.let { if (!it.isRecycled) it.recycle() }
                }
            } finally {
                if (segWanted && mpSeg == null && !mlDispatched) {
                    isMlKitProcessing.set(false)
                }
            }
        } catch (t: Throwable) {
            isMlKitProcessing.set(false)
            Log.d(TAG, "Dropped transient mask frame: ${t.message}")
        } finally {
            imageProxy.close()
        }
    }

    private fun commitMlKitMask(mask: SegmentationMask) {
        try {
            val w = mask.width
            val h = mask.height
            if (w <= 0 || h <= 0) return
            val byteBuf = mask.buffer
            byteBuf.rewind()
            if (byteBuf.remaining() < w * h * 4) return
            val floatBuf = byteBuf.order(ByteOrder.nativeOrder()).asFloatBuffer()
            floatBuf.rewind()
            commitFloatConfidenceMask(floatBuf, w, h)
        } catch (t: Throwable) {
            Log.d(TAG, "ML Kit mask commit skipped: ${t.message}")
        }
    }

    private fun onMediaPipeResult(result: ImageSegmenterResult, @Suppress("UNUSED_PARAMETER") inputImage: MPImage) {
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
            if (isEnabled && enableSegmentation) {
                commitFloatConfidenceMask(floatBuf, w, h)
            }
        } catch (t: Throwable) {
            Log.d(TAG, "Mask extraction skipped: ${t.message}")
        }
    }

    private fun commitFloatConfidenceMask(floatBuf: FloatBuffer, w: Int, h: Int) {
        val total = w * h
        if (total <= 0 || floatBuf.remaining() < total) return
        val prev = prevMask?.takeIf { it.size == total } ?: FloatArray(total) { -1f }.also { prevMask = it }
        val dst = maskStore.obtainWriteBuffer(w, h)
        var sumX = 0f
        var sumY = 0f
        var sumWeight = 0f
        var fgCount = 0

        var idx = 0
        for (y in 0 until h) {
            for (x in 0 until w) {
                val conf = floatBuf.get(idx).coerceIn(0f, 1f)
                val p = prev[idx]
                // Fast rise for moving arms/hair, steady hold on static boundaries to prevent shimmer
                val alphaEma = if (p < 0f) 1f else if (kotlin.math.abs(conf - p) > 0.28f) 0.85f else 0.70f
                val smoothed = if (p < 0f) conf else (conf * alphaEma + p * (1f - alphaEma))
                prev[idx] = smoothed
                idx++
                dst.put((smoothed * 255f + 0.5f).toInt().coerceIn(0, 255).toByte())

                if (smoothed > 0.42f) {
                    fgCount++
                }
                // Accumulate spotlight centroid on every 2nd pixel where foreground is confident
                if ((x and 1) == 0 && (y and 1) == 0 && smoothed > 0.52f) {
                    sumX += x * smoothed
                    sumY += y * smoothed
                    sumWeight += smoothed
                }
            }
        }

        val minFgPixels = (total / 80).coerceAtLeast(16)
        if (fgCount < minFgPixels) {
            consecutiveEmptyFrames++
            if (consecutiveEmptyFrames >= 2) {
                prevMask = null
                maskStore.reset()
                onNoPersonDetected?.invoke()
            }
            return
        }
        consecutiveEmptyFrames = 0

        val hasCentroid = sumWeight > 10f
        val spotX = if (hasCentroid) (sumX / sumWeight) / w.toFloat() else 0.5f
        // Flip Y from Bitmap top-left origin to OpenGL bottom-left origin
        val spotY = if (hasCentroid) 1f - ((sumY / sumWeight) / h.toFloat()) else 0.55f

        maskStore.commitWrite(w, h, spotX, spotY, hasCentroid = hasCentroid)
    }

    fun close() {
        isEnabled = false
        enableSegmentation = false
        prevMask = null
        consecutiveEmptyFrames = 0
        runCatching { mpSegmenter?.close() }
        runCatching { mlKitSegmenter?.close() }
        rawBitmap?.let { if (!it.isRecycled) it.recycle() }
        rawBitmap = null
        for (i in inputRing.indices) {
            inputRing[i]?.let { if (!it.isRecycled) it.recycle() }
            inputRing[i] = null
            inputCanvas[i] = null
        }
    }

    data class StillMaskResult(
        val maskBytes: ByteArray,
        val width: Int,
        val height: Int
    )

    companion object {
        private const val TAG = "StageLightMask"
        private const val MODEL_ASSET = "selfie_segmenter.tflite"

        /**
         * Runs single-image ML Kit Selfie Segmentation on an upright still photo [source] so
         * captured Portrait shots get accurate hair/body cutouts and DSLR optical bokeh.
         */
        fun segmentBitmapMask(source: Bitmap, maxAnalysisEdge: Int = 512): StillMaskResult? {
            if (source.isRecycled || source.width <= 0 || source.height <= 0) return null
            val scale = if (source.width > maxAnalysisEdge || source.height > maxAnalysisEdge) {
                maxAnalysisEdge.toFloat() / maxOf(source.width, source.height).toFloat()
            } else 1f
            val scaledW = (source.width * scale).roundToInt().coerceAtLeast(32)
            val scaledH = (source.height * scale).roundToInt().coerceAtLeast(32)
            val scaledBmp = if (scaledW != source.width || scaledH != source.height) {
                runCatching { Bitmap.createScaledBitmap(source, scaledW, scaledH, true) }.getOrNull() ?: return null
            } else source

            var segmenter: Segmenter? = null
            return try {
                val options = SelfieSegmenterOptions.Builder()
                    .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
                    .enableRawSizeMask()
                    .build()
                segmenter = Segmentation.getClient(options)
                val latch = CountDownLatch(1)
                var outResult: StillMaskResult? = null
                val inputImage = InputImage.fromBitmap(scaledBmp, 0)
                segmenter.process(inputImage)
                    .addOnSuccessListener { mask ->
                        val w = mask.width
                        val h = mask.height
                        val total = w * h
                        if (w > 0 && h > 0) {
                            val buf = mask.buffer
                            buf.rewind()
                            if (buf.remaining() >= total * 4) {
                                val floatBuf = buf.order(ByteOrder.nativeOrder()).asFloatBuffer()
                                floatBuf.rewind()
                                val bytes = ByteArray(total)
                                var anyForeground = false
                                for (i in 0 until total) {
                                    val v = floatBuf.get(i).coerceIn(0f, 1f)
                                    if (v > 0.45f) anyForeground = true
                                    bytes[i] = (v * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
                                }
                                if (anyForeground) {
                                    outResult = StillMaskResult(bytes, w, h)
                                }
                            }
                        }
                    }
                    .addOnCompleteListener { latch.countDown() }
                latch.await(1600L, TimeUnit.MILLISECONDS)
                outResult
            } catch (t: Throwable) {
                Log.d(TAG, "Single photo ML Kit segmentation skipped: ${t.message}")
                null
            } finally {
                runCatching { segmenter?.close() }
                if (scaledBmp !== source && !scaledBmp.isRecycled) {
                    scaledBmp.recycle()
                }
            }
        }

        private fun mapFileReadOnly(file: File): MappedByteBuffer {
            FileInputStream(file).use { fis ->
                return fis.channel.map(FileChannel.MapMode.READ_ONLY, 0L, file.length())
            }
        }
    }
}
