package com.kimo.feature.camera.effects

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import com.kimo.feature.camera.domain.model.SnapFaceState
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Lightweight ML Kit Face Landmark & Roll analyzer modeled after Snapchat's AR lens pipeline:
 * - Uses [FaceDetectorOptions.PERFORMANCE_MODE_FAST] + landmarks + smiling classification.
 * - Supports budget-tier frame skipping (`frameSkipMod = 2` -> ~30 FPS ML on <=4GB RAM devices)
 *   while preview stays locked at 60 FPS.
 * - Publishes normalized OpenGL bottom-up UV coordinates (`0..1`) lock-free into [SnapFaceState]
 *   and pushes directly to [onFaceStateUpdated] on completion.
 */
class SnapFaceAnalyzer(
    isFrontCamera: Boolean = true,
    @Volatile var frameSkipMod: Int = 1,
    private val maxAnalysisDim: Int = 240,
    private val onFaceStateUpdated: (SnapFaceState) -> Unit
) : ImageAnalysis.Analyzer {

    @Volatile
    var isEnabled: Boolean = false
        set(value) {
            field = value
            if (!value) {
                latestState.set(SnapFaceState.NONE)
                onFaceStateUpdated(SnapFaceState.NONE)
            }
        }

    @Volatile
    var isFrontCamera: Boolean = isFrontCamera

    val latestState = AtomicReference(SnapFaceState.NONE)

    private val detector: FaceDetector? = runCatching {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(0.16f)
            .build()
        FaceDetection.getClient(options)
    }.onFailure { err ->
        Log.w(TAG, "ML Kit Face Detection unavailable: ${err.message}")
    }.getOrNull()

    private val isProcessing = AtomicBoolean(false)
    private var frameCounter: Int = 0
    private var rawBitmap: Bitmap? = null
    private val inputRing = arrayOfNulls<Bitmap>(2)
    private val inputCanvas = arrayOfNulls<Canvas>(2)
    private var ringIndex = 0
    private val drawMatrix = Matrix()
    private val filterPaint = Paint(Paint.FILTER_BITMAP_FLAG)

    val isReady: Boolean
        get() = detector != null

    override fun analyze(imageProxy: ImageProxy) {
        try {
            if (!isEnabled || detector == null) return
            val mod = frameSkipMod.coerceAtLeast(1)
            val idx = frameCounter++
            if (idx % mod != 0) return
            if (!isProcessing.compareAndSet(false, true)) return

            var dispatched = false
            try {
                val srcW = imageProxy.width
                val srcH = imageProxy.height
                if (srcW <= 0 || srcH <= 0) return
                val rotDeg = imageProxy.imageInfo.rotationDegrees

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
                    val rotated = (rotDeg == 90 || rotDeg == 270)
                    val uprightW = if (rotated) srcH else srcW
                    val uprightH = if (rotated) srcW else srcH
                    val scale = maxAnalysisDim.toFloat() / max(uprightW, uprightH).toFloat()
                    val dstW = (uprightW * scale).roundToInt().coerceAtLeast(24)
                    val dstH = (uprightH * scale).roundToInt().coerceAtLeast(24)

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
                    inputCanvas[slot]?.drawBitmap(srcBitmap, drawMatrix, filterPaint)

                    dispatched = submitUprightBitmapInternal(targetBmp)
                } finally {
                    ownedTempBitmap?.let { if (!it.isRecycled) it.recycle() }
                }
            } finally {
                if (!dispatched) {
                    isProcessing.set(false)
                }
            }
        } catch (t: Throwable) {
            isProcessing.set(false)
            Log.d(TAG, "Skipped transient face frame: ${t.message}")
        } finally {
            imageProxy.close()
        }
    }

    /**
     * Shared zero-copy path invoked when [StageLightMaskAnalyzer] has already converted and
     * uprighted an analysis frame. Respects budget frame skipping and non-blocking guard.
     */
    fun processSharedUprightBitmap(uprightBitmap: Bitmap) {
        if (!isEnabled || detector == null || uprightBitmap.isRecycled) return
        val mod = frameSkipMod.coerceAtLeast(1)
        val idx = frameCounter++
        if (idx % mod != 0) return
        if (!isProcessing.compareAndSet(false, true)) return

        var dispatched = false
        try {
            val w = uprightBitmap.width.coerceAtLeast(1)
            val h = uprightBitmap.height.coerceAtLeast(1)
            val slot = ringIndex
            ringIndex = 1 - ringIndex
            val targetBmp = inputRing[slot]?.takeIf { it.width == w && it.height == h && !it.isRecycled }
                ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                    inputRing[slot]?.recycle()
                    inputRing[slot] = it
                    inputCanvas[slot] = Canvas(it)
                }
            inputCanvas[slot]?.drawBitmap(uprightBitmap, 0f, 0f, null)
            dispatched = submitUprightBitmapInternal(targetBmp)
        } catch (t: Throwable) {
            Log.d(TAG, "Shared face dispatch skipped: ${t.message}")
        } finally {
            if (!dispatched) {
                isProcessing.set(false)
            }
        }
    }

    private fun submitUprightBitmapInternal(uprightBitmap: Bitmap): Boolean {
        val det = detector ?: return false
        val w = uprightBitmap.width.toFloat().coerceAtLeast(1f)
        val h = uprightBitmap.height.toFloat().coerceAtLeast(1f)
        val inputImage = InputImage.fromBitmap(uprightBitmap, 0)
        det.process(inputImage)
            .addOnSuccessListener { faces ->
                if (!isEnabled) return@addOnSuccessListener
                val next = mapLargestFaceToState(faces, w, h, previous = latestState.get())
                latestState.set(next)
                onFaceStateUpdated(next)
            }
            .addOnFailureListener { err ->
                Log.d(TAG, "Face frame skipped: ${err.message}")
            }
            .addOnCompleteListener {
                isProcessing.set(false)
            }
        return true
    }

    fun close() {
        isEnabled = false
        runCatching { detector?.close() }
        rawBitmap?.let { if (!it.isRecycled) it.recycle() }
        rawBitmap = null
        for (i in inputRing.indices) {
            inputRing[i]?.let { if (!it.isRecycled) it.recycle() }
            inputRing[i] = null
            inputCanvas[i] = null
        }
    }

    companion object {
        private const val TAG = "SnapFaceAnalyzer"

        internal fun shouldRunInferenceForFrame(frameIndex: Int, frameSkipMod: Int): Boolean {
            val mod = frameSkipMod.coerceAtLeast(1)
            return frameIndex >= 0 && (frameIndex % mod) == 0
        }

        internal fun mapBitmapPointToGlUv(xPx: Float, yPx: Float, width: Float, height: Float): Pair<Float, Float> {
            val u = (xPx / width.coerceAtLeast(1f)).coerceIn(0.02f, 0.98f)
            val v = (1f - (yPx / height.coerceAtLeast(1f))).coerceIn(0.02f, 0.98f)
            return u to v
        }

        private fun mapLargestFaceToState(
            faces: List<Face>,
            width: Float,
            height: Float,
            previous: SnapFaceState
        ): SnapFaceState {
            val primary = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
                ?: return SnapFaceState.NONE
            val box = primary.boundingBox
            val cx = box.exactCenterX()
            val cy = box.exactCenterY()
            val halfW = (box.width() * 0.5f).coerceAtLeast(width * 0.08f)
            val halfH = (box.height() * 0.5f).coerceAtLeast(height * 0.10f)

            val lEyePt = primary.getLandmark(FaceLandmark.LEFT_EYE)?.position
            val rEyePt = primary.getLandmark(FaceLandmark.RIGHT_EYE)?.position
            val nosePt = primary.getLandmark(FaceLandmark.NOSE_BASE)?.position
            val mouthPt = primary.getLandmark(FaceLandmark.MOUTH_BOTTOM)?.position

            val (rawLeX, rawLeY) = mapBitmapPointToGlUv(
                lEyePt?.x ?: (cx - halfW * 0.34f),
                lEyePt?.y ?: (cy - halfH * 0.18f),
                width,
                height
            )
            val (rawReX, rawReY) = mapBitmapPointToGlUv(
                rEyePt?.x ?: (cx + halfW * 0.34f),
                rEyePt?.y ?: (cy - halfH * 0.18f),
                width,
                height
            )
            // Ensure leftEyeX <= rightEyeX for consistent GL shader ear-to-ear axis
            val (leX, leY, reX, reY) = if (rawLeX <= rawReX) {
                floatArrayOf(rawLeX, rawLeY, rawReX, rawReY)
            } else {
                floatArrayOf(rawReX, rawReY, rawLeX, rawLeY)
            }.let { Tuple4(it[0], it[1], it[2], it[3]) }

            val (noseX, noseY) = mapBitmapPointToGlUv(
                nosePt?.x ?: cx,
                nosePt?.y ?: (cy + halfH * 0.06f),
                width,
                height
            )
            val (mouthX, mouthY) = mapBitmapPointToGlUv(
                mouthPt?.x ?: cx,
                mouthPt?.y ?: (cy + halfH * 0.44f),
                width,
                height
            )
            val (_, chinY) = mapBitmapPointToGlUv(cx, box.bottom.toFloat(), width, height)
            val eyeDist = hypot((reX - leX).toDouble(), (reY - leY).toDouble()).toFloat().coerceIn(0.05f, 0.55f)
            val rollRad = atan2((reY - leY).toDouble(), (reX - leX).toDouble()).toFloat()
            val smile = (primary.smilingProbability ?: 0f).coerceIn(0f, 1f)

            val blend = if (previous.hasFace) 0.58f else 1f
            fun smooth(prev: Float, cur: Float) = prev + (cur - prev) * blend

            return SnapFaceState(
                hasFace = true,
                leftEyeX = smooth(previous.leftEyeX, leX),
                leftEyeY = smooth(previous.leftEyeY, leY),
                rightEyeX = smooth(previous.rightEyeX, reX),
                rightEyeY = smooth(previous.rightEyeY, reY),
                noseX = smooth(previous.noseX, noseX),
                noseY = smooth(previous.noseY, noseY),
                mouthX = smooth(previous.mouthX, mouthX),
                mouthY = smooth(previous.mouthY, mouthY),
                chinY = smooth(previous.chinY, chinY),
                eyeDistance = smooth(previous.eyeDistance, eyeDist),
                headRollRad = smooth(previous.headRollRad, rollRad),
                smileProb = smooth(previous.smileProb, smile)
            )
        }

        private data class Tuple4(val a: Float, val b: Float, val c: Float, val d: Float)
    }
}
