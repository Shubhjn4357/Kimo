package com.kimo.feature.camera.effects

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.locks.ReentrantLock

/**
 * Zero-stall double-buffered 2-channel `(confidence, continuousDepth)` store bridging async
 * 20–30 FPS ML Kit / MediaPipe [androidx.camera.core.ImageAnalysis] inference to the 60 FPS
 * OpenGL ES render thread (`GL_LUMINANCE_ALPHA`, 2 bytes per pixel):
 * - Byte 0 (`.r` in GLSL): foreground subject confidence in `[0, 255]` (for Green Screen & Studio Stage/Cutout)
 * - Byte 1 (`.a` in GLSL): continuous optical depth in `[0, 255]` (`0` = focal plane, `255` = far background)
 *
 * - Producer writes interleaved `(confidence, depth)` bytes into [writeBuffer] lock-free, then swaps
 *   references under a ~100ns [swapLock].
 * - Consumer (GL HandlerThread) calls [tryConsumeForGl] with [ReentrantLock.tryLock] — if a swap is
 *   mid-flight, GL immediately reuses the previous GPU texture with ZERO frame drops.
 * - Tracks exponentially smoothed subject spotlight center ([spotCenterX], [spotCenterY]) in
 *   OpenGL UV coordinates (bottom-left origin) for face/silhouette-anchored Portrait & Stage Light.
 */
class DoubleBufferedMaskStore(
    initialCapacityBytes: Int = DEFAULT_MASK_BYTES
) {
    private val swapLock = ReentrantLock()

    // Owned exclusively by ML inference writer thread until swap
    private var writeBuffer: ByteBuffer = allocateDirect(initialCapacityBytes)

    // Owned by swapLock; read by GL thread during glTexSubImage2D / glTexImage2D
    private var readyBuffer: ByteBuffer = allocateDirect(initialCapacityBytes)
    private var readyWidth: Int = 0
    private var readyHeight: Int = 0
    private var hasNewFrame: Boolean = false

    // Track last GPU allocation size to choose fast glTexSubImage2D vs glTexImage2D
    private var allocatedWidth: Int = 0
    private var allocatedHeight: Int = 0

    // Smoothed subject spotlight center in GL screen UV (0..1, bottom-left origin)
    @Volatile
    var spotCenterX: Float = 0.5f
        private set

    @Volatile
    var spotCenterY: Float = 0.55f
        private set

    @Volatile
    var hasValidMask: Boolean = false
        private set

    fun obtainWriteBuffer(width: Int, height: Int): ByteBuffer {
        val needed = (width * height * BYTES_PER_PIXEL).coerceAtLeast(BYTES_PER_PIXEL)
        if (writeBuffer.capacity() < needed) {
            writeBuffer = allocateDirect(needed)
        }
        writeBuffer.clear()
        return writeBuffer
    }

    fun commitWrite(
        width: Int,
        height: Int,
        rawSpotX: Float,
        rawSpotY: Float,
        hasCentroid: Boolean = true
    ) {
        if (width <= 0 || height <= 0) return
        val byteCount = width * height * BYTES_PER_PIXEL
        if (writeBuffer.capacity() < byteCount) return
        writeBuffer.limit(byteCount)
        writeBuffer.position(0)

        if (hasCentroid) {
            // Exponential smoothing eliminates Stage Light / Portrait spotlight jitter
            val alpha = 0.22f
            spotCenterX += (rawSpotX.coerceIn(0.08f, 0.92f) - spotCenterX) * alpha
            spotCenterY += (rawSpotY.coerceIn(0.12f, 0.92f) - spotCenterY) * alpha
        }

        swapLock.lock()
        try {
            val prevReady = readyBuffer
            readyBuffer = writeBuffer
            writeBuffer = prevReady
            readyWidth = width
            readyHeight = height
            hasNewFrame = true
            hasValidMask = true
        } finally {
            swapLock.unlock()
        }
    }

    /**
     * Called once per camera frame on the GL HandlerThread before rendering to Preview and VideoCapture.
     * Uses non-blocking [ReentrantLock.tryLock] so the 60 FPS GPU thread never stalls on ML inference.
     */
    fun tryConsumeForGl(
        upload: (buffer: ByteBuffer, width: Int, height: Int, needsRealloc: Boolean) -> Unit
    ): Boolean {
        if (!hasNewFrame) return false
        if (!swapLock.tryLock()) return false
        try {
            if (!hasNewFrame || readyWidth <= 0 || readyHeight <= 0) return false
            val needsRealloc = (readyWidth != allocatedWidth || readyHeight != allocatedHeight)
            readyBuffer.position(0)
            upload(readyBuffer, readyWidth, readyHeight, needsRealloc)
            allocatedWidth = readyWidth
            allocatedHeight = readyHeight
            hasNewFrame = false
            return true
        } finally {
            swapLock.unlock()
        }
    }

    fun reset() {
        swapLock.lock()
        try {
            hasNewFrame = false
            hasValidMask = false
            readyWidth = 0
            readyHeight = 0
            allocatedWidth = 0
            allocatedHeight = 0
        } finally {
            swapLock.unlock()
        }
        spotCenterX = 0.5f
        spotCenterY = 0.55f
    }

    private fun allocateDirect(bytes: Int): ByteBuffer =
        ByteBuffer.allocateDirect(bytes.coerceAtLeast(BYTES_PER_PIXEL)).order(ByteOrder.nativeOrder())

    companion object {
        const val BYTES_PER_PIXEL = 2
        private const val DEFAULT_MASK_BYTES = 256 * 256 * BYTES_PER_PIXEL
    }
}
