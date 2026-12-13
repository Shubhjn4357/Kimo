package com.kimo.core.rendering

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import com.kimo.core.model.EditorClip
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.motion.MotionCurveEvaluator
import com.kimo.core.motion.MotionRecipeEngine
import com.kimo.core.motion.TimelineTransitionLibrary
import com.kimo.core.timeline.TimelineEngine
import java.io.File
import java.io.FileInputStream
import kotlin.math.roundToInt

/**
 * Decodes animated GIF & animated WebP stickers/overlays for export parity inside
 * SubtitleBurnInOverlay (Media3 BitmapOverlay).
 * - GIF uses deterministic Movie.setTime(movieTimeMs) synced to presentationTimeUs.
 * - Animated WebP uses ImageDecoder -> AnimatedImageDrawable on API 28+ (and BitmapFactory fallback on API <28).
 */
@Suppress("DEPRECATION")
class AnimatedOverlayRenderer {

    private sealed class CachedAnimatedEntry {
        class GifMovie(
            val movie: Movie,
            val durationMs: Int,
            val bitmap: Bitmap,
            val canvas: Canvas
        ) : CachedAnimatedEntry()

        class WebpDrawable(
            val drawable: Drawable,
            val width: Int,
            val height: Int,
            val bitmap: Bitmap,
            val canvas: Canvas
        ) : CachedAnimatedEntry()

        class StaticBitmap(
            val bitmap: Bitmap
        ) : CachedAnimatedEntry()
    }

    private val entryCache = mutableMapOf<String, CachedAnimatedEntry?>()
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    fun drawAnimatedClipFrame(
        targetCanvas: Canvas,
        canvasWidth: Float,
        canvasHeight: Float,
        clip: EditorClip,
        asset: MediaAsset,
        presentationTimeUs: Long
    ) {
        val localPath = asset.localPath ?: return
        val cached = entryCache.getOrPut(localPath) {
            loadAnimatedEntry(localPath)
        } ?: return

        val localUs = (presentationTimeUs - clip.timelineStartUs).coerceAtLeast(0L)
        val clipDurUs = TimelineEngine.clipDurationUs(clip).coerceAtLeast(1L)
        val t = MotionCurveEvaluator.evaluateTransformAt(clip, localUs)
        val tr = TimelineTransitionLibrary.evaluateClipTransitions(
            inTransition = clip.inTransition,
            outTransition = clip.outTransition,
            localUs = localUs,
            clipDurationUs = clipDurUs
        )
        val recipe = clip.motionRecipeId?.takeIf { it.isNotBlank() }?.let { rId ->
            MotionRecipeEngine.evaluateRecipeFrame(
                recipeId = rId,
                progress = (localUs.toFloat() / clipDurUs.toFloat()).coerceIn(0f, 1f),
                intensity = clip.motionRecipeIntensity,
                speed = clip.motionRecipeSpeed
            )
        } ?: com.kimo.core.motion.MotionRecipeFrameState.Identity

        val sourceBitmap: Bitmap = when (cached) {
            is CachedAnimatedEntry.GifMovie -> {
                val localMs = (localUs / 1000L).toInt().coerceAtLeast(0)
                val movieTimeMs = localMs % cached.durationMs
                cached.movie.setTime(movieTimeMs)
                cached.canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                cached.movie.draw(cached.canvas, 0f, 0f)
                cached.bitmap
            }
            is CachedAnimatedEntry.WebpDrawable -> {
                cached.canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                cached.drawable.setBounds(0, 0, cached.width, cached.height)
                cached.drawable.draw(cached.canvas)
                cached.bitmap
            }
            is CachedAnimatedEntry.StaticBitmap -> cached.bitmap
        }

        val aspect = (sourceBitmap.width.toFloat() / sourceBitmap.height.coerceAtLeast(1).toFloat())
            .coerceIn(0.4f, 2.6f)
        val maxW = canvasWidth * 0.80f
        val maxH = canvasHeight * 0.62f
        val fitH = maxW / aspect
        val (boxW, boxH) = if (fitH <= maxH) maxW to fitH else (maxH * aspect) to maxH

        val cx = canvasWidth * 0.5f + (t.translateX + tr.translateXFraction + recipe.translateXFraction) * canvasWidth
        val cy = canvasHeight * 0.5f + (t.translateY + tr.translateYFraction + recipe.translateYFraction) * canvasHeight
        val sx = t.scaleX * tr.scaleX * recipe.scaleX * if (t.flipHorizontal) -1f else 1f
        val sy = t.scaleY * tr.scaleY * recipe.scaleY * if (t.flipVertical) -1f else 1f
        val rot = t.rotationDegrees + tr.rotationDegrees + recipe.rotationDegrees
        val alpha = (t.opacity * tr.alpha * recipe.alpha).coerceIn(0f, 1f)

        bitmapPaint.alpha = (alpha * 255f).roundToInt().coerceIn(0, 255)
        targetCanvas.save()
        targetCanvas.translate(cx, cy)
        targetCanvas.rotate(rot)
        targetCanvas.scale(sx, sy)
        val dst = RectF(-boxW * 0.5f, -boxH * 0.5f, boxW * 0.5f, boxH * 0.5f)
        targetCanvas.drawBitmap(
            sourceBitmap,
            Rect(0, 0, sourceBitmap.width, sourceBitmap.height),
            dst,
            bitmapPaint
        )
        targetCanvas.restore()
    }

