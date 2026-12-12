package com.kimo.core.rendering

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.RectF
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
 * Decodes animated GIF stickers & overlays frame-accurately by presentationTimeUs
 * for export parity inside SubtitleBurnInOverlay (Media3 BitmapOverlay).
 */
@Suppress("DEPRECATION")
class AnimatedOverlayRenderer {

    private class CachedMovie(
        val movie: Movie,
        val durationMs: Int,
        val bitmap: Bitmap,
        val canvas: Canvas
    )

    private val movieCache = mutableMapOf<String, CachedMovie?>()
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
        val cached = movieCache.getOrPut(localPath) {
            loadMovieForPath(localPath)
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

        val localMs = (localUs / 1000L).toInt().coerceAtLeast(0)
        val movieTimeMs = localMs % cached.durationMs
        cached.movie.setTime(movieTimeMs)
        cached.canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        cached.movie.draw(cached.canvas, 0f, 0f)

        val aspect = (cached.bitmap.width.toFloat() / cached.bitmap.height.coerceAtLeast(1).toFloat())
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
            cached.bitmap,
            Rect(0, 0, cached.bitmap.width, cached.bitmap.height),
            dst,
            bitmapPaint
        )
        targetCanvas.restore()
    }

    fun release() {
        movieCache.values.forEach { entry ->
            entry?.bitmap?.let { if (!it.isRecycled) it.recycle() }
        }
        movieCache.clear()
    }

    private fun loadMovieForPath(path: String): CachedMovie? {
        return runCatching {
            val file = File(path)
            if (!file.exists() || file.length() < 32L) return@runCatching null
            val movie = FileInputStream(file).use { Movie.decodeStream(it) } ?: return@runCatching null
            val w = movie.width().coerceAtLeast(1)
            val h = movie.height().coerceAtLeast(1)
            val dur = movie.duration().takeIf { it > 0 } ?: 1000
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            CachedMovie(
                movie = movie,
                durationMs = dur,
                bitmap = bmp,
                canvas = Canvas(bmp)
            )
        }.getOrNull()
    }

    companion object {
        fun isAnimatedGifAsset(asset: MediaAsset?): Boolean {
            if (asset == null || asset.mediaType != MediaType.IMAGE) return false
            val p = (asset.localPath ?: asset.displayName).lowercase()
            return p.endsWith(".gif")
        }
    }
}
