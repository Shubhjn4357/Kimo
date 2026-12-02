package com.kimo.core.rendering

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorMatrix as AndroidColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import com.kimo.core.color.ColorGradingEngine
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.EffectSpec
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * Hardware-accelerated preview buffer & GPU effect cache shared by the Studio Editor and Camera.
 *
 * Responsibilities:
 * 1. Maintains an LRU cache of compiled GPU RenderEffects (API 31+) and Compose ColorFilters so
 *    60/120fps playback, transition animation, and slider scrubbing perform zero per-frame allocations.
 * 2. Maintains an LRU decoded ImageBitmap frame pool for live video/image preview cards in Motion,
 *    Filters, Color Grading, Transitions, and Layer strips — guaranteeing Coil never receives a raw
 *    `.mp4` file that fails to decode.
 * 3. Provides fast off-thread downscaling for live camera viewfinder tiles.
 */
data class CachedVisualLook(
    val composeColorFilter: ColorFilter? = null,
    val renderEffect: RenderEffect? = null,
    val nativeRenderEffect: AndroidRenderEffect? = null,
    val blurDp: Float = 0f,
    val vignetteAlpha: Float = 0f,
    val fallbackOverlayColor: Color? = null
)

object HardwarePreviewBuffer {

    private const val MAX_LOOK_CACHE_ENTRIES = 64
    private const val MAX_COLOR_FILTER_CACHE_ENTRIES = 96
    private const val MAX_FRAME_CACHE_ENTRIES = 28

    private val visualLookCache = object : LruCache<String, CachedVisualLook>(MAX_LOOK_CACHE_ENTRIES) {}
    private val gradeColorFilterCache = object : LruCache<Int, ColorFilter>(MAX_COLOR_FILTER_CACHE_ENTRIES) {}
    private val frameBitmapCache = object : LruCache<String, ImageBitmap>(MAX_FRAME_CACHE_ENTRIES) {}

    fun getOrBuildColorFilter(gradeSpec: ColorGradeSpec): ColorFilter {
        val key = gradeSpec.hashCode()
        gradeColorFilterCache.get(key)?.let { return it }
        val built = ColorFilter.colorMatrix(ColorMatrix(ColorGradingEngine.computeColorMatrixArray(gradeSpec)))
        gradeColorFilterCache.put(key, built)
        return built
    }

    fun getOrBuildCameraNativeRenderEffect(
        gradeSpec: ColorGradeSpec?,
        blurRadiusPx: Float
    ): AndroidRenderEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        if (gradeSpec == null && blurRadiusPx <= 0.15f) return null
        val quantizedBlur = (blurRadiusPx * 4f).roundToInt()
        val key = "cam|${gradeSpec?.hashCode() ?: 0}|$quantizedBlur"
        visualLookCache.get(key)?.nativeRenderEffect?.let { return it }

