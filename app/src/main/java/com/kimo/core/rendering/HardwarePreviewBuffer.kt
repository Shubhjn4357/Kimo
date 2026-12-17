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
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import com.kimo.core.color.ColorGradingEngine
import com.kimo.core.model.ClipCutoutSpec
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.CutoutMode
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

data class RestylePresetSpec(
    val id: String,
    val name: String,
    val badge: String,
    val accentHex: Long,
    val secondaryHex: Long,
    val description: String
)

object RestylePresetCatalog {
    val presets: List<RestylePresetSpec> = listOf(
        RestylePresetSpec(
            id = "cyber_anime",
            name = "Cyber Anime",
            badge = "Neon",
            accentHex = 0xFF00E5FFL,
            secondaryHex = 0xFFFF2E93L,
            description = "Electric cel contrast with neon cyan highlights"
        ),
        RestylePresetSpec(
            id = "clay_3d",
            name = "Clay 3D",
            badge = "Matte",
            accentHex = 0xFFFFB74DL,
            secondaryHex = 0xFFF48FB1L,
            description = "Soft tactile pastel warmth and smooth skin roll-off"
        ),
        RestylePresetSpec(
            id = "ink_noir",
            name = "Ink Noir",
            badge = "B&W",
            accentHex = 0xFFE5E7EBL,
            secondaryHex = 0xFF1F2937L,
            description = "High-contrast graphic ink shadows and silver highlights"
        ),
        RestylePresetSpec(
            id = "vhs_dream",
            name = "VHS Dream",
            badge = "Retro",
            accentHex = 0xFFC084FCL,
            secondaryHex = 0xFF38BDF8L,
            description = "Analog tape softness with magenta/violet bloom"
        ),
        RestylePresetSpec(
            id = "oil_sketch",
            name = "Oil Sketch",
            badge = "Art",
            accentHex = 0xFFF59E0BL,
            secondaryHex = 0xFF78350FL,
            description = "Rich ochre canvas warmth with sculpted midtone contrast"
        ),
        RestylePresetSpec(
            id = "watercolor",
            name = "Watercolor",
            badge = "Wash",
            accentHex = 0xFF60A5FAL,
            secondaryHex = 0xFF6EE7B7L,
            description = "Airy pigment diffusion and soft atmospheric bloom"
        ),
        RestylePresetSpec(
            id = "holo_chrome",
            name = "Holo Chrome",
            badge = "Prism",
            accentHex = 0xFF67E8F9L,
            secondaryHex = 0xFFA78BFAL,
            description = "Metallic cool-cobalt sheen with crisp specular punch"
        ),
        RestylePresetSpec(
            id = "poster_pop",
            name = "Poster Pop",
            badge = "Bold",
            accentHex = 0xFFFB7185L,
            secondaryHex = 0xFFFACC15L,
            description = "Vibrant editorial print saturation and punchy contrast"
        )
    )

    fun findById(id: String?): RestylePresetSpec? = id?.let { target -> presets.firstOrNull { it.id == target } }
}

object HardwarePreviewBuffer {

    private const val MAX_LOOK_CACHE_ENTRIES = 64
    private const val MAX_COLOR_FILTER_CACHE_ENTRIES = 96
    private const val MAX_FRAME_CACHE_ENTRIES = 28

    private val visualLookCache = object : LruCache<String, CachedVisualLook>(MAX_LOOK_CACHE_ENTRIES) {}
    private val gradeColorFilterCache = object : LruCache<Int, ColorFilter>(MAX_COLOR_FILTER_CACHE_ENTRIES) {}
    private val frameBitmapCache = object : LruCache<String, ImageBitmap>(MAX_FRAME_CACHE_ENTRIES) {}

