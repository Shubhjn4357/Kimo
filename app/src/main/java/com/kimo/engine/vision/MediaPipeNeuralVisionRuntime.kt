package com.kimo.engine.vision

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.ByteBufferExtractor
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facedetector.FaceDetector
import com.google.mediapipe.tasks.vision.imagesegmenter.ImageSegmenter
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector
import com.kimo.domain.analysis.NormalizedRect
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

private const val MP_VISION_TAG = "MediaPipeVisionRuntime"

data class NeuralVisionFrameOutput(
    val faces: List<NormalizedRect> = emptyList(),
    val persons: List<NormalizedRect> = emptyList(),
    val objects: List<Pair<String, NormalizedRect>> = emptyList(),
    val hasForegroundMask: Boolean = false,
    val foregroundBox: NormalizedRect? = null,
    val foregroundCoverage: Float = 0f,
    val usedFaceDetector: Boolean = false,
    val usedObjectDetector: Boolean = false,
    val usedSegmenter: Boolean = false
) {
    val usedAnyNeuralModel: Boolean
        get() = usedFaceDetector || usedObjectDetector || usedSegmenter

    fun activeRuntimeSummary(): String {
        val parts = buildList {
            if (usedFaceDetector) add("BlazeFace")
            if (usedObjectDetector) add("EfficientDet")
            if (usedSegmenter) add("SelfieSeg")
        }
        return if (parts.isEmpty()) "Deterministic Pixel Vision" else "MediaPipe Neural (${parts.joinToString(" + ")})"
    }
}

/**
 * 100% offline native MediaPipe Tasks Vision runtime.
 * Dynamically memory-maps downloaded `.tflite` weights from app-private `filesDir/models/`
 * into `BaseOptions.setModelAssetBuffer(...)` and runs real neural FaceDetector,
 * ObjectDetector, and ImageSegmenter inference on Android arm64-v8a.
 */
