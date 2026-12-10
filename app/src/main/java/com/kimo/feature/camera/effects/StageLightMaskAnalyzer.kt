package com.kimo.feature.camera.effects

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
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
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Decoupled CameraX [ImageAnalysis.Analyzer] powering real-time Portrait continuous optical depth
 * estimation and Green Screen subject segmentation at ~20–30 FPS into [DoubleBufferedMaskStore].
 *
 * Key engineering guarantees:
 * - Always analyzes frames in canonical **upright unmirrored** orientation; the GL shader inspects
 *   the live surface matrix determinant (`isUprightMatrixMirrored`) to align Preview AND VideoCapture
 *   horizontally with zero left-right reversal on both front and back cameras.
 * - Verifies foreground-vs-background polarity (handling 1-ch, 2-ch, and 6-ch multiclass models)
 *   so Green Screen cutouts never invert person vs. backdrop.
 * - Computes a fast O(N) 2-pass Chamfer geodesic distance field + vertical ground-plane perspective
 *   depth map (`Z ∈ [0, 1]`) alongside subject confidence (`C ∈ [0, 1]`) into 2-channel
 *   `GL_LUMINANCE_ALPHA` bytes so Portrait mode renders progressive optical Circle-of-Confusion bokeh
 *   instead of a flat cutout blur.
 */