    /** Global lock serializing hardware MediaMetadataRetriever instances across import, thumbnails, and preview. */
    val sharedRetrieverLock = Any()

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
        extraBlurRadius: Float = 0f,
        restylePresetId: String? = null,
        restyleIntensity: Float = 0.85f,
        cutout: ClipCutoutSpec? = null
    ): CachedVisualLook {
        val enabled = effects.filter { it.enabled }
        val hasGrade = colorGrade?.enabled == true
        val hasRestyle = !restylePresetId.isNullOrBlank()
        val hasCutout = cutout?.enabled == true && cutout.mode != CutoutMode.NONE
        val quantizedExtraBlur = (extraBlurRadius.coerceIn(0f, 14f) * 4f).roundToInt()
        val quantizedRestyle = if (hasRestyle) (restyleIntensity.coerceIn(0.05f, 1f) * 20f).roundToInt() else 0
        if (enabled.isEmpty() && !hasGrade && !hasRestyle && !hasCutout && quantizedExtraBlur == 0) {
            return CachedVisualLook()
        }

        val cacheKey = buildString {
            append(enabled.hashCode())
            append('|')
            append(if (hasGrade) colorGrade.hashCode() else 0)
            append('|')
            append(quantizedExtraBlur)
            append('|')
            append(restylePresetId.orEmpty())
            append('|')
            append(quantizedRestyle)
            append('|')
            append(if (hasCutout) cutout.hashCode() else 0)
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
                "golden_hour" -> {
                    val mat = AndroidColorMatrix(
                        floatArrayOf(
                            1f + 0.18f * intensity, 0f, 0f, 0f, 12f * intensity,
                            0f, 1f + 0.08f * intensity, 0f, 0f, 5f * intensity,
                            0f, 0f, (1f - 0.18f * intensity).coerceAtLeast(0.55f), 0f, -12f * intensity,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    combined.postConcat(mat)
                    hasColorMatrix = true
                    fallbackTint = Color(0xFFFFB74D).copy(alpha = 0.14f * intensity)
                }
                "teal_orange" -> {
                    val c = 1f + 0.18f * intensity
                    val mat = AndroidColorMatrix(
                        floatArrayOf(
                            (1f + 0.14f * intensity) * c, 0f, 0f, 0f, -6f * intensity,
                            0f, (1f + 0.03f * intensity) * c, 0f, 0f, -4f * intensity,
                            0f, 0f, (1f + 0.16f * intensity) * c, 0f, 6f * intensity,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    combined.postConcat(mat)
                    hasColorMatrix = true
                    fallbackTint = Color(0xFF00ACC1).copy(alpha = 0.14f * intensity)
                }
                "clean_studio" -> {
                    val c = 1f + 0.10f * intensity
                    val o = 10f * intensity
                    val mat = AndroidColorMatrix(
                        floatArrayOf(
                            c, 0f, 0f, 0f, o,
                            0f, c, 0f, 0f, o,
                            0f, 0f, c, 0f, o,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    combined.postConcat(mat)
                    hasColorMatrix = true
                }
                "ken_burns_auto" -> {
                    val c = 1f + 0.08f * intensity
                    val o = -4f * intensity
                    val mat = AndroidColorMatrix(
                        floatArrayOf(
                            c, 0f, 0f, 0f, o,
                            0f, c, 0f, 0f, o,
                            0f, 0f, c, 0f, o,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    combined.postConcat(mat)
                    hasColorMatrix = true
                }
                "film_halation" -> {
                    val mat = AndroidColorMatrix(
                        floatArrayOf(
                            1f + 0.14f * intensity, 0f, 0f, 0f, 12f * intensity,
                            0f, 1f + 0.04f * intensity, 0f, 0f, 6f * intensity,
                            0f, 0f, (1f - 0.10f * intensity).coerceAtLeast(0.7f), 0f, 2f * intensity,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    combined.postConcat(mat)
                    hasColorMatrix = true
                    fallbackTint = Color(0xFFFF8A65).copy(alpha = 0.14f * intensity)
                }
                "film_grain_35mm" -> {
                    val sat = AndroidColorMatrix().apply { setSaturation((1f - 0.12f * intensity).coerceAtLeast(0.6f)) }
                    val c = 1f + 0.10f * intensity
                    val lift = 10f * intensity
                    val mat = AndroidColorMatrix(
                        floatArrayOf(
                            c, 0f, 0f, 0f, lift,
                            0f, c, 0f, 0f, lift,
                            0f, 0f, c, 0f, lift,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    combined.postConcat(sat)
                    combined.postConcat(mat)
                    hasColorMatrix = true
                }
                "cinema_vignette" -> {
                    val c = 1f + 0.14f * intensity
                    val o = -12f * intensity
                    val mat = AndroidColorMatrix(
                        floatArrayOf(
                            c, 0f, 0f, 0f, o,
                            0f, c, 0f, 0f, o,
                            0f, 0f, c, 0f, o,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    combined.postConcat(mat)
                    hasColorMatrix = true
                    fallbackTint = Color(0xFF0A0D14).copy(alpha = 0.14f * intensity)
                }
                "split_tone" -> {
                    val mat = AndroidColorMatrix(
                        floatArrayOf(
                            1f + 0.12f * intensity, 0f, 0f, 0f, -6f * intensity,
                            0f, 1f + 0.04f * intensity, 0f, 0f, 2f * intensity,
                            0f, 0f, 1f + 0.10f * intensity, 0f, 10f * intensity,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    combined.postConcat(mat)
                    hasColorMatrix = true
                    fallbackTint = Color(0xFF0097A7).copy(alpha = 0.12f * intensity)
                }
                "cine_mist" -> {
                    val c = (1f - 0.10f * intensity).coerceAtLeast(0.75f)
                    val lift = 14f * intensity
                    val mat = AndroidColorMatrix(
                        floatArrayOf(
                            c * (1f + 0.04f * intensity), 0f, 0f, 0f, lift,
                            0f, c * (1f + 0.02f * intensity), 0f, 0f, lift,
                            0f, 0f, c, 0f, lift,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    combined.postConcat(mat)
                    totalBlurDp = (totalBlurDp + (0.6f * intensity)).coerceAtMost(14f)
                    hasColorMatrix = true
                    fallbackTint = Color(0xFFFFE0B2).copy(alpha = 0.10f * intensity)
                }
                "skin_retouch" -> {
                    val mat = AndroidColorMatrix(
                        floatArrayOf(
                            1f + 0.04f * intensity, 0f, 0f, 0f, 5f * intensity,
                            0f, 1f + 0.02f * intensity, 0f, 0f, 4f * intensity,
                            0f, 0f, 1f, 0f, 2f * intensity,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    combined.postConcat(mat)
                    totalBlurDp = (totalBlurDp + (0.45f * intensity)).coerceAtMost(14f)
                    hasColorMatrix = true
                }
            }
        }

        if (hasGrade) {
            val gradeArray = ColorGradingEngine.computeColorMatrixArray(colorGrade)
            combined.postConcat(AndroidColorMatrix(gradeArray))
            hasColorMatrix = true
        }

        if (hasRestyle) {
            val ri = restyleIntensity.coerceIn(0.05f, 1f)
            when (restylePresetId) {
                "cyber_anime" -> {
                    val sat = AndroidColorMatrix().apply { setSaturation(1f + 0.85f * ri) }
                    val c = 1f + 0.34f * ri
                    val o = -24f * ri
                    val mat = AndroidColorMatrix(
                        floatArrayOf(
                            c * 0.94f, 0f, 0.08f * ri, 0f, o,
                            0f, c * 1.04f, 0.06f * ri, 0f, o,
                            0.06f * ri, 0.08f * ri, c * 1.18f, 0f, o + 12f * ri,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    combined.postConcat(sat)
                    combined.postConcat(mat)
                    hasColorMatrix = true
                    fallbackTint = Color(0xFF00E5FF).copy(alpha = 0.14f * ri)
                }
                "clay_3d" -> {
                    val sat = AndroidColorMatrix().apply { setSaturation(1f - 0.14f * ri) }
                    val mat = AndroidColorMatrix(
                        floatArrayOf(
                            1f + 0.12f * ri, 0.04f * ri, 0f, 0f, 14f * ri,
                            0.02f * ri, 1f + 0.06f * ri, 0f, 0f, 10f * ri,
                            0f, 0.02f * ri, 1f - 0.06f * ri, 0f, 6f * ri,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    combined.postConcat(sat)
                    combined.postConcat(mat)
                    hasColorMatrix = true
                    totalBlurDp = (totalBlurDp + 0.65f * ri).coerceAtMost(14f)
                    fallbackTint = Color(0xFFFFB74D).copy(alpha = 0.12f * ri)
                }
                "ink_noir" -> {
                    val sat = AndroidColorMatrix().apply { setSaturation((1f - ri).coerceIn(0f, 1f)) }
                    val c = 1f + 0.62f * ri
                    val o = -48f * ri
                    val mat = AndroidColorMatrix(
                        floatArrayOf(
                            c, 0f, 0f, 0f, o,
                            0f, c, 0f, 0f, o,
                            0f, 0f, c, 0f, o,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    combined.postConcat(sat)
                    combined.postConcat(mat)
                    hasColorMatrix = true
                    fallbackTint = Color(0xFF111827).copy(alpha = 0.24f * ri)
                }
                "vhs_dream" -> {
                    val sat = AndroidColorMatrix().apply { setSaturation(1f + 0.22f * ri) }
                    val mat = AndroidColorMatrix(
                        floatArrayOf(
                            1f + 0.16f * ri, 0f, 0.10f * ri, 0f, 8f * ri,
                            0f, 1f - 0.06f * ri, 0f, 0f, 4f * ri,
                            0.12f * ri, 0f, 1f + 0.18f * ri, 0f, 12f * ri,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    combined.postConcat(sat)
                    combined.postConcat(mat)
                    hasColorMatrix = true
                    totalBlurDp = (totalBlurDp + 1.15f * ri).coerceAtMost(14f)
                    fallbackTint = Color(0xFFC084FC).copy(alpha = 0.16f * ri)
                }
                "oil_sketch" -> {
                    val sat = AndroidColorMatrix().apply { setSaturation(1f + 0.42f * ri) }
                    val c = 1f + 0.28f * ri
                    val o = -18f * ri
                    val mat = AndroidColorMatrix(
                        floatArrayOf(
                            c * 1.12f, 0.05f * ri, 0f, 0f, o + 12f * ri,
                            0.02f * ri, c * 1.04f, 0f, 0f, o + 6f * ri,
                            0f, 0f, c * 0.88f, 0f, o - 6f * ri,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    combined.postConcat(sat)
                    combined.postConcat(mat)
                    hasColorMatrix = true
                    fallbackTint = Color(0xFFF59E0B).copy(alpha = 0.14f * ri)
                }
                "watercolor" -> {
                    val sat = AndroidColorMatrix().apply { setSaturation(1f + 0.30f * ri) }
                    val mat = AndroidColorMatrix(
                        floatArrayOf(
                            0.96f, 0f, 0f, 0f, 18f * ri,
                            0f, 1.02f, 0f, 0f, 20f * ri,
                            0f, 0f, 1.08f, 0f, 24f * ri,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    combined.postConcat(sat)
                    combined.postConcat(mat)
                    hasColorMatrix = true
                    totalBlurDp = (totalBlurDp + 1.45f * ri).coerceAtMost(14f)
                    fallbackTint = Color(0xFF60A5FA).copy(alpha = 0.14f * ri)
                }
                "holo_chrome" -> {
                    val sat = AndroidColorMatrix().apply { setSaturation((1f - 0.35f * ri).coerceAtLeast(0.15f)) }
                    val c = 1f + 0.32f * ri
                    val mat = AndroidColorMatrix(
                        floatArrayOf(
                            c * 0.92f, 0.06f * ri, 0.08f * ri, 0f, -12f * ri,
                            0.04f * ri, c * 1.05f, 0.08f * ri, 0f, -6f * ri,
                            0.08f * ri, 0.06f * ri, c * 1.22f, 0f, 10f * ri,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    combined.postConcat(sat)
                    combined.postConcat(mat)
                    hasColorMatrix = true
                    fallbackTint = Color(0xFF67E8F9).copy(alpha = 0.14f * ri)
                }
                "poster_pop" -> {
                    val sat = AndroidColorMatrix().apply { setSaturation(1f + 0.95f * ri) }
                    val c = 1f + 0.44f * ri
                    val o = -34f * ri
                    val mat = AndroidColorMatrix(
                        floatArrayOf(
                            c, 0f, 0f, 0f, o,
                            0f, c, 0f, 0f, o,
                            0f, 0f, c, 0f, o,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    combined.postConcat(sat)
                    combined.postConcat(mat)
                    hasColorMatrix = true
                    fallbackTint = Color(0xFFFB7185).copy(alpha = 0.12f * ri)
                }
            }
        }

        if (hasCutout) {
            val sens = cutout.sensitivity.coerceIn(0.1f, 1f)
            val mat: AndroidColorMatrix? = when (cutout.mode) {
                CutoutMode.AUTO_SUBJECT, CutoutMode.MANUAL_BRUSH, CutoutMode.NONE -> null
                CutoutMode.CHROMA_GREEN -> AndroidColorMatrix(
                    floatArrayOf(
                        1f + 0.14f * sens, 0f, 0f, 0f, 4f * sens,
                        0f, 1f - 0.34f * sens, 0f, 0f, -8f * sens,
                        0f, 0f, 1f + 0.12f * sens, 0f, 4f * sens,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                CutoutMode.CHROMA_BLUE -> AndroidColorMatrix(
                    floatArrayOf(
                        1f + 0.14f * sens, 0f, 0f, 0f, 4f * sens,
                        0f, 1f + 0.10f * sens, 0f, 0f, 2f * sens,
                        0f, 0f, 1f - 0.36f * sens, 0f, -8f * sens,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                CutoutMode.LUMA_DARK -> AndroidColorMatrix(
                    floatArrayOf(
                        1f + 0.28f * sens, 0f, 0f, 0f, -26f * sens,
                        0f, 1f + 0.28f * sens, 0f, 0f, -26f * sens,
                        0f, 0f, 1f + 0.28f * sens, 0f, -26f * sens,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            if (mat != null) {
                combined.postConcat(mat)
                hasColorMatrix = true
            }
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
        frameBitmapCache.get(key)?.let { cached ->
            val recycled = runCatching { cached.asAndroidBitmap().isRecycled }.getOrDefault(false)
            if (!recycled) return cached
            frameBitmapCache.remove(key)
        }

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
            val softRaw = raw.ensureSoftwareArgb8888()
            val targetH = ((softRaw.height.toFloat() / softRaw.width.toFloat()) * targetWidthPx)
                .roundToInt()
                .coerceIn(96, 220)
            val scaled = Bitmap.createScaledBitmap(softRaw, targetWidthPx, targetH, true)
            if (scaled !== softRaw && !softRaw.isRecycled) softRaw.recycle()
            if (softRaw !== raw && !raw.isRecycled) raw.recycle()
            scaled.ensureSoftwareArgb8888().asImageBitmap()
        }.getOrNull()
    }

    private fun decodeVideoFrame(
        context: Context,
        asset: MediaAsset,
        timeUs: Long,
        targetWidthPx: Int
    ): ImageBitmap? = synchronized(sharedRetrieverLock) {
        val retriever = MediaMetadataRetriever()
        return try {
            val proxyFile = asset.proxyPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
            val localFile = proxyFile ?: asset.localPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
            val sourceReady = if (localFile != null) {
                runCatching {
                    retriever.setDataSource(localFile.absolutePath)
                    true
                }.getOrDefault(false)
            } else {
                val uri = asset.uri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                if (uri == null) {
                    false
                } else {
                    val direct = runCatching {
                        retriever.setDataSource(context, uri)
                        true
                    }.getOrDefault(false)
                    direct || runCatching {
                        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                            retriever.setDataSource(pfd.fileDescriptor)
                            true
                        } ?: false
                    }.getOrDefault(false)
                }
            }
            if (!sourceReady) return null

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
            rawBmp?.let { raw ->
                val bmp = raw.ensureSoftwareArgb8888()
                if (bmp !== raw && !raw.isRecycled) raw.recycle()
                val out = if (bmp.width > targetWidthPx * 1.4f) {
                    val h = ((bmp.height.toFloat() / bmp.width.coerceAtLeast(1)) * targetWidthPx)
                        .roundToInt()
                        .coerceAtLeast(64)
                    val s = Bitmap.createScaledBitmap(bmp, targetWidthPx, h, true)
                    if (s !== bmp && !bmp.isRecycled) bmp.recycle()
                    s
                } else {
                    bmp
                }
                out.ensureSoftwareArgb8888().asImageBitmap()
            }
        } catch (_: Throwable) {
            null
        } finally {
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
            val uri = asset.uri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                ?: return@runCatching null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, targetWidthPx)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)?.ensureSoftwareArgb8888()?.asImageBitmap()
            }
        }.getOrNull()
    }

    private fun decodeFileDownsampled(file: File, targetWidthPx: Int): ImageBitmap? {
        if (!file.exists() || file.length() <= 0L) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, targetWidthPx)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)?.ensureSoftwareArgb8888()?.asImageBitmap()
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

private fun Bitmap.ensureSoftwareArgb8888(): Bitmap {
    val isHardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && config == Bitmap.Config.HARDWARE
    if (!isHardware) return this
    return runCatching { copy(Bitmap.Config.ARGB_8888, false) }.getOrNull() ?: this
}

/**
 * Remembers a live hardware-decoded preview ImageBitmap for the active editor clip at the current
 * playhead, updating smoothly when switching clips or scrubbing, with instant thumbnail fallback.
 */
@Composable
fun rememberStudioLivePreviewBitmap(
    asset: MediaAsset?,
    sourceTimeUs: Long,
    fallbackThumbPath: String?,
    enabled: Boolean = true
): ImageBitmap? {
    val context = LocalContext.current
    val timeBucketUs = if (asset?.mediaType == MediaType.VIDEO) {
        (sourceTimeUs.coerceAtLeast(0L) / 500_000L) * 500_000L
    } else {
        0L
    }
    var bitmap by remember(asset?.id) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(enabled, asset?.id, asset?.proxyPath, asset?.localPath, asset?.uri, timeBucketUs, fallbackThumbPath) {
        if (asset == null || asset.mediaType == MediaType.AUDIO) {
            bitmap = null
            return@LaunchedEffect
        }
        if (!enabled) {
            // Avoid expensive MediaMetadataRetriever decodes during active playback unless we don't even have a fallback thumbnail yet.
            if (bitmap == null && fallbackThumbPath != null) {
                val thumbBmp = withContext(Dispatchers.IO) {
                    runCatching {
                        val f = File(fallbackThumbPath)
                        if (f.exists() && f.length() > 0L) {
                            val opts = BitmapFactory.Options().apply {
                                inPreferredConfig = Bitmap.Config.ARGB_8888
                            }
                            BitmapFactory.decodeFile(f.absolutePath, opts)?.ensureSoftwareArgb8888()?.asImageBitmap()
                        } else null
                    }.getOrNull()
                }
                if (thumbBmp != null) bitmap = thumbBmp
            }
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