        val colorEffect = if (gradeSpec != null) {
            val matrix = ColorGradingEngine.computeColorMatrixArray(gradeSpec)
            AndroidRenderEffect.createColorFilterEffect(ColorMatrixColorFilter(matrix))
        } else {
            null
        }
        val finalNative = when {
            blurRadiusPx > 0.25f && colorEffect != null -> {
                val r = blurRadiusPx.coerceIn(0.5f, 24f)
                AndroidRenderEffect.createBlurEffect(r, r, colorEffect, Shader.TileMode.CLAMP)
            }
            blurRadiusPx > 0.25f -> {
                val r = blurRadiusPx.coerceIn(0.5f, 24f)
                AndroidRenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP)
            }
            else -> colorEffect
        }
        if (finalNative != null) {
            visualLookCache.put(
                key,
                CachedVisualLook(
                    renderEffect = finalNative.asComposeRenderEffect(),
                    nativeRenderEffect = finalNative,
                    blurDp = blurRadiusPx / 2.5f
                )
            )
        }
        return finalNative
    }

    fun getOrBuildVisualLook(
        effects: List<EffectSpec>,
        colorGrade: ColorGradeSpec? = null,
        extraBlurRadius: Float = 0f
    ): CachedVisualLook {
        val enabled = effects.filter { it.enabled }
        val hasGrade = colorGrade?.enabled == true
        val quantizedExtraBlur = (extraBlurRadius.coerceIn(0f, 14f) * 4f).roundToInt()
        if (enabled.isEmpty() && !hasGrade && quantizedExtraBlur == 0) {
            return CachedVisualLook()
        }

        val cacheKey = buildString {
            append(enabled.hashCode())
            append('|')
            append(if (hasGrade) colorGrade.hashCode() else 0)
            append('|')
            append(quantizedExtraBlur)
        }
        visualLookCache.get(cacheKey)?.let { return it }

        val combined = AndroidColorMatrix()
        var hasColorMatrix = false
        var totalBlurDp = (quantizedExtraBlur / 4f).coerceIn(0f, 14f)
        val vignetteAlpha = if (hasGrade) colorGrade.vignette.coerceIn(0f, 1f) else 0f
        var fallbackTint: Color? = null

        enabled.forEach { spec ->
            val intensity = spec.intensity.coerceIn(0.05f, 1f)
            when (spec.effectType) {
                "mono_noir" -> {
                    val sat = AndroidColorMatrix().apply { setSaturation((1f - intensity).coerceIn(0f, 1f)) }
                    val c = 1f + 0.18f * intensity
                    val o = -14f * intensity
                    val contrast = AndroidColorMatrix(
                        floatArrayOf(
                            c, 0f, 0f, 0f, o,
                            0f, c, 0f, 0f, o,
                            0f, 0f, c, 0f, o,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    combined.postConcat(sat)
                    combined.postConcat(contrast)
                    hasColorMatrix = true
                    fallbackTint = Color(0xFF1E222A).copy(alpha = 0.28f * intensity)
                }
                "vivid_pop" -> {
                    val sat = AndroidColorMatrix().apply { setSaturation(1f + 0.75f * intensity) }
                    val c = 1f + 0.12f * intensity
                    val o = -10f * intensity
                    val contrast = AndroidColorMatrix(
                        floatArrayOf(
                            c, 0f, 0f, 0f, o,
                            0f, c, 0f, 0f, o,
                            0f, 0f, c, 0f, o,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    combined.postConcat(sat)
                    combined.postConcat(contrast)
                    hasColorMatrix = true
                    fallbackTint = Color(0xFFE040FB).copy(alpha = 0.10f * intensity)
                }
                "cinema_contrast" -> {
                    val c = 1f + 0.30f * intensity
                    val o = -22f * intensity
                    val mat = AndroidColorMatrix(
                        floatArrayOf(
                            c, 0f, 0f, 0f, o,
                            0f, c, 0f, 0f, o,
                            0f, 0f, c * 1.04f, 0f, o,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    combined.postConcat(mat)
                    hasColorMatrix = true
                    fallbackTint = Color(0xFF1A237E).copy(alpha = 0.15f * intensity)
                }
                "warm_bloom" -> {
                    val mat = AndroidColorMatrix(
                        floatArrayOf(
                            1f + 0.20f * intensity, 0f, 0f, 0f, 16f * intensity,
                            0f, 1f + 0.06f * intensity, 0f, 0f, 6f * intensity,
                            0f, 0f, 1f - 0.16f * intensity, 0f, -12f * intensity,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    combined.postConcat(mat)
                    hasColorMatrix = true
                    fallbackTint = Color(0xFFFFA726).copy(alpha = 0.16f * intensity)
                }
                "cool_studio" -> {
                    val mat = AndroidColorMatrix(
                        floatArrayOf(
                            1f - 0.16f * intensity, 0f, 0f, 0f, -10f * intensity,
                            0f, 1f + 0.05f * intensity, 0f, 0f, 5f * intensity,
                            0f, 0f, 1f + 0.24f * intensity, 0f, 18f * intensity,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    combined.postConcat(mat)
                    hasColorMatrix = true
                    fallbackTint = Color(0xFF42A5F5).copy(alpha = 0.18f * intensity)
                }
                "soft_blur" -> {
                    totalBlurDp = (totalBlurDp + (1.5f + 5.5f * intensity)).coerceAtMost(14f)
                }
            }
        }

        if (hasGrade) {
            val gradeArray = ColorGradingEngine.computeColorMatrixArray(colorGrade)
            combined.postConcat(AndroidColorMatrix(gradeArray))
            hasColorMatrix = true
        }

        val composeFilter = if (hasColorMatrix) {
            ColorFilter.colorMatrix(ColorMatrix(combined.array.copyOf()))
        } else {
            null
        }

        var nativeEffect: AndroidRenderEffect? = null
        val composeRenderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (hasColorMatrix) {
                nativeEffect = AndroidRenderEffect.createColorFilterEffect(
                    ColorMatrixColorFilter(combined)
                )
            }
            if (totalBlurDp > 0.2f) {
                val radiusPx = (totalBlurDp * 2.5f).coerceIn(1f, 28f)
                nativeEffect = if (nativeEffect != null) {
                    AndroidRenderEffect.createBlurEffect(radiusPx, radiusPx, nativeEffect, Shader.TileMode.CLAMP)
                } else {
                    AndroidRenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP)
                }
            }
            nativeEffect?.asComposeRenderEffect()
        } else {
            null
        }

        val built = CachedVisualLook(
            composeColorFilter = composeFilter,
            renderEffect = composeRenderEffect,
            nativeRenderEffect = nativeEffect,
            blurDp = totalBlurDp,
            vignetteAlpha = vignetteAlpha,
            fallbackOverlayColor = fallbackTint
        )
        visualLookCache.put(cacheKey, built)
        return built
    }

    /**
     * Extracts & caches a crisp downscaled frame from a video or image asset at the given source time.
     * Uses MediaMetadataRetriever.getScaledFrameAtTime on API 27+ for fast hardware-backed decode.
     */
    suspend fun decodePreviewFrame(
        context: Context,
        asset: MediaAsset,
        sourceTimeUs: Long,
        fallbackThumbPath: String? = null,
        targetWidthPx: Int = 220
    ): ImageBitmap? {
        // Bucket video frame time to 500ms increments so scrubbing hits cache smoothly without thrashing
        val timeBucketUs = if (asset.mediaType == MediaType.VIDEO) {
            (sourceTimeUs.coerceAtLeast(0L) / 500_000L) * 500_000L
        } else {
            0L
        }
        val key = "${asset.id}|$timeBucketUs|$targetWidthPx"
        frameBitmapCache.get(key)?.let { return it }

        val decoded: ImageBitmap? = withContext(Dispatchers.IO) {
            if (asset.mediaType == MediaType.IMAGE) {
                decodeDownsampledImage(context, asset, targetWidthPx)
            } else if (asset.mediaType == MediaType.VIDEO) {
                decodeVideoFrame(context, asset, timeBucketUs, targetWidthPx)
                    ?: fallbackThumbPath?.let { decodeFileDownsampled(File(it), targetWidthPx) }
            } else {
                null
            }
        }
        if (decoded != null) {
            frameBitmapCache.put(key, decoded)
        }
        return decoded
    }

    fun downsampleCameraBitmap(raw: Bitmap, targetWidthPx: Int = 160): ImageBitmap? {
        if (raw.isRecycled || raw.width <= 0 || raw.height <= 0) return null
        return runCatching {
            val targetH = ((raw.height.toFloat() / raw.width.toFloat()) * targetWidthPx)
                .roundToInt()
                .coerceIn(96, 220)
            val scaled = Bitmap.createScaledBitmap(raw, targetWidthPx, targetH, true)
            if (scaled !== raw) raw.recycle()
            scaled.asImageBitmap()
        }.getOrNull()
    }

    private fun decodeVideoFrame(
        context: Context,
        asset: MediaAsset,
        timeUs: Long,
        targetWidthPx: Int
    ): ImageBitmap? {
        val retriever = MediaMetadataRetriever()
        return runCatching {
            val localFile = asset.localPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
            if (localFile != null) {
                retriever.setDataSource(localFile.absolutePath)
            } else {
                retriever.setDataSource(context, Uri.parse(asset.uri))
            }
            val rawBmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    targetWidthPx,
                    targetWidthPx
                ) ?: retriever.getScaledFrameAtTime(
                    0L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    targetWidthPx,
                    targetWidthPx
                )
            } else {
                retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(0L)
            }
            rawBmp?.let { bmp ->
                val out = if (bmp.width > targetWidthPx * 1.4f) {
                    val h = ((bmp.height.toFloat() / bmp.width.coerceAtLeast(1)) * targetWidthPx)
                        .roundToInt()
                        .coerceAtLeast(64)
                    val s = Bitmap.createScaledBitmap(bmp, targetWidthPx, h, true)
                    if (s !== bmp) bmp.recycle()
                    s
                } else {
                    bmp
                }
                out.asImageBitmap()
            }
        }.getOrNull().also {
            runCatching { retriever.release() }
        }
    }

    private fun decodeDownsampledImage(
        context: Context,
        asset: MediaAsset,
        targetWidthPx: Int
    ): ImageBitmap? {
        val localFile = asset.localPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
        if (localFile != null) {
            return decodeFileDownsampled(localFile, targetWidthPx)
        }
        return runCatching {
            val uri = Uri.parse(asset.uri)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, targetWidthPx)
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)?.asImageBitmap()
            }
        }.getOrNull()
    }

    private fun decodeFileDownsampled(file: File, targetWidthPx: Int): ImageBitmap? {
        if (!file.exists() || file.length() <= 0L) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, targetWidthPx)
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeFile(file.absolutePath, opts)?.asImageBitmap()
        }.getOrNull()
    }

    private fun computeInSampleSize(width: Int, height: Int, reqWidth: Int): Int {
        var inSampleSize = 1
        if (width > reqWidth && reqWidth > 0) {
            var halfW = width / 2
            while (halfW / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    fun clearFrameCache() {
        frameBitmapCache.evictAll()
    }
}

/**
 * Remembers a live hardware-decoded preview ImageBitmap for the active editor clip at the current
 * playhead, updating smoothly when switching clips or scrubbing, with instant thumbnail fallback.
 */
@Composable
fun rememberStudioLivePreviewBitmap(
    asset: MediaAsset?,
    sourceTimeUs: Long,
    fallbackThumbPath: String?
): ImageBitmap? {
    val context = LocalContext.current
    val timeBucketUs = if (asset?.mediaType == MediaType.VIDEO) {
        (sourceTimeUs.coerceAtLeast(0L) / 500_000L) * 500_000L
    } else {
        0L
    }
    var bitmap by remember(asset?.id) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(asset?.id, asset?.localPath, asset?.uri, timeBucketUs, fallbackThumbPath) {
        if (asset == null || asset.mediaType == MediaType.AUDIO) {
            bitmap = null
            return@LaunchedEffect
        }
        val decoded = HardwarePreviewBuffer.decodePreviewFrame(
            context = context,
            asset = asset,
            sourceTimeUs = timeBucketUs,
            fallbackThumbPath = fallbackThumbPath,
            targetWidthPx = 220
        )
        if (decoded != null) {
            bitmap = decoded
        }
    }
    return bitmap
}