class MediaPipeNeuralVisionRuntime(
    private val context: Context,
    private val resolveModelFile: (modelId: String) -> File?
) : Closeable {

    private val lock = Any()
    private var faceDetector: FaceDetector? = null
    private var faceModelKey: String? = null

    private var objectDetector: ObjectDetector? = null
    private var objectModelKey: String? = null

    private var imageSegmenter: ImageSegmenter? = null
    private var segmenterModelKey: String? = null

    fun hasAnyInstalledVisionModel(): Boolean {
        return resolveModelFile(MODEL_BLAZE_FACE) != null ||
            resolveModelFile(MODEL_EFFICIENTDET) != null ||
            resolveModelFile(MODEL_SELFIE_SEGMENTER) != null
    }

    fun analyzeFrame(bitmap: Bitmap): NeuralVisionFrameOutput {
        val w = bitmap.width.coerceAtLeast(1).toFloat()
        val h = bitmap.height.coerceAtLeast(1).toFloat()

        val faceFile = resolveModelFile(MODEL_BLAZE_FACE)
        val objFile = resolveModelFile(MODEL_EFFICIENTDET)
        val segFile = resolveModelFile(MODEL_SELFIE_SEGMENTER)
        if (faceFile == null && objFile == null && segFile == null) {
            return NeuralVisionFrameOutput()
        }

        // MediaPipe requires ARGB_8888 Bitmaps
        val ownsCopy = bitmap.config != Bitmap.Config.ARGB_8888
        val argbBitmap = if (ownsCopy) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return NeuralVisionFrameOutput()
        } else {
            bitmap
        }

        val mpImage = BitmapImageBuilder(argbBitmap).build()
        return try {
            val faces = mutableListOf<NormalizedRect>()
            val persons = mutableListOf<NormalizedRect>()
            val objects = mutableListOf<Pair<String, NormalizedRect>>()
            var usedFace = false
            var usedObj = false
            var usedSeg = false
            var fgBox: NormalizedRect? = null
            var fgCoverage = 0f

            // 1. Real MediaPipe BlazeFace neural face detection
            if (faceFile != null) {
                runCatching {
                    val detector = getOrCreateFaceDetector(faceFile)
                    val res = detector.detect(mpImage)
                    usedFace = true
                    res.detections().forEach { det ->
                        val box = det.boundingBox()
                        val rect = NormalizedRect(
                            left = (box.left / w).coerceIn(0f, 0.98f),
                            top = (box.top / h).coerceIn(0f, 0.98f),
                            right = (box.right / w).coerceIn(0.02f, 1f),
                            bottom = (box.bottom / h).coerceIn(0.02f, 1f)
                        )
                        if (rect.width > 0.01f && rect.height > 0.01f) {
                            faces.add(rect)
                        }
                    }
                }.onFailure { err ->
                    Log.w(MP_VISION_TAG, "MediaPipe FaceDetector inference error: ${err.message}")
                }
            }

            // 2. Real MediaPipe EfficientDet neural object & multi-person detection
            if (objFile != null) {
                runCatching {
                    val detector = getOrCreateObjectDetector(objFile)
                    val res = detector.detect(mpImage)
                    usedObj = true
                    res.detections().forEach { det ->
                        val box = det.boundingBox()
                        val rect = NormalizedRect(
                            left = (box.left / w).coerceIn(0f, 0.98f),
                            top = (box.top / h).coerceIn(0f, 0.98f),
                            right = (box.right / w).coerceIn(0.02f, 1f),
                            bottom = (box.bottom / h).coerceIn(0.02f, 1f)
                        )
                        val topCat = det.categories().firstOrNull()
                        val label = topCat?.categoryName()?.ifBlank { "object" } ?: "object"
                        if (rect.width > 0.01f && rect.height > 0.01f) {
                            objects.add(label to rect)
                            if (label.equals("person", ignoreCase = true)) {
                                persons.add(rect)
                            }
                        }
                    }
                }.onFailure { err ->
                    Log.w(MP_VISION_TAG, "MediaPipe ObjectDetector inference error: ${err.message}")
                }
            }

            // 3. Real MediaPipe SelfieSegmenter neural foreground person segmentation
            if (segFile != null) {
                runCatching {
                    val segmenter = getOrCreateImageSegmenter(segFile)
                    val res = segmenter.segment(mpImage)
                    usedSeg = true
                    val catMaskOpt = res.categoryMask()
                    if (catMaskOpt.isPresent) {
                        val maskImg = catMaskOpt.get()
                        try {
                            val mw = maskImg.width.coerceAtLeast(1)
                            val mh = maskImg.height.coerceAtLeast(1)
                            val maskBuf = ByteBufferExtractor.extract(maskImg)
                            val stats = extractForegroundMaskStats(maskBuf, mw, mh)
                            fgCoverage = stats.first
                            fgBox = stats.second
                        } finally {
                            runCatching { maskImg.close() }
                        }
                    }
                }.onFailure { err ->
                    Log.w(MP_VISION_TAG, "MediaPipe ImageSegmenter inference error: ${err.message}")
                }
            }

            // Derive person torso box from detected faces if EfficientDet isn't installed
            if (persons.isEmpty() && faces.isNotEmpty()) {
                faces.forEach { face ->
                    persons.add(
                        NormalizedRect(
                            left = (face.left - face.width * 0.45f).coerceIn(0f, 0.95f),
                            top = (face.top - face.height * 0.1f).coerceIn(0f, 0.95f),
                            right = (face.right + face.width * 0.45f).coerceIn(0.05f, 1f),
                            bottom = (face.bottom + face.height * 1.9f).coerceIn(face.bottom, 1f)
                        )
                    )
                }
            } else if (persons.isEmpty() && fgBox != null) {
                persons.add(fgBox)
            }

            NeuralVisionFrameOutput(
                faces = faces,
                persons = persons,
                objects = objects,
                hasForegroundMask = usedSeg && fgCoverage >= 0.03f,
                foregroundBox = fgBox,
                foregroundCoverage = fgCoverage,
                usedFaceDetector = usedFace,
                usedObjectDetector = usedObj,
                usedSegmenter = usedSeg
            )
        } finally {
            runCatching { mpImage.close() }
            if (ownsCopy && !argbBitmap.isRecycled) {
                argbBitmap.recycle()
            }
        }
    }

    private fun getOrCreateFaceDetector(file: File): FaceDetector {
        val key = "${file.absolutePath}:${file.lastModified()}"
        synchronized(lock) {
            if (faceDetector != null && faceModelKey == key) return faceDetector!!
            runCatching { faceDetector?.close() }
            val base = BaseOptions.builder()
                .setModelAssetBuffer(mapFileReadOnly(file))
                .build()
            val options = FaceDetector.FaceDetectorOptions.builder()
                .setBaseOptions(base)
                .setRunningMode(RunningMode.IMAGE)
                .setMinDetectionConfidence(0.45f)
                .build()
            val created = FaceDetector.createFromOptions(context, options)
            faceDetector = created
            faceModelKey = key
            return created
        }
    }

    private fun getOrCreateObjectDetector(file: File): ObjectDetector {
        val key = "${file.absolutePath}:${file.lastModified()}"
        synchronized(lock) {
            if (objectDetector != null && objectModelKey == key) return objectDetector!!
            runCatching { objectDetector?.close() }
            val base = BaseOptions.builder()
                .setModelAssetBuffer(mapFileReadOnly(file))
                .build()
            val options = ObjectDetector.ObjectDetectorOptions.builder()
                .setBaseOptions(base)
                .setRunningMode(RunningMode.IMAGE)
                .setMaxResults(6)
                .setScoreThreshold(0.38f)
                .build()
            val created = ObjectDetector.createFromOptions(context, options)
            objectDetector = created
            objectModelKey = key
            return created
        }
    }

    private fun getOrCreateImageSegmenter(file: File): ImageSegmenter {
        val key = "${file.absolutePath}:${file.lastModified()}"
        synchronized(lock) {
            if (imageSegmenter != null && segmenterModelKey == key) return imageSegmenter!!
            runCatching { imageSegmenter?.close() }
            val base = BaseOptions.builder()
                .setModelAssetBuffer(mapFileReadOnly(file))
                .build()
            val options = ImageSegmenter.ImageSegmenterOptions.builder()
                .setBaseOptions(base)
                .setRunningMode(RunningMode.IMAGE)
                .setOutputCategoryMask(true)
                .setOutputConfidenceMasks(false)
                .build()
            val created = ImageSegmenter.createFromOptions(context, options)
            imageSegmenter = created
            segmenterModelKey = key
            return created
        }
    }

    override fun close() {
        synchronized(lock) {
            runCatching { faceDetector?.close() }
            runCatching { objectDetector?.close() }
            runCatching { imageSegmenter?.close() }
            faceDetector = null
            objectDetector = null
            imageSegmenter = null
            faceModelKey = null
            objectModelKey = null
            segmenterModelKey = null
        }
    }

    companion object {
        const val MODEL_BLAZE_FACE = "mediapipe_blaze_face_short"
        const val MODEL_SELFIE_SEGMENTER = "mediapipe_selfie_segmenter"
        const val MODEL_EFFICIENTDET = "mediapipe_efficientdet_lite0"

        private fun mapFileReadOnly(file: File): MappedByteBuffer {
            FileInputStream(file).use { fis ->
                return fis.channel.map(FileChannel.MapMode.READ_ONLY, 0L, file.length())
            }
        }

        internal fun extractForegroundMaskStats(
            maskBuffer: java.nio.ByteBuffer,
            width: Int,
            height: Int
        ): Pair<Float, NormalizedRect?> {
            val dup = maskBuffer.duplicate()
            dup.rewind()
            val total = (width * height).coerceAtLeast(1)
            var fgCount = 0
            var minX = width
            var maxX = 0
            var minY = height
            var maxY = 0
            val count = minOf(total, dup.remaining())
            for (i in 0 until count) {
                val category = dup.get().toInt() and 0xFF
                if (category > 0) {
                    val y = i / width
                    val x = i % width
                    fgCount++
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
            val coverage = fgCount.toFloat() / total.toFloat()
            val box = if (fgCount > total * 0.02f && maxX > minX && maxY > minY) {
                NormalizedRect(
                    left = (minX.toFloat() / width).coerceIn(0f, 0.98f),
                    top = (minY.toFloat() / height).coerceIn(0f, 0.98f),
                    right = ((maxX + 1).toFloat() / width).coerceIn(0.02f, 1f),
                    bottom = ((maxY + 1).toFloat() / height).coerceIn(0.02f, 1f)
                )
            } else {
                null
            }
            return coverage to box
        }
    }
}
