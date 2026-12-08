package com.kimo.feature.camera.data.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.Log
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Software multi-frame still burst alignment & noise-reduction stacker (Pixel Night Sight-inspired).
 *
 * Captures 3 rapid frames via [ImageCapture.takePicture], aligns handheld translation jitter using
 * coarse-to-fine SAD block matching on a central luminance patch, and fuses pixels with an
 * outlier-rejected robust temporal average so static low-light shadow noise drops dramatically
 * while moving subjects stay crisp with zero ghosting.
 */
object BurstFrameStacker {
    private const val TAG = "BurstFrameStacker"
    private const val DEFAULT_MAX_EDGE = 2560

    fun captureBurstToFile(
        imageCapture: ImageCapture,
        outputFile: File,
        frameCount: Int = 3,
        maxEdge: Int = DEFAULT_MAX_EDGE,
        executor: Executor,
        mainExecutor: Executor,
        onCompleted: (savedFile: File?, usedBurst: Boolean, error: String?) -> Unit
    ) {
        val count = frameCount.coerceIn(2, 4)
        val frames = ArrayList<Bitmap>(count)
        val captured = AtomicInteger(0)
        val finished = AtomicBoolean(false)

        fun finishNow() {
            if (!finished.compareAndSet(false, true)) return
            executor.execute {
                val snapshot = synchronized(frames) { frames.toList().also { frames.clear() } }
                if (snapshot.isEmpty()) {
                    mainExecutor.execute { onCompleted(null, false, "Night burst capture returned no frames.") }
                    return@execute
                }
                var stacked: Bitmap? = null
                try {
                    val usedMulti = snapshot.size >= 2
                    stacked = if (usedMulti) {
                        stackBitmapsAligned(snapshot, maxShiftPx = 14) ?: snapshot.first()
                    } else {
                        snapshot.first()
                    }
                    outputFile.parentFile?.mkdirs()
                    FileOutputStream(outputFile).use { fos ->
                        stacked.compress(Bitmap.CompressFormat.JPEG, 96, fos)
                    }
                    mainExecutor.execute { onCompleted(outputFile, usedMulti, null) }
                } catch (t: Throwable) {
                    Log.w(TAG, "Burst stack save failed: ${t.message}")
                    mainExecutor.execute { onCompleted(null, false, t.localizedMessage ?: "Burst photo save failed") }
                } finally {
                    for (bmp in snapshot) {
                        if (bmp !== stacked && !bmp.isRecycled) bmp.recycle()
                    }
                    if (stacked != null && !stacked.isRecycled) stacked.recycle()
                }
            }
        }

        fun captureNext() {
            if (finished.get()) return
            imageCapture.takePicture(
                executor,
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        try {
                            val bmp = decodeOrientedProxyBitmap(image, maxEdge)
                            if (bmp != null) {
                                synchronized(frames) { frames.add(bmp) }
                            }
                        } catch (t: Throwable) {
                            Log.d(TAG, "Burst frame decode skipped: ${t.message}")
                        } finally {
                            image.close()
                        }
                        if (captured.incrementAndGet() >= count) {
                            finishNow()
                        } else {
                            captureNext()
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        Log.w(TAG, "Burst frame capture error: ${exception.message}")
                        if (captured.incrementAndGet() >= count || synchronized(frames) { frames.isNotEmpty() }) {
                            finishNow()
                        } else {
                            mainExecutor.execute {
                                if (finished.compareAndSet(false, true)) {
                                    onCompleted(null, false, exception.localizedMessage ?: "Burst capture failed")
                                }
                            }
                        }
                    }
                }
            )
        }