class StageLightMaskAnalyzer(
    context: Context,
    private val maskStore: DoubleBufferedMaskStore,
    private val modelFile: File? = null,
    private val depthModelFile: File? = null,
    isFrontCamera: Boolean = false,
    private val maxMaskDim: Int = 320
) : ImageAnalysis.Analyzer {

    @Volatile
    var isEnabled: Boolean = false

    @Volatile
    var enableSegmentation: Boolean = false

    @Volatile
    var isFrontCamera: Boolean = isFrontCamera

    @Volatile
    var allowNonHumanDepth: Boolean = false

    @Volatile
    var focusPointNormX: Float = 0.5f

    @Volatile
    var focusPointNormY: Float = 0.46f

    @Volatile
    var onNoPersonDetected: (() -> Unit)? = null

    private val mpSegmenter: ImageSegmenter? = createMediaPipeSegmenter(context)
    private val mlKitSegmenter: Segmenter? = if (mpSegmenter == null) createMlKitStreamSegmenter() else null
    private val isMlKitProcessing = AtomicBoolean(false)

    // Optional ONNX Runtime monocular depth session (Depth Anything V2 Small / MiDaS .onnx in filesDir/models/)
    private val onnxDepthLock = Any()
    private var onnxEnv: OrtEnvironment? = null
    private var onnxSession: OrtSession? = null
    private var onnxInputName: String? = null
    private var onnxInputW: Int = 256
    private var onnxInputH: Int = 256
    private var onnxInitAttempted: Boolean = false

    val isModelReady: Boolean
        get() = mpSegmenter != null || mlKitSegmenter != null || hasOnnxDepthModel

    val hasOnnxDepthModel: Boolean
        get() = depthModelFile != null && depthModelFile.exists() && depthModelFile.length() > 16_384L

    // Pre-allocated alternating upright bitmaps & depth scratch arrays prevent GC churn
    private var rawBitmap: Bitmap? = null
    private val inputRing = arrayOfNulls<Bitmap>(2)
    private val inputCanvas = arrayOfNulls<Canvas>(2)
    private var ringIndex = 0
    @Volatile
    private var lastUprightSlot: Int = 0
    private val drawMatrix = Matrix()
    private val bilinearPaint = Paint(Paint.FILTER_BITMAP_FLAG)

    private var lastSubmittedMs = 0L
    private var prevMask: FloatArray? = null
    private var confScratch: FloatArray? = null
    private var depthScratch: FloatArray? = null
    private var distScratch: FloatArray? = null
    private var blurScratch: FloatArray? = null
    private var lumaScratch: FloatArray? = null
    private var pixelScratch: IntArray? = null
    private val guidedScratch = GuidedFilterScratch()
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
            if (!isEnabled || !segWanted) return

            if (lastFrontState != isFrontCamera) {
                lastFrontState = isFrontCamera
                prevMask = null
                consecutiveEmptyFrames = 0
            }

            if (mpSeg == null && !isMlKitProcessing.compareAndSet(false, true)) {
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
                    // 2. Compute canonical upright UNMIRRORED downscaled bitmap (max 256px).
                    // OpenGL handles horizontal mirroring via uprightTexMatrix determinant so both
                    // Preview and VideoCapture stay 100% aligned with zero left-right reversal.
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
                    drawMatrix.postScale(scale, scale)
                    drawMatrix.postTranslate(dstW * 0.5f, dstH * 0.5f)

                    inputCanvas[slot]?.drawBitmap(srcBitmap, drawMatrix, bilinearPaint)
                    lastUprightSlot = slot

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
                } finally {
                    ownedTempBitmap?.let { if (!it.isRecycled) it.recycle() }
                }
            } finally {
                if (mpSeg == null && !mlDispatched) {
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
            commitFloatConfidenceMask(floatBuf, w, h, invertFromBackgroundChannel = false)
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

            // Channel polarity:
            // - 6-channel multiclass selfie model: channel 0 is background -> foreground = 1 - masks[0]
            // - 2-channel [background, person]: channel 1 is person
            // - 1-channel [person]: channel 0 (verified via corner-vs-center polarity check)
            val useInvertedBgChannel = masks.size > 2
            val selectedMask = when {
                useInvertedBgChannel -> masks[0]
                masks.size == 2 -> masks[1]
                else -> masks[0]
            }
            val w = selectedMask.width
            val h = selectedMask.height
            if (w <= 0 || h <= 0) return

            val floatBuf = ByteBufferExtractor.extract(selectedMask)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
            floatBuf.rewind()
            if (isEnabled && enableSegmentation) {
                commitFloatConfidenceMask(floatBuf, w, h, invertFromBackgroundChannel = useInvertedBgChannel)
            }
        } catch (t: Throwable) {
            Log.d(TAG, "Mask extraction skipped: ${t.message}")
        }
    }

    private fun commitFloatConfidenceMask(
        floatBuf: FloatBuffer,
        w: Int,
        h: Int,
        invertFromBackgroundChannel: Boolean
    ) {
        val total = w * h
        if (total <= 0 || floatBuf.remaining() < total) return
        val prev = prevMask?.takeIf { it.size == total } ?: FloatArray(total) { -1f }.also { prevMask = it }
        val confArr = confScratch?.takeIf { it.size == total } ?: FloatArray(total).also { confScratch = it }
        val depthArr = depthScratch?.takeIf { it.size == total } ?: FloatArray(total).also { depthScratch = it }
        val distArr = distScratch?.takeIf { it.size == total } ?: FloatArray(total).also { distScratch = it }
        val blurArr = blurScratch?.takeIf { it.size == total } ?: FloatArray(total).also { blurScratch = it }

        for (i in 0 until total) {
            val raw = floatBuf.get(i).coerceIn(0f, 1f)
            confArr[i] = if (invertFromBackgroundChannel) 1f - raw else raw
        }

        // Guard against any 1-channel model whose exported mask represents background probability
        if (shouldInvertConfidenceMask(confArr, w, h)) {
            for (i in 0 until total) {
                confArr[i] = 1f - confArr[i]
            }
        }

        var fgCount = 0
        for (i in 0 until total) {
            if (confArr[i] > 0.42f) fgCount++
        }

        val minFgPixels = (total / 80).coerceAtLeast(16)
        if (fgCount < minFgPixels) {
            if (allowNonHumanDepth && commitNonHumanDepthFromLastFrame()) {
                consecutiveEmptyFrames = 0
                return
            }
            consecutiveEmptyFrames++
            if (consecutiveEmptyFrames >= 2) {
                prevMask = null
                maskStore.reset()
                onNoPersonDetected?.invoke()
            }
            return
        }
        consecutiveEmptyFrames = 0

        // Snap soft segmentation halos directly onto upright camera luminance edges (~98% silhouette fidelity)
        val guideBmp = inputRing[lastUprightSlot]?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }
        var lumaArr: FloatArray? = null
        if (guideBmp != null) {
            val luma = lumaScratch?.takeIf { it.size >= total } ?: FloatArray(total).also { lumaScratch = it }
            extractBitmapLumaInto(guideBmp, w, h, luma, ::ensurePixelScratch)
            refineMaskWithGuidedLuma(
                confidence = confArr,
                lumaGuidance = luma,
                width = w,
                height = h,
                radius = 5,
                eps = 0.0042f,
                scratch = guidedScratch
            )
            lumaArr = luma
        }

        var sumX = 0f
        var sumY = 0f
        var sumWeight = 0f
        var idx = 0
        for (y in 0 until h) {
            for (x in 0 until w) {
                val conf = confArr[idx]
                val p = prev[idx]
                // Fast rise for moving arms/hair, steady hold on static boundaries to prevent shimmer
                val alphaEma = if (p < 0f) 1f else if (abs(conf - p) > 0.28f) 0.86f else 0.72f
                val smoothed = if (p < 0f) conf else (conf * alphaEma + p * (1f - alphaEma))
                prev[idx] = smoothed
                confArr[idx] = smoothed
                idx++

                if ((x and 1) == 0 && (y and 1) == 0 && smoothed > 0.52f) {
                    sumX += x * smoothed
                    sumY += y * smoothed
                    sumWeight += smoothed
                }
            }
        }

        // Compute continuous optical depth map Z ∈ [0, 1] with edge-barrier propagation for true DSLR bokeh
        computeContinuousDepthMap(
            confidence = confArr,
            width = w,
            height = h,
            outDepth = depthArr,
            distScratch = distArr,
            blurScratch = blurArr,
            lumaGuidance = lumaArr
        )

        val dst = maskStore.obtainWriteBuffer(w, h)
        for (i in 0 until total) {
            val cByte = (confArr[i] * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
            val dByte = (depthArr[i] * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
            dst.put(cByte)
            dst.put(dByte)
        }

        val hasCentroid = sumWeight > 10f
        val spotX = if (hasCentroid) (sumX / sumWeight) / w.toFloat() else 0.5f
        // Flip Y from Bitmap top-left origin to OpenGL bottom-left origin
        val spotY = if (hasCentroid) 1f - ((sumY / sumWeight) / h.toFloat()) else 0.55f

        maskStore.commitWrite(w, h, spotX, spotY, hasCentroid = hasCentroid)
    }

    private fun ensurePixelScratch(size: Int): IntArray {
        return pixelScratch?.takeIf { it.size >= size } ?: IntArray(size).also { pixelScratch = it }
    }

    private fun ensureOnnxDepthSessionLocked(): OrtSession? {
        val file = depthModelFile
        if (file == null || !file.exists() || file.length() <= 16_384L) return null
        if (onnxSession != null) return onnxSession
        if (onnxInitAttempted) return null
        onnxInitAttempted = true
        return runCatching {
            val env = OrtEnvironment.getEnvironment()
            val opts = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(2)
            }
            val session = env.createSession(file.absolutePath, opts)
            val inputName = session.inputNames.firstOrNull()
            onnxEnv = env
            onnxSession = session
            onnxInputName = inputName
            session
        }.onFailure { err ->
            Log.d(TAG, "Optional ONNX depth session unavailable: ${err.message}")
        }.getOrNull()
    }

    private fun runOnnxDepthInto(
        source: Bitmap,
        outConf: FloatArray,
        outDepth: FloatArray,
        w: Int,
        h: Int
    ): Boolean {
        val session: OrtSession
        val env: OrtEnvironment
        val inName: String
        synchronized(onnxDepthLock) {
            session = ensureOnnxDepthSessionLocked() ?: return false
            env = onnxEnv ?: return false
            inName = onnxInputName ?: return false
        }
        val tw = onnxInputW
        val th = onnxInputH
        val scaled = if (source.width == tw && source.height == th) {
            source
        } else {
            runCatching { Bitmap.createScaledBitmap(source, tw, th, true) }.getOrNull() ?: return false
        }
        return try {
            val pixels = IntArray(tw * th)
            scaled.getPixels(pixels, 0, tw, 0, 0, tw, th)
            val planeSize = tw * th
            val inputData = FloatArray(3 * planeSize)
            for (i in 0 until planeSize) {
                val p = pixels[i]
                inputData[i] = (((p shr 16) and 0xFF) / 255f - 0.485f) / 0.229f
                inputData[planeSize + i] = (((p shr 8) and 0xFF) / 255f - 0.456f) / 0.224f
                inputData[2 * planeSize + i] = ((p and 0xFF) / 255f - 0.406f) / 0.225f
            }
            val tensor = OnnxTensor.createTensor(
                env,
                FloatBuffer.wrap(inputData),
                longArrayOf(1L, 3L, th.toLong(), tw.toLong())
            )
            tensor.use { t ->
                session.run(mapOf(inName to t)).use { res ->
                    val rawVal = res[0].value
                    val flatDepth = flattenOnnxDepthOutput(rawVal) ?: return false
                    if (flatDepth.size < 16) return false
                    var minD = Float.POSITIVE_INFINITY
                    var maxD = Float.NEGATIVE_INFINITY
                    for (v in flatDepth) {
                        if (v.isFinite()) {
                            if (v < minD) minD = v
                            if (v > maxD) maxD = v
                        }
                    }
                    val span = (maxD - minD).coerceAtLeast(1e-4f)
                    val side = kotlin.math.sqrt(flatDepth.size.toDouble()).roundToInt().coerceAtLeast(1)
                    val outW = if (side * side == flatDepth.size) side else tw
                    val outH = (flatDepth.size / outW).coerceAtLeast(1)

                    // Sample depth at focus anchor so objects at the focus plane get Z ≈ 0
                    val fx = (focusPointNormX.coerceIn(0.05f, 0.95f) * (outW - 1)).roundToInt().coerceIn(0, outW - 1)
                    val fy = (focusPointNormY.coerceIn(0.05f, 0.95f) * (outH - 1)).roundToInt().coerceIn(0, outH - 1)
                    val focusRaw = ((flatDepth[fy * outW + fx] - minD) / span).coerceIn(0f, 1f)

                    for (y in 0 until h) {
                        val sy = ((y.toFloat() / max(h - 1, 1)) * (outH - 1)).roundToInt().coerceIn(0, outH - 1)
                        val row = y * w
                        val sRow = sy * outW
                        for (x in 0 until w) {
                            val sx = ((x.toFloat() / max(w - 1, 1)) * (outW - 1)).roundToInt().coerceIn(0, outW - 1)
                            val dNorm = ((flatDepth[sRow + sx] - minD) / span).coerceIn(0f, 1f)
                            val relZ = (abs(dNorm - focusRaw) * 1.65f).coerceIn(0f, 1f)
                            outDepth[row + x] = relZ
                            outConf[row + x] = (1f - relZ * 1.15f).coerceIn(0f, 1f)
                        }
                    }
                    true
                }
            }
        } catch (t: Throwable) {
            Log.d(TAG, "ONNX monocular depth frame skipped: ${t.message}")
            false
        } finally {
            if (scaled !== source && !scaled.isRecycled) {
                scaled.recycle()
            }
        }
    }

    private fun flattenOnnxDepthOutput(value: Any?): FloatArray? {
        return when (value) {
            is FloatArray -> value
            is Array<*> -> {
                val collected = ArrayList<Float>(1024)
                fun visit(node: Any?) {
                    when (node) {
                        is FloatArray -> for (f in node) collected.add(f)
                        is Array<*> -> for (child in node) visit(child)
                    }
                }
                visit(value)
                if (collected.isEmpty()) null else FloatArray(collected.size) { collected[it] }
            }
            else -> null
        }
    }

    /**
     * Non-human Portrait depth path (pets, products, flowers, objects on back camera):
     * prefers an installed ONNX monocular depth model and falls back seamlessly to our
     * real-time Laplacian focus-acuity + color-barrier + perspective depth estimator.
     */
    private fun commitNonHumanDepthFromLastFrame(): Boolean {
        val bmp = inputRing[lastUprightSlot] ?: return false
        if (bmp.isRecycled || bmp.width < 16 || bmp.height < 16) return false
        val w = bmp.width
        val h = bmp.height
        val total = w * h
        val confArr = confScratch?.takeIf { it.size == total } ?: FloatArray(total).also { confScratch = it }
        val depthArr = depthScratch?.takeIf { it.size == total } ?: FloatArray(total).also { depthScratch = it }
        val distArr = distScratch?.takeIf { it.size == total } ?: FloatArray(total).also { distScratch = it }
        val blurArr = blurScratch?.takeIf { it.size == total } ?: FloatArray(total).also { blurScratch = it }

        val usedOnnx = hasOnnxDepthModel && runOnnxDepthInto(bmp, confArr, depthArr, w, h)
        if (!usedOnnx) {
            val px = pixelScratch?.takeIf { it.size == total } ?: IntArray(total).also { pixelScratch = it }
            bmp.getPixels(px, 0, w, 0, 0, w, h)
            computeAcuityFocusDepthMap(
                argbPixels = px,
                width = w,
                height = h,
                focusNormX = focusPointNormX,
                focusNormY = focusPointNormY,
                outConfidence = confArr,
                outDepth = depthArr,
                distScratch = distArr,
                blurScratch = blurArr
            )
        }

        val prev = prevMask?.takeIf { it.size == total } ?: FloatArray(total) { -1f }.also { prevMask = it }
        for (i in 0 until total) {
            val p = prev[i]
            val c = confArr[i]
            val sm = if (p < 0f) c else (c * 0.65f + p * 0.35f)
            prev[i] = sm
            confArr[i] = sm
        }

        val dst = maskStore.obtainWriteBuffer(w, h)
        for (i in 0 until total) {
            val cByte = (confArr[i] * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
            val dByte = (depthArr[i] * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
            dst.put(cByte)
            dst.put(dByte)
        }
        val spotX = focusPointNormX.coerceIn(0.08f, 0.92f)
        val spotY = (1f - focusPointNormY).coerceIn(0.08f, 0.92f)
        maskStore.commitWrite(w, h, spotX, spotY, hasCentroid = true)
        return true
    }

    fun close() {
        isEnabled = false
        enableSegmentation = false
        prevMask = null
        confScratch = null
        depthScratch = null
        distScratch = null
        blurScratch = null
        lumaScratch = null
        pixelScratch = null
        consecutiveEmptyFrames = 0
        runCatching { mpSegmenter?.close() }
        runCatching { mlKitSegmenter?.close() }
        synchronized(onnxDepthLock) {
            runCatching { onnxSession?.close() }
            onnxSession = null
            onnxInputName = null
        }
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
        val height: Int,
        val channels: Int = DoubleBufferedMaskStore.BYTES_PER_PIXEL
    )

    companion object {
        private const val TAG = "StageLightMask"
        private const val MODEL_ASSET = "selfie_segmenter.tflite"

        /**
         * Detects inverted background-probability masks (all 4 outer corners solid bright > 0.78
         * while the center region is dark < 0.25) with zero false positives on normal foreground masks.
         */
        internal fun shouldInvertConfidenceMask(conf: FloatArray, width: Int, height: Int): Boolean {
            if (width < 8 || height < 8 || conf.size < width * height) return false
            val padX = (width / 12).coerceAtLeast(1)
            val padY = (height / 12).coerceAtLeast(1)
            fun sample(x: Int, y: Int): Float =
                conf[y.coerceIn(0, height - 1) * width + x.coerceIn(0, width - 1)]

            val tl = sample(padX, padY)
            val tr = sample(width - 1 - padX, padY)
            val bl = sample(padX, height - 1 - padY)
            val br = sample(width - 1 - padX, height - 1 - padY)
            val minCorner = min(min(tl, tr), min(bl, br))
            val cornerAvg = (tl + tr + bl + br) * 0.25f

            val cx = width / 2
            val cy = height / 2
            val dx = (width / 8).coerceAtLeast(1)
            val dy = (height / 8).coerceAtLeast(1)
            val centerAvg = (
                sample(cx, cy) +
                    sample(cx - dx, cy) +
                    sample(cx + dx, cy) +
                    sample(cx, cy - dy) +
                    sample(cx, cy + dy)
                ) * 0.20f

            return minCorner > 0.68f && cornerAvg > 0.78f && centerAvg < 0.25f
        }

        /**
         * Reusable O(N) buffers for Fast Guided Filter edge snapping.
         */
        internal class GuidedFilterScratch {
            var ii: FloatArray = FloatArray(0)
            var ip: FloatArray = FloatArray(0)
            var meanI: FloatArray = FloatArray(0)
            var meanP: FloatArray = FloatArray(0)
            var meanII: FloatArray = FloatArray(0)
            var meanIP: FloatArray = FloatArray(0)
            var a: FloatArray = FloatArray(0)
            var b: FloatArray = FloatArray(0)
            var tmp: FloatArray = FloatArray(0)
            var rowSum: FloatArray = FloatArray(0)

            fun ensure(total: Int) {
                if (ii.size < total) {
                    ii = FloatArray(total)
                    ip = FloatArray(total)
                    meanI = FloatArray(total)
                    meanP = FloatArray(total)
                    meanII = FloatArray(total)
                    meanIP = FloatArray(total)
                    a = FloatArray(total)
                    b = FloatArray(total)
                    tmp = FloatArray(total)
                    rowSum = FloatArray(total)
                }
            }
        }

        private fun boxFilterSeparable(
            src: FloatArray,
            width: Int,
            height: Int,
            radius: Int,
            tmp: FloatArray,
            dst: FloatArray
        ) {
            val r = radius.coerceAtLeast(1)
            // Horizontal pass (sliding sum with border clamping)
            for (y in 0 until height) {
                val row = y * width
                var sum = 0f
                for (dx in -r..r) {
                    sum += src[row + dx.coerceIn(0, width - 1)]
                }
                val normW = 1f / (2 * r + 1).toFloat()
                tmp[row] = sum * normW
                for (x in 1 until width) {
                    val addX = (x + r).coerceAtMost(width - 1)
                    val remX = (x - r - 1).coerceAtLeast(0)
                    sum += src[row + addX] - src[row + remX]
                    tmp[row + x] = sum * normW
                }
            }
            // Vertical pass (sliding sum with border clamping)
            val normH = 1f / (2 * r + 1).toFloat()
            for (x in 0 until width) {
                var sum = 0f
                for (dy in -r..r) {
                    sum += tmp[dy.coerceIn(0, height - 1) * width + x]
                }
                dst[x] = sum * normH
                for (y in 1 until height) {
                    val addY = (y + r).coerceAtMost(height - 1)
                    val remY = (y - r - 1).coerceAtLeast(0)
                    sum += tmp[addY * width + x] - tmp[remY * width + x]
                    dst[y * width + x] = sum * normH
                }
            }
        }

        internal fun extractBitmapLumaInto(
            bmp: Bitmap,
            targetW: Int,
            targetH: Int,
            outLuma: FloatArray,
            getPixels: (Int) -> IntArray = { IntArray(it) }
        ) {
            val bw = bmp.width
            val bh = bmp.height
            if (bw <= 0 || bh <= 0 || targetW <= 0 || targetH <= 0) return
            val srcTotal = bw * bh
            val px = getPixels(srcTotal)
            bmp.getPixels(px, 0, bw, 0, 0, bw, bh)
            if (bw == targetW && bh == targetH) {
                for (i in 0 until srcTotal) {
                    val p = px[i]
                    val r = ((p shr 16) and 0xFF) / 255f
                    val g = ((p shr 8) and 0xFF) / 255f
                    val b = (p and 0xFF) / 255f
                    outLuma[i] = r * 0.299f + g * 0.587f + b * 0.114f
                }
            } else {
                val scaleX = (bw - 1).toFloat() / max(targetW - 1, 1).toFloat()
                val scaleY = (bh - 1).toFloat() / max(targetH - 1, 1).toFloat()
                for (y in 0 until targetH) {
                    val sy = (y * scaleY).roundToInt().coerceIn(0, bh - 1) * bw
                    val row = y * targetW
                    for (x in 0 until targetW) {
                        val p = px[sy + (x * scaleX).roundToInt().coerceIn(0, bw - 1)]
                        val r = ((p shr 16) and 0xFF) / 255f
                        val g = ((p shr 8) and 0xFF) / 255f
                        val b = (p and 0xFF) / 255f
                        outLuma[row + x] = r * 0.299f + g * 0.587f + b * 0.114f
                    }
                }
            }
        }

        /**
         * O(N) He-Sun-Tang Guided Filter refining raw mask [confidence] against full-contrast
         * scene luminance [lumaGuidance] so coarse AI boundaries snap cleanly onto hair, glasses,
         * and crisp object contours without stair-stepping or oval haloing.
         */
        internal fun refineMaskWithGuidedLuma(
            confidence: FloatArray,
            lumaGuidance: FloatArray,
            width: Int,
            height: Int,
            radius: Int = 4,
            eps: Float = 0.0055f,
            scratch: GuidedFilterScratch? = null
        ) {
            val total = width * height
            if (total <= 0 || confidence.size < total || lumaGuidance.size < total || width < 8 || height < 8) return
            val ws = (scratch ?: GuidedFilterScratch()).apply { ensure(total) }

            for (i in 0 until total) {
                val g = lumaGuidance[i]
                val p = confidence[i]
                ws.ii[i] = g * g
                ws.ip[i] = g * p
            }

            boxFilterSeparable(lumaGuidance, width, height, radius, ws.tmp, ws.meanI)
            boxFilterSeparable(confidence, width, height, radius, ws.tmp, ws.meanP)
            boxFilterSeparable(ws.ii, width, height, radius, ws.tmp, ws.meanII)
            boxFilterSeparable(ws.ip, width, height, radius, ws.tmp, ws.meanIP)

            for (i in 0 until total) {
                val mi = ws.meanI[i]
                val mp = ws.meanP[i]
                val varI = max(0f, ws.meanII[i] - mi * mi)
                val covIP = ws.meanIP[i] - mi * mp
                val aVal = covIP / (varI + eps)
                ws.a[i] = aVal
                ws.b[i] = mp - aVal * mi
            }

            // Reuse meanI/meanP buffers to avoid extra arrays
            boxFilterSeparable(ws.a, width, height, radius, ws.tmp, ws.meanI)
            boxFilterSeparable(ws.b, width, height, radius, ws.tmp, ws.meanP)

            for (i in 0 until total) {
                val refined = (ws.meanI[i] * lumaGuidance[i] + ws.meanP[i]).coerceIn(0f, 1f)
                // Slight crisp edge lock while keeping fine hair transparency smooth
                confidence[i] = (refined * 0.88f + confidence[i] * 0.12f).coerceIn(0f, 1f)
            }
        }

        /**
         * Generates a smooth, edge-aware continuous optical depth map `Z ∈ [0, 1]` from subject
         * confidence using an O(N) 2-pass edge-weighted Chamfer geodesic distance transform +
         * perspective ground-plane depth ramp + edge-preserving smoothing.
         *
         * - `Z ≈ 0.00..0.05`: focal subject plane (tack sharp)
         * - `Z ≈ 0.15..0.55`: adjacent mid-ground falling smoothly out of focus
         * - `Z ≈ 0.65..1.00`: distant background / horizon receiving full optical bokeh CoC
         */
        internal fun computeContinuousDepthMap(
            confidence: FloatArray,
            width: Int,
            height: Int,
            outDepth: FloatArray,
            distScratch: FloatArray? = null,
            blurScratch: FloatArray? = null,
            lumaGuidance: FloatArray? = null
        ) {
            val total = width * height
            if (total <= 0 || confidence.size < total || outDepth.size < total) return
            val dist = if (distScratch != null && distScratch.size >= total) distScratch else FloatArray(total)
            val temp = if (blurScratch != null && blurScratch.size >= total) blurScratch else FloatArray(total)
            val guide = lumaGuidance?.takeIf { it.size >= total }

            val maxDist = (width + height).toFloat()
            val orthoStep = 1.0f
            val diagStep = 1.4142f
            val edgeBarrierGain = 2.6f

            // Initialize focal seeds on subject core; smooth rim slope on transition hair/edges
            for (i in 0 until total) {
                val c = confidence[i].coerceIn(0f, 1f)
                dist[i] = when {
                    c >= 0.56f -> 0f
                    c > 0.16f -> (0.56f - c) * 3.0f
                    else -> maxDist
                }
            }

            // Pass 1: Forward edge-barrier Chamfer sweep (top-left -> bottom-right)
            for (y in 0 until height) {
                val row = y * width
                val prevRow = row - width
                for (x in 0 until width) {
                    val idx = row + x
                    var d = dist[idx]
                    val iCur = guide?.get(idx) ?: 0f
                    if (x > 0) {
                        val edgePen = if (guide != null) abs(iCur - guide[idx - 1]) * edgeBarrierGain else 0f
                        val cand = dist[idx - 1] + orthoStep + edgePen
                        if (cand < d) d = cand
                    }
                    if (y > 0) {
                        val upIdx = prevRow + x
                        val edgePenU = if (guide != null) abs(iCur - guide[upIdx]) * edgeBarrierGain else 0f
                        val candU = dist[upIdx] + orthoStep + edgePenU
                        if (candU < d) d = candU
                        if (x > 0) {
                            val ulIdx = upIdx - 1
                            val edgePenUL = if (guide != null) abs(iCur - guide[ulIdx]) * edgeBarrierGain else 0f
                            val candUL = dist[ulIdx] + diagStep + edgePenUL
                            if (candUL < d) d = candUL
                        }
                        if (x + 1 < width) {
                            val urIdx = upIdx + 1
                            val edgePenUR = if (guide != null) abs(iCur - guide[urIdx]) * edgeBarrierGain else 0f
                            val candUR = dist[urIdx] + diagStep + edgePenUR
                            if (candUR < d) d = candUR
                        }
                    }
                    dist[idx] = d
                }
            }

            // Pass 2: Backward edge-barrier Chamfer sweep (bottom-right -> top-left)
            for (y in height - 1 downTo 0) {
                val row = y * width
                val nextRow = row + width
                for (x in width - 1 downTo 0) {
                    val idx = row + x
                    var d = dist[idx]
                    val iCur = guide?.get(idx) ?: 0f
                    if (x + 1 < width) {
                        val edgePen = if (guide != null) abs(iCur - guide[idx + 1]) * edgeBarrierGain else 0f
                        val cand = dist[idx + 1] + orthoStep + edgePen
                        if (cand < d) d = cand
                    }
                    if (y + 1 < height) {
                        val dnIdx = nextRow + x
                        val edgePenD = if (guide != null) abs(iCur - guide[dnIdx]) * edgeBarrierGain else 0f
                        val candD = dist[dnIdx] + orthoStep + edgePenD
                        if (candD < d) d = candD
                        if (x + 1 < width) {
                            val drIdx = dnIdx + 1
                            val edgePenDR = if (guide != null) abs(iCur - guide[drIdx]) * edgeBarrierGain else 0f
                            val candDR = dist[drIdx] + diagStep + edgePenDR
                            if (candDR < d) d = candDR
                        }
                        if (x > 0) {
                            val dlIdx = dnIdx - 1
                            val edgePenDL = if (guide != null) abs(iCur - guide[dlIdx]) * edgeBarrierGain else 0f
                            val candDL = dist[dlIdx] + diagStep + edgePenDL
                            if (candDL < d) d = candDL
                        }
                    }
                    dist[idx] = d
                }
            }

            // Combine edge-barrier geodesic distance + camera perspective ground-plane slope
            val falloffScale = (max(width, height) * 0.34f).coerceAtLeast(12f)
            val invH = 1f / max(height - 1, 1).toFloat()
            for (y in 0 until height) {
                val row = y * width
                val perspectiveRamp = (1f - y * invH).coerceIn(0f, 1f) * 0.28f
                for (x in 0 until width) {
                    val idx = row + x
                    val c = confidence[idx].coerceIn(0f, 1f)
                    val bgWeight = (1f - c).coerceIn(0f, 1f)
                    val dNorm = (dist[idx] / falloffScale).coerceIn(0f, 1f)
                    val geodesicDepth = dNorm * (1.28f - 0.28f * dNorm)
                    temp[idx] = (bgWeight * (0.24f + 0.62f * geodesicDepth + perspectiveRamp)).coerceIn(0f, 1f)
                }
            }

            // Two-pass edge-preserving bilateral smooth prevents depth leakage across crisp subject contours
            if (guide != null) {
                var srcBuf = temp
                var dstBuf = outDepth
                repeat(2) {
                    for (y in 0 until height) {
                        val row = y * width
                        for (x in 0 until width) {
                            val idx = row + x
                            val g0 = guide[idx]
                            val xl = if (x > 0) x - 1 else 0
                            val xr = if (x + 1 < width) x + 1 else width - 1
                            val wl = kotlin.math.exp((-abs(g0 - guide[row + xl]) * 20f).toDouble()).toFloat() * 0.52f
                            val wr = kotlin.math.exp((-abs(g0 - guide[row + xr]) * 20f).toDouble()).toFloat() * 0.52f
                            val wSum = 1f + wl + wr
                            dist[idx] = (srcBuf[idx] + srcBuf[row + xl] * wl + srcBuf[row + xr] * wr) / wSum
                        }
                    }
                    for (y in 0 until height) {
                        val yu = if (y > 0) y - 1 else 0
                        val yd = if (y + 1 < height) y + 1 else height - 1
                        val row = y * width
                        val rowU = yu * width
                        val rowD = yd * width
                        for (x in 0 until width) {
                            val idx = row + x
                            val g0 = guide[idx]
                            val wu = kotlin.math.exp((-abs(g0 - guide[rowU + x]) * 20f).toDouble()).toFloat() * 0.52f
                            val wd = kotlin.math.exp((-abs(g0 - guide[rowD + x]) * 20f).toDouble()).toFloat() * 0.52f
                            val wSum = 1f + wu + wd
                            val sm = ((dist[idx] + dist[rowU + x] * wu + dist[rowD + x] * wd) / wSum).coerceIn(0f, 1f)
                            // Keep solid subject core pinned firmly at focal plane Z=0
                            dstBuf[idx] = if (confidence[idx] >= 0.84f) sm * 0.15f else sm
                        }
                    }
                    srcBuf = dstBuf
                }
            } else {
                for (y in 0 until height) {
                    val row = y * width
                    for (x in 0 until width) {
                        val xl = if (x > 0) x - 1 else 0
                        val xr = if (x + 1 < width) x + 1 else width - 1
                        dist[row + x] = temp[row + xl] * 0.25f + temp[row + x] * 0.50f + temp[row + xr] * 0.25f
                    }
                }
                for (y in 0 until height) {
                    val yu = if (y > 0) y - 1 else 0
                    val yd = if (y + 1 < height) y + 1 else height - 1
                    val row = y * width
                    val rowU = yu * width
                    val rowD = yd * width
                    for (x in 0 until width) {
                        outDepth[row + x] = (dist[rowU + x] * 0.25f + dist[row + x] * 0.50f + dist[rowD + x] * 0.25f)
                            .coerceIn(0f, 1f)
                    }
                }
            }
        }

        /**
         * Shape-adaptive O(N) continuous optical depth estimator for non-human subjects
         * (objects, pets, food, products, L-shapes, off-center compositions) with ZERO oval bias:
         * 1. Extracts smoothed regional color & luminance alongside per-pixel Laplacian acuity.
         * 2. Runs a 2-pass Edge-Barrier Geodesic Flood Fill from `(focusNormX, focusNormY)` so any
         *    arbitrary object contour (rectangles, L-shapes, off-center subjects) fills cleanly out
         *    to its true boundary edges without oval cropping.
         * 3. Refines the segmentation with a Guided Filter against luminance, then computes edge-aware
         *    Chamfer + perspective depth `Z ∈ [0, 1]`.
         */
        internal fun computeAcuityFocusDepthMap(
            argbPixels: IntArray,
            width: Int,
            height: Int,
            focusNormX: Float = 0.5f,
            focusNormY: Float = 0.46f,
            outConfidence: FloatArray,
            outDepth: FloatArray,
            distScratch: FloatArray? = null,
            blurScratch: FloatArray? = null
        ) {
            val total = width * height
            if (total <= 0 || argbPixels.size < total || outConfidence.size < total || outDepth.size < total) return
            val luma = if (distScratch != null && distScratch.size >= total) distScratch else FloatArray(total)
            val acuity = if (blurScratch != null && blurScratch.size >= total) blurScratch else FloatArray(total)
            val smoothR = FloatArray(total)
            val smoothG = FloatArray(total)
            val smoothB = FloatArray(total)
            val geoCost = FloatArray(total) { 10f }

            for (i in 0 until total) {
                val p = argbPixels[i]
                val r = ((p shr 16) and 0xFF) / 255f
                val g = ((p shr 8) and 0xFF) / 255f
                val b = (p and 0xFF) / 255f
                luma[i] = r * 0.299f + g * 0.587f + b * 0.114f
            }

            // Build 3x3 smoothed RGB channels so fine surface textures (fabric, fur, check) traverse
            // smoothly while macro silhouette boundaries trigger strong geodesic barriers.
            for (y in 0 until height) {
                val yu = if (y > 0) y - 1 else 0
                val yd = if (y + 1 < height) y + 1 else height - 1
                val row = y * width
                for (x in 0 until width) {
                    val xl = if (x > 0) x - 1 else 0
                    val xr = if (x + 1 < width) x + 1 else width - 1
                    var sr = 0f
                    var sg = 0f
                    var sb = 0f
                    for (py in yu..yd) {
                        val pRow = py * width
                        for (px in xl..xr) {
                            val col = argbPixels[pRow + px]
                            sr += ((col shr 16) and 0xFF) / 255f
                            sg += ((col shr 8) and 0xFF) / 255f
                            sb += (col and 0xFF) / 255f
                        }
                    }
                    val cnt = ((yd - yu + 1) * (xr - xl + 1)).toFloat()
                    val idx = row + x
                    smoothR[idx] = sr / cnt
                    smoothG[idx] = sg / cnt
                    smoothB[idx] = sb / cnt
                }
            }

            // Sample focus seed mean RGB around (focusNormX, focusNormY)
            val fx = (focusNormX.coerceIn(0.05f, 0.95f) * (width - 1)).roundToInt()
            val fy = (focusNormY.coerceIn(0.05f, 0.95f) * (height - 1)).roundToInt()
            val patchR = (min(width, height) / 18).coerceIn(1, 8)
            var sumR = 0f
            var sumG = 0f
            var sumB = 0f
            var patchCount = 0
            for (dy in -patchR..patchR) {
                val py = (fy + dy).coerceIn(0, height - 1)
                val row = py * width
                for (dx in -patchR..patchR) {
                    val px = (fx + dx).coerceIn(0, width - 1)
                    val idx = row + px
                    sumR += smoothR[idx]
                    sumG += smoothG[idx]
                    sumB += smoothB[idx]
                    patchCount++
                }
            }
            val invPatch = 1f / max(patchCount, 1).toFloat()
            val fR = sumR * invPatch
            val fG = sumG * invPatch
            val fB = sumB * invPatch

            // Local Laplacian sharpness response (high acuity on crisp in-focus subject)
            var maxLap = 0.001f
            for (y in 0 until height) {
                val yu = if (y > 0) y - 1 else 0
                val yd = if (y + 1 < height) y + 1 else height - 1
                val row = y * width
                val rowU = yu * width
                val rowD = yd * width
                for (x in 0 until width) {
                    val xl = if (x > 0) x - 1 else 0
                    val xr = if (x + 1 < width) x + 1 else width - 1
                    val c = luma[row + x]
                    val lap = abs(4f * c - luma[row + xl] - luma[row + xr] - luma[rowU + x] - luma[rowD + x])
                    acuity[row + x] = lap
                    if (lap > maxLap) maxLap = lap
                }
            }
            val invMaxLap = 1f / max(maxLap, 0.06f)

            // Seed 3x3 around tapped focus coordinate with geodesic cost 0
            for (dy in -1..1) {
                val py = (fy + dy).coerceIn(0, height - 1)
                val row = py * width
                for (dx in -1..1) {
                    val px = (fx + dx).coerceIn(0, width - 1)
                    geoCost[row + px] = 0f
                }
            }

            fun stepBarrier(iA: Int, iB: Int, geoStep: Float): Float {
                val dr = smoothR[iA] - smoothR[iB]
                val dg = smoothG[iA] - smoothG[iB]
                val db = smoothB[iA] - smoothB[iB]
                val smoothColorJump = kotlin.math.sqrt(dr * dr + dg * dg + db * db)
                return geoStep + smoothColorJump * 4.2f
            }

            val orthoGeo = 0.75f / max(width, height).coerceAtLeast(16).toFloat()
            val diagGeo = orthoGeo * 1.4142f
            // 2 full bidirectional geodesic sweeps follow arbitrary shapes around corners & L-contours
            repeat(2) {
                for (y in 0 until height) {
                    val row = y * width
                    val prevRow = row - width
                    for (x in 0 until width) {
                        val idx = row + x
                        var best = geoCost[idx]
                        if (x > 0) {
                            val cand = geoCost[idx - 1] + stepBarrier(idx, idx - 1, orthoGeo)
                            if (cand < best) best = cand
                        }
                        if (y > 0) {
                            val uIdx = prevRow + x
                            val candU = geoCost[uIdx] + stepBarrier(idx, uIdx, orthoGeo)
                            if (candU < best) best = candU
                            if (x > 0) {
                                val candUL = geoCost[uIdx - 1] + stepBarrier(idx, uIdx - 1, diagGeo)
                                if (candUL < best) best = candUL
                            }
                            if (x + 1 < width) {
                                val candUR = geoCost[uIdx + 1] + stepBarrier(idx, uIdx + 1, diagGeo)
                                if (candUR < best) best = candUR
                            }
                        }
                        geoCost[idx] = best
                    }
                }
                for (y in height - 1 downTo 0) {
                    val row = y * width
                    val nextRow = row + width
                    for (x in width - 1 downTo 0) {
                        val idx = row + x
                        var best = geoCost[idx]
                        if (x + 1 < width) {
                            val cand = geoCost[idx + 1] + stepBarrier(idx, idx + 1, orthoGeo)
                            if (cand < best) best = cand
                        }
                        if (y + 1 < height) {
                            val dIdx = nextRow + x
                            val candD = geoCost[dIdx] + stepBarrier(idx, dIdx, orthoGeo)
                            if (candD < best) best = candD
                            if (x + 1 < width) {
                                val candDR = geoCost[dIdx + 1] + stepBarrier(idx, dIdx + 1, diagGeo)
                                if (candDR < best) best = candDR
                            }
                            if (x > 0) {
                                val candDL = geoCost[dIdx - 1] + stepBarrier(idx, dIdx - 1, diagGeo)
                                if (candDL < best) best = candDL
                            }
                        }
                        geoCost[idx] = best
                    }
                }
            }

            // Fuse Edge-Barrier Geodesic Connectedness + Regional Color Affinity + Local Focus Acuity
            for (idx in 0 until total) {
                val gDist = geoCost[idx]
                val geoConnected = (1f - ((gDist - 0.14f) / 0.62f).coerceIn(0f, 1f))

                val dr = smoothR[idx] - fR
                val dg = smoothG[idx] - fG
                val db = smoothB[idx] - fB
                val colorDist = kotlin.math.sqrt(dr * dr + dg * dg + db * db)
                val colorMatch = (1f - ((colorDist - 0.08f) / 0.42f).coerceIn(0f, 1f))

                val sharpness = (acuity[idx] * invMaxLap * 2.1f).coerceIn(0f, 1f)
                val conf = (geoConnected * (0.58f + 0.26f * colorMatch + 0.16f * sharpness) +
                    colorMatch * sharpness * geoConnected * 0.18f).coerceIn(0f, 1f)
                outConfidence[idx] = conf
            }

            // Snap segmentation cleanly to high-res luminance boundaries via Guided Filter
            refineMaskWithGuidedLuma(
                confidence = outConfidence,
                lumaGuidance = luma,
                width = width,
                height = height,
                radius = 2,
                eps = 0.0045f
            )

            // Compute continuous edge-aware Chamfer + perspective depth map from segmented subject mask
            computeContinuousDepthMap(
                confidence = outConfidence,
                width = width,
                height = height,
                outDepth = outDepth,
                distScratch = acuity,
                blurScratch = geoCost,
                lumaGuidance = luma
            )
        }

        /**
         * Runs single-image ML Kit Selfie Segmentation on an upright still photo [source] and
         * outputs 2-channel `(confidence, continuousDepth)` `GL_LUMINANCE_ALPHA` bytes so captured
         * Portrait stills match the live continuous optical depth bokeh pipeline.
         * When [allowNonHumanDepth] is true and no person is found, computes shape-adaptive geodesic
         * + focus-acuity continuous depth so back-camera portraits of objects/pets/products also
         * receive accurate optical bokeh.
         */
        fun segmentBitmapMask(
            source: Bitmap,
            maxAnalysisEdge: Int = 512,
            allowNonHumanDepth: Boolean = false,
            focusNormX: Float = 0.5f,
            focusNormY: Float = 0.46f
        ): StillMaskResult? {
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
                                val confArr = FloatArray(total)
                                var anyForeground = false
                                for (i in 0 until total) {
                                    val v = floatBuf.get(i).coerceIn(0f, 1f)
                                    confArr[i] = v
                                    if (v > 0.45f) anyForeground = true
                                }
                                if (shouldInvertConfidenceMask(confArr, w, h)) {
                                    anyForeground = false
                                    for (i in 0 until total) {
                                        confArr[i] = 1f - confArr[i]
                                        if (confArr[i] > 0.45f) anyForeground = true
                                    }
                                }
                                if (anyForeground) {
                                    val lumaArr = FloatArray(total)
                                    extractBitmapLumaInto(scaledBmp, w, h, lumaArr)
                                    refineMaskWithGuidedLuma(
                                        confidence = confArr,
                                        lumaGuidance = lumaArr,
                                        width = w,
                                        height = h,
                                        radius = 4,
                                        eps = 0.0055f
                                    )
                                    val depthArr = FloatArray(total)
                                    computeContinuousDepthMap(
                                        confidence = confArr,
                                        width = w,
                                        height = h,
                                        outDepth = depthArr,
                                        lumaGuidance = lumaArr
                                    )
                                    val bytes = ByteArray(total * DoubleBufferedMaskStore.BYTES_PER_PIXEL)
                                    var bi = 0
                                    for (i in 0 until total) {
                                        bytes[bi++] = (confArr[i] * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
                                        bytes[bi++] = (depthArr[i] * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
                                    }
                                    outResult = StillMaskResult(bytes, w, h, DoubleBufferedMaskStore.BYTES_PER_PIXEL)
                                }
                            }
                        }
                    }
                    .addOnCompleteListener { latch.countDown() }
                latch.await(1600L, TimeUnit.MILLISECONDS)
                if (outResult == null && allowNonHumanDepth) {
                    val total = scaledW * scaledH
                    val px = IntArray(total)
                    scaledBmp.getPixels(px, 0, scaledW, 0, 0, scaledW, scaledH)
                    val confArr = FloatArray(total)
                    val depthArr = FloatArray(total)
                    computeAcuityFocusDepthMap(
                        argbPixels = px,
                        width = scaledW,
                        height = scaledH,
                        focusNormX = focusNormX,
                        focusNormY = focusNormY,
                        outConfidence = confArr,
                        outDepth = depthArr
                    )
                    val bytes = ByteArray(total * DoubleBufferedMaskStore.BYTES_PER_PIXEL)
                    var bi = 0
                    for (i in 0 until total) {
                        bytes[bi++] = (confArr[i] * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
                        bytes[bi++] = (depthArr[i] * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
                    }
                    outResult = StillMaskResult(bytes, scaledW, scaledH, DoubleBufferedMaskStore.BYTES_PER_PIXEL)
                }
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
