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

    fun hasSelfieSegmenterInstalled(): Boolean {
        return resolveModelFile(MODEL_SELFIE_SEGMENTER) != null
    }

    fun resolveSelfieSegmenterFile(): File? = resolveModelFile(MODEL_SELFIE_SEGMENTER)

    fun resolveMonocularDepthFile(): File? {
        val registered = resolveModelFile(MODEL_MONOCULAR_DEPTH)
        if (registered != null && registered.exists() && registered.length() > 0L) return registered
        val modelsDir = File(context.filesDir, "models")
        if (!modelsDir.isDirectory) return null
        return modelsDir.listFiles()?.firstOrNull { f ->
            f.isFile && f.length() > 1024L &&
                f.name.endsWith(".onnx", ignoreCase = true) &&
                f.name.contains("depth", ignoreCase = true)
        }
    }

    data class SegmentedMaskFrame(
        val maskBytes: ByteArray,
        val width: Int,
        val height: Int
    )

    /**
     * Meta-style lightweight neural segmentation pass (Stage 1 of Hybrid Pipeline):
     * runs MediaPipe SelfieSegmenter at compact resolution and outputs raw 8-bit foreground
     * probability bytes (`0..255`) for zero-copy upload into the GPU temporal EMA +
     * Joint Bilateral Edge-Guided Upsampling fragment shader (zero ARGB bitmap allocation!).
     */
    fun segmentForegroundMaskBytes(source: Bitmap): SegmentedMaskFrame? {
        val segFile = resolveModelFile(MODEL_SELFIE_SEGMENTER) ?: return null
        if (source.isRecycled || source.width < 16 || source.height < 16) return null

        val maxDim = 256
        val needsDownscale = source.width > maxDim || source.height > maxDim
        val working = if (needsDownscale) {
            val scale = maxDim.toFloat() / maxOf(source.width, source.height).toFloat()
            val tw = (source.width * scale).toInt().coerceAtLeast(32)
            val th = (source.height * scale).toInt().coerceAtLeast(32)
            Bitmap.createScaledBitmap(source, tw, th, true)
        } else if (source.config != Bitmap.Config.ARGB_8888) {
            source.copy(Bitmap.Config.ARGB_8888, false) ?: return null
        } else {
            source
        }
        val ownsWorking = working !== source
        val mpImage = BitmapImageBuilder(working).build()
        return try {
            val segmenter = getOrCreateImageSegmenter(segFile)
            val result = segmenter.segment(mpImage)
            val confMasksOpt = result.confidenceMasks()
            if (confMasksOpt.isPresent && confMasksOpt.get().isNotEmpty()) {
                val masks = confMasksOpt.get()
                val fgMaskImg = if (masks.size >= 2) masks[1] else masks[0]
                try {
                    val mw = fgMaskImg.width.coerceAtLeast(1)
                    val mh = fgMaskImg.height.coerceAtLeast(1)
                    val total = mw * mh
                    val floatBuf = ByteBufferExtractor.extract(fgMaskImg).asFloatBuffer()
                    val floats = FloatArray(total)
                    floatBuf.rewind()
                    floatBuf.get(floats, 0, minOf(total, floatBuf.remaining()))

                    val cornerAvg = (floats[0] + floats[mw - 1] + floats[(mh - 1) * mw] + floats[total - 1]) * 0.25f
                    val centerVal = floats[(mh / 2) * mw + (mw / 2)]
                    val invertMask = masks.size == 1 && cornerAvg > 0.65f && centerVal < 0.45f

                    val outBytes = ByteArray(total)
                    for (i in 0 until total) {
                        val p = if (invertMask) 1f - floats[i] else floats[i]
                        outBytes[i] = (p.coerceIn(0f, 1f) * 255f).toInt().toByte()
                    }
                    SegmentedMaskFrame(outBytes, mw, mh)
                } finally {
                    masks.forEach { m -> runCatching { m.close() } }
                }
            } else {
                val catOpt = result.categoryMask()
                if (!catOpt.isPresent) return null
                val catImg = catOpt.get()
                try {
                    val mw = catImg.width.coerceAtLeast(1)
                    val mh = catImg.height.coerceAtLeast(1)
                    val total = mw * mh
                    val byteBuf = ByteBufferExtractor.extract(catImg)
                    byteBuf.rewind()
                    val raw = ByteArray(total)
                    byteBuf.get(raw, 0, minOf(total, byteBuf.remaining()))
                    val c0 = raw[0].toInt() and 0xFF
                    val c1 = raw[mw - 1].toInt() and 0xFF
                    val bgVal = if (c0 == c1) c0 else 0
                    val outBytes = ByteArray(total)
                    for (i in 0 until total) {
                        outBytes[i] = if ((raw[i].toInt() and 0xFF) != bgVal) 0xFF.toByte() else 0
                    }
                    SegmentedMaskFrame(outBytes, mw, mh)
                } finally {
                    runCatching { catImg.close() }
                }
            }
        } catch (e: Throwable) {
            Log.w(MP_VISION_TAG, "SelfieSegmenter GPU mask byte extraction error: ${e.message}")
            null
        } finally {
            runCatching { mpImage.close() }
            if (ownsWorking && !working.isRecycled) {
                working.recycle()
            }
        }
    }

    /**
     * Instagram Edits-style real-time neural person cutout using MediaPipe SelfieSegmenter
     * confidence masks. Returns an ARGB_8888 bitmap containing ONLY the foreground subject
     * with smooth feathered alpha edges over a transparent background, ready to composite over
     * Chroma Green (#00B140), custom photo, or looping video backdrops.
     */
    fun segmentForegroundCutout(
        source: Bitmap,
        threshold: Float = 0.42f,
        softness: Float = 0.18f
    ): Bitmap? {
        val segFile = resolveModelFile(MODEL_SELFIE_SEGMENTER) ?: return null
        if (source.isRecycled || source.width < 16 || source.height < 16) return null

        val ownsCopy = source.config != Bitmap.Config.ARGB_8888
        val argbBitmap = if (ownsCopy) {
            source.copy(Bitmap.Config.ARGB_8888, false) ?: return null
        } else {
            source
        }

        val mpImage = BitmapImageBuilder(argbBitmap).build()
        return try {
            val segmenter = getOrCreateImageSegmenter(segFile)
            val result = segmenter.segment(mpImage)
            val w = argbBitmap.width
            val h = argbBitmap.height
            val srcPixels = IntArray(w * h)
            argbBitmap.getPixels(srcPixels, 0, w, 0, 0, w, h)
            val outPixels = IntArray(w * h)

            val lowEdge = (threshold - softness * 0.5f).coerceIn(0.05f, 0.85f)
            val highEdge = (threshold + softness * 0.5f).coerceIn(lowEdge + 0.04f, 0.98f)
            val invSpan = 1f / (highEdge - lowEdge)

            val confMasksOpt = result.confidenceMasks()
            if (confMasksOpt.isPresent && confMasksOpt.get().isNotEmpty()) {
                val masks = confMasksOpt.get()
                // SelfieSegmenter: channel 1 is person foreground (or channel 0 for single-channel binary model)
                val fgMaskImg = if (masks.size >= 2) masks[1] else masks[0]
                try {
                    val mw = fgMaskImg.width.coerceAtLeast(1)
                    val mh = fgMaskImg.height.coerceAtLeast(1)
                    val floatBuf = com.google.mediapipe.framework.image.ByteBufferExtractor.extract(fgMaskImg)
                        .asFloatBuffer()
                    val maskData = FloatArray(mw * mh)
                    floatBuf.rewind()
                    floatBuf.get(maskData, 0, minOf(maskData.size, floatBuf.remaining()))

                    // Check if single-channel mask has inverted polarity (corners high = background)
                    val cornerAvg = (maskData[0] + maskData[mw - 1] + maskData[(mh - 1) * mw] + maskData[mh * mw - 1]) * 0.25f
                    val centerVal = maskData[(mh / 2) * mw + (mw / 2)]
                    val invertMask = masks.size == 1 && cornerAvg > 0.65f && centerVal < 0.45f

                    for (y in 0 until h) {
                        val my = ((y * mh) / h).coerceIn(0, mh - 1)
                        val rowSrc = y * w
                        val rowMask = my * mw
                        for (x in 0 until w) {
                            val mx = ((x * mw) / w).coerceIn(0, mw - 1)
                            val rawProb = maskData[rowMask + mx]
                            val fgProb = if (invertMask) 1f - rawProb else rawProb
                            val t = ((fgProb - lowEdge) * invSpan).coerceIn(0f, 1f)
                            val smoothAlpha = t * t * (3f - 2f * t)
                            val a = (smoothAlpha * 255f).toInt().coerceIn(0, 255)
                            val px = srcPixels[rowSrc + x]
                            outPixels[rowSrc + x] = (a shl 24) or (px and 0x00FFFFFF)
                        }
                    }
                } finally {
                    masks.forEach { m -> runCatching { m.close() } }
                }
            } else {
                val catOpt = result.categoryMask()
                if (!catOpt.isPresent) return null
                val catImg = catOpt.get()
                try {
                    val mw = catImg.width.coerceAtLeast(1)
                    val mh = catImg.height.coerceAtLeast(1)
                    val byteBuf = ByteBufferExtractor.extract(catImg)
                    byteBuf.rewind()
                    val maskBytes = ByteArray(mw * mh)
                    byteBuf.get(maskBytes, 0, minOf(maskBytes.size, byteBuf.remaining()))
                    val c0 = maskBytes[0].toInt() and 0xFF
                    val c1 = maskBytes[mw - 1].toInt() and 0xFF
                    val bgVal = if (c0 == c1) c0 else 0

                    for (y in 0 until h) {
                        val my = ((y * mh) / h).coerceIn(0, mh - 1)
                        val rowSrc = y * w
                        val rowMask = my * mw
                        for (x in 0 until w) {
                            val mx = ((x * mw) / w).coerceIn(0, mw - 1)
                            val isFg = (maskBytes[rowMask + mx].toInt() and 0xFF) != bgVal
                            val px = srcPixels[rowSrc + x]
                            outPixels[rowSrc + x] = if (isFg) (0xFF shl 24) or (px and 0x00FFFFFF) else 0x00000000
                        }
                    }
                } finally {
                    runCatching { catImg.close() }
                }
            }

            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                setPixels(outPixels, 0, w, 0, 0, w, h)
            }
        } catch (e: Throwable) {
            Log.w(MP_VISION_TAG, "SelfieSegmenter live cutout error: ${e.message}")
            null
        } finally {
            runCatching { mpImage.close() }
            if (ownsCopy && !argbBitmap.isRecycled) {
                argbBitmap.recycle()
            }
        }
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
            val cached = faceDetector
            if (cached != null && faceModelKey == key) return cached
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
            val cached = objectDetector
            if (cached != null && objectModelKey == key) return cached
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
            val cached = imageSegmenter
            if (cached != null && segmenterModelKey == key) return cached
            runCatching { imageSegmenter?.close() }
            val base = BaseOptions.builder()
                .setModelAssetBuffer(mapFileReadOnly(file))
                .build()
            val options = ImageSegmenter.ImageSegmenterOptions.builder()
                .setBaseOptions(base)
                .setRunningMode(RunningMode.IMAGE)
                .setOutputCategoryMask(true)
                .setOutputConfidenceMasks(true)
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
        const val MODEL_MONOCULAR_DEPTH = "onnx_monocular_depth"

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