        captureNext()
    }

    private fun decodeOrientedProxyBitmap(image: ImageProxy, maxEdge: Int): Bitmap? {
        val plane = image.planes.firstOrNull() ?: return null
        val buf = plane.buffer
        buf.rewind()
        val bytes = ByteArray(buf.remaining())
        buf.get(bytes)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        var sample = 1
        while (max(rawW, rawH) / sample > maxEdge) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        val rot = image.imageInfo.rotationDegrees
        if (rot == 0) return decoded
        val matrix = Matrix().apply { postRotate(rot.toFloat()) }
        val rotated = runCatching {
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        }.getOrDefault(decoded)
        if (rotated !== decoded && !decoded.isRecycled) decoded.recycle()
        return rotated
    }

    /**
     * Aligns and robustly stacks a burst of same-sized ARGB [Bitmap] frames.
     */
    fun stackBitmapsAligned(frames: List<Bitmap>, maxShiftPx: Int = 14): Bitmap? {
        if (frames.isEmpty()) return null
        val ref = frames.first()
        if (ref.isRecycled || ref.width <= 0 || ref.height <= 0) return null
        if (frames.size == 1) return ref.copy(Bitmap.Config.ARGB_8888, false)

        val w = ref.width
        val h = ref.height
        val validFrames = frames.filter { !it.isRecycled && it.width == w && it.height == h }
        if (validFrames.size < 2) return ref.copy(Bitmap.Config.ARGB_8888, false)

        val pixelArrays = validFrames.map { bmp ->
            IntArray(w * h).also { bmp.getPixels(it, 0, w, 0, 0, w, h) }
        }
        val stacked = stackPixelsAligned(pixelArrays, w, h, maxShiftPx) ?: return null
        return Bitmap.createBitmap(stacked, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Pure JVM-testable aligned robust burst stacker operating on ARGB_8888 [IntArray] frames:
     * - Estimates `(dx, dy)` translation shift per frame via coarse-to-fine SAD over a central luma grid.
     * - Applies outlier-rejected weighted averaging (`deltaThreshold = 38`) so handheld sensor noise
     *   averages out cleanly while moving edges keep the sharp reference frame with zero ghosting.
     */
    internal fun stackPixelsAligned(
        frames: List<IntArray>,
        width: Int,
        height: Int,
        maxShiftPx: Int = 14
    ): IntArray? {
        val total = width * height
        if (frames.isEmpty() || total <= 0) return null
        val ref = frames[0]
        if (ref.size < total) return null
        if (frames.size == 1) return ref.copyOf(total)

        val safeShift = maxShiftPx.coerceIn(0, min(width, height) / 6)
        val offsets = Array(frames.size) { 0 to 0 }
        for (f in 1 until frames.size) {
            if (frames[f].size < total) continue
            offsets[f] = estimateTranslationOffset(ref, frames[f], width, height, safeShift)
        }

        val out = IntArray(total)
        val frameCount = frames.size
        val lumaThreshold = 36f
        val invThresh = 1f / lumaThreshold

        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                val idx = row + x
                val rp = ref[idx]
                val r0 = (rp shr 16) and 0xFF
                val g0 = (rp shr 8) and 0xFF
                val b0 = rp and 0xFF

                var sumR = r0.toFloat()
                var sumG = g0.toFloat()
                var sumB = b0.toFloat()
                var sumW = 1.0f

                for (f in 1 until frameCount) {
                    val framePx = frames[f]
                    if (framePx.size < total) continue
                    val (dx, dy) = offsets[f]
                    val sx = x + dx
                    val sy = y + dy
                    if (sx !in 0 until width || sy !in 0 until height) continue
                    val fp = framePx[sy * width + sx]
                    val rf = (fp shr 16) and 0xFF
                    val gf = (fp shr 8) and 0xFF
                    val bf = fp and 0xFF

                    val diff = (abs(rf - r0) + abs(gf - g0) + abs(bf - b0)) * 0.3333f
                    if (diff < lumaThreshold * 1.4f) {
                        val t = (diff * invThresh).coerceIn(0f, 1.4f)
                        val weight = (1f - (t / 1.4f)).coerceIn(0f, 1f)
                        val w2 = weight * weight
                        sumR += rf * w2
                        sumG += gf * w2
                        sumB += bf * w2
                        sumW += w2
                    }
                }

                val invW = 1f / sumW
                val outR = (sumR * invW + 0.5f).toInt().coerceIn(0, 255)
                val outG = (sumG * invW + 0.5f).toInt().coerceIn(0, 255)
                val outB = (sumB * invW + 0.5f).toInt().coerceIn(0, 255)
                out[idx] = (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB
            }
        }
        return out
    }

    internal fun estimateTranslationOffset(
        ref: IntArray,
        cand: IntArray,
        width: Int,
        height: Int,
        maxShift: Int
    ): Pair<Int, Int> {
        if (maxShift <= 0 || width < 16 || height < 16) return 0 to 0
        val marginX = max(maxShift + 2, width / 5)
        val marginY = max(maxShift + 2, height / 5)
        val xStart = marginX.coerceIn(maxShift, width - maxShift - 1)
        val xEnd = (width - marginX).coerceIn(xStart + 1, width - maxShift)
        val yStart = marginY.coerceIn(maxShift, height - maxShift - 1)
        val yEnd = (height - marginY).coerceIn(yStart + 1, height - maxShift)
        val stride = max(2, min(width, height) / 48)

        fun patchSad(dx: Int, dy: Int): Long {
            var sad = 0L
            var y = yStart
            while (y < yEnd) {
                val rRow = y * width
                val cRow = (y + dy) * width + dx
                var x = xStart
                while (x < xEnd) {
                    val p0 = ref[rRow + x]
                    val p1 = cand[cRow + x]
                    val l0 = (((p0 shr 16) and 0xFF) * 3 + ((p0 shr 8) and 0xFF) * 6 + (p0 and 0xFF))
                    val l1 = (((p1 shr 16) and 0xFF) * 3 + ((p1 shr 8) and 0xFF) * 6 + (p1 and 0xFF))
                    sad += abs(l0 - l1)
                    x += stride
                }
                y += stride
            }
            return sad
        }

        // Coarse search (step 2)
        var bestDx = 0
        var bestDy = 0
        var bestSad = patchSad(0, 0)
        var dy = -maxShift
        while (dy <= maxShift) {
            var dx = -maxShift
            while (dx <= maxShift) {
                val s = patchSad(dx, dy)
                if (s < bestSad) {
                    bestSad = s
                    bestDx = dx
                    bestDy = dy
                }
                dx += 2
            }
            dy += 2
        }

        // Fine search (±1 around coarse optimum)
        val cDx = bestDx
        val cDy = bestDy
        for (fy in (cDy - 1).coerceAtLeast(-maxShift)..(cDy + 1).coerceAtMost(maxShift)) {
            for (fx in (cDx - 1).coerceAtLeast(-maxShift)..(cDx + 1).coerceAtMost(maxShift)) {
                val s = patchSad(fx, fy)
                if (s < bestSad) {
                    bestSad = s
                    bestDx = fx
                    bestDy = fy
                }
            }
        }
        return bestDx to bestDy
    }
}