    fun release() {
        entryCache.values.forEach { entry ->
            when (entry) {
                is CachedAnimatedEntry.GifMovie -> if (!entry.bitmap.isRecycled) entry.bitmap.recycle()
                is CachedAnimatedEntry.WebpDrawable -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        (entry.drawable as? AnimatedImageDrawable)?.stop()
                    }
                    if (!entry.bitmap.isRecycled) entry.bitmap.recycle()
                }
                is CachedAnimatedEntry.StaticBitmap -> if (!entry.bitmap.isRecycled) entry.bitmap.recycle()
                null -> Unit
            }
        }
        entryCache.clear()
    }

    private fun loadAnimatedEntry(path: String): CachedAnimatedEntry? {
        return runCatching {
            val file = File(path)
            if (!file.exists() || file.length() < 32L) return@runCatching null

            val lower = path.lowercase()
            if (lower.endsWith(".webp") || isAnimatedWebpHeader(file)) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(file))
                    val w = drawable.intrinsicWidth.coerceAtLeast(256)
                    val h = drawable.intrinsicHeight.coerceAtLeast(256)
                    if (drawable is AnimatedImageDrawable) {
                        drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                        drawable.start()
                    }
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    return@runCatching CachedAnimatedEntry.WebpDrawable(
                        drawable = drawable,
                        width = w,
                        height = h,
                        bitmap = bmp,
                        canvas = Canvas(bmp)
                    )
                }
                val fallbackBmp = BitmapFactory.decodeFile(file.absolutePath) ?: return@runCatching null
                return@runCatching CachedAnimatedEntry.StaticBitmap(fallbackBmp)
            }

            val movie = FileInputStream(file).use { Movie.decodeStream(it) }
            if (movie != null) {
                val w = movie.width().coerceAtLeast(1)
                val h = movie.height().coerceAtLeast(1)
                val dur = movie.duration().takeIf { it > 0 } ?: 1000
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                return@runCatching CachedAnimatedEntry.GifMovie(
                    movie = movie,
                    durationMs = dur,
                    bitmap = bmp,
                    canvas = Canvas(bmp)
                )
            }

            val fallbackBmp = BitmapFactory.decodeFile(file.absolutePath) ?: return@runCatching null
            CachedAnimatedEntry.StaticBitmap(fallbackBmp)
        }.getOrNull()
    }

    companion object {
        fun isAnimatedGifAsset(asset: MediaAsset?): Boolean = isAnimatedStickerAsset(asset)

        fun isAnimatedStickerAsset(asset: MediaAsset?): Boolean {
            if (asset == null || asset.mediaType != MediaType.IMAGE) return false
            val candidate = (asset.localPath ?: asset.displayName).lowercase()
            if (candidate.endsWith(".gif") || candidate.endsWith(".webp")) return true
            val file = asset.localPath?.let { File(it) }?.takeIf { it.exists() && it.length() >= 32L }
                ?: return false
            return isAnimatedWebpHeader(file) || isGifHeader(file)
        }

        internal fun isGifHeader(file: File): Boolean = runCatching {
            FileInputStream(file).use { fis ->
                val hdr = ByteArray(6)
                if (fis.read(hdr) < 6) return@runCatching false
                val s = String(hdr, Charsets.US_ASCII)
                s == "GIF87a" || s == "GIF89a"
            }
        }.getOrDefault(false)

        internal fun isAnimatedWebpHeader(file: File): Boolean = runCatching {
            FileInputStream(file).use { fis ->
                val hdr = ByteArray(128)
                val n = fis.read(hdr)
                if (n < 21) return@runCatching false
                val riff = String(hdr, 0, 4, Charsets.US_ASCII)
                val webp = String(hdr, 8, 4, Charsets.US_ASCII)
                if (riff != "RIFF" || webp != "WEBP") return@runCatching false
                val chunkText = String(hdr, 12, n - 12, Charsets.US_ASCII)
                chunkText.contains("ANIM") || chunkText.contains("ANMF")
            }
        }.getOrDefault(false)
    }
}
