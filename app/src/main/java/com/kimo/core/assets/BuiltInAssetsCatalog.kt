package com.kimo.core.assets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import com.kimo.core.model.TrackType
import kotlinx.serialization.Serializable
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Serializable
enum class AssetCategory(val label: String) {
    ALL("All"),
    ANIMATED("Animated"),
    GIFS("GIFs"),
    ARROWS("Arrows"),
    DOODLES("Doodles"),
    CENSORED("Censored"),
    STICKERS("Stickers"),
    SHAPES("Shapes"),
    CALLOUTS("Callouts"),
    SOCIAL("Social"),
    FRAMES("Frames"),
    OPEN_LIBRARY("Open Library")
}

@Serializable
enum class AssetSourceFilter(val label: String) {
    ALL("All"),
    BUILT_IN("Built-In"),
    OPEN_SOURCE("Open Source"),
    FAVORITES("Favorites"),
    RECENT("Recent")
}

data class AssetStyleCustomization(
    val tintColorHex: Long? = null,
    val strokeWidthPx: Float = 14f,
    val opacity: Float = 1.0f
)

@Serializable
data class StudioAssetItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: AssetCategory,
    val isOpenSource: Boolean = false,
    val isAnimated: Boolean = false,
    val trackType: TrackType = TrackType.STICKER,
    val widthPx: Int = 512,
    val heightPx: Int = 512,
    val defaultAccentHex: Long = 0xFFFFB703L,
    val supportsTint: Boolean = true,
    val licenseAttribution: String = "Kimo Studio Pack • CC0 1.0",
    val remotePrefix: String? = null,
    val remoteName: String? = null,
    val remotePreviewUrl: String? = null,
    val remoteMediaUrl: String? = null,
    val inlineSvgXml: String? = null
)

/**
 * Rich built-in offline catalog of vector-rendered Frames, Stickers, Shapes, Callouts, and Social graphics.
 * Materializes crisp transparent ARGB_8888 PNGs with custom color, stroke, and opacity styling so
 * live preview Canvas and Media3 Transformer export stay 100% consistent.
 */
object BuiltInAssetsCatalog {

    val swatchHexOptions: List<Long> = listOf(
        0xFFFFB703L, // Focus Gold
        0xFFFFFFFFL, // Crisp White
        0xFF14171FL, // Studio Obsidian
        0xFF00B4D8L, // Cyan Accent
        0xFFE63946L, // Cinema Red
        0xFF2EC4B6L, // Mint Teal
        0xFF8338ECL, // Electric Violet
        0xFFFF6B35L  // Warm Coral
    )

    val items: List<StudioAssetItem> = listOf(
        // ─── ARROWS (TrackType.STICKER) ─────────────────────────────────────────────
        StudioAssetItem(
            id = "arr_crimson_chalk",
            title = "Crimson Chalk",
            subtitle = "Textured chalk arrow",
            category = AssetCategory.ARROWS,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFFE63946L
        ),
        StudioAssetItem(
            id = "arr_white_chalk",
            title = "Chalk Pointer",
            subtitle = "Stippled white arrow",
            category = AssetCategory.ARROWS,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFFFFFFFFL
        ),
        StudioAssetItem(
            id = "arr_curved_white",
            title = "Arc Pointer",
            subtitle = "Clean curved arrow",
            category = AssetCategory.ARROWS,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFFFFFFFFL
        ),
        StudioAssetItem(
            id = "arr_loop_doodle",
            title = "Loop Arrow",
            subtitle = "Hand-drawn loop",
            category = AssetCategory.ARROWS,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFFFFFFFFL
        ),
        StudioAssetItem(
            id = "arr_fire_glow",
            title = "Flame Drop",
            subtitle = "Glowing fire arrow",
            category = AssetCategory.ARROWS,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFFFF6B35L
        ),
        StudioAssetItem(
            id = "arr_pixel_loop",
            title = "8-Bit Pixel",
            subtitle = "Retro pixel loop",
            category = AssetCategory.ARROWS,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFFFFFFFFL
        ),
        StudioAssetItem(
            id = "arr_flame_streak",
            title = "Blaze Jet",
            subtitle = "Fiery streak arrow",
            category = AssetCategory.ARROWS,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFFFF9F1CL
        ),
        StudioAssetItem(
            id = "arr_neon_red",
            title = "Neon Up",
            subtitle = "Vivid neon red arrow",
            category = AssetCategory.ARROWS,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFFFF1E56L
        ),
        StudioAssetItem(
            id = "arr_3d_orange",
            title = "3D Block",
            subtitle = "Extruded 3D arrow",
            category = AssetCategory.ARROWS,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFFE85D04L
        ),
        StudioAssetItem(
            id = "arr_magenta_pop",
            title = "Pop Sticker",
            subtitle = "Die-cut outline arrow",
            category = AssetCategory.ARROWS,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFFFF007FL
        ),
        StudioAssetItem(
            id = "arr_mint_swoosh",
            title = "Mint Swoosh",
            subtitle = "Thick curved ribbon",
            category = AssetCategory.ARROWS,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFF6EE7B7L
        ),
        StudioAssetItem(
            id = "arr_sketch_straight",
            title = "Sketch Line",
            subtitle = "Editorial pointer",
            category = AssetCategory.ARROWS,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFFFFFFFFL
        ),

        // ─── DOODLES (TrackType.STICKER) ────────────────────────────────────────────
        StudioAssetItem(
            id = "dod_neon_pulse",
            title = "Neon Pulse",
            subtitle = "Cyan-magenta ECG",
            category = AssetCategory.DOODLES,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFF22D3EEL
        ),
        StudioAssetItem(
            id = "dod_zigzag_chalk",
            title = "Chalk ZigZag",
            subtitle = "Bold sketch bolt",
            category = AssetCategory.DOODLES,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFFFFFFFFL
        ),
        StudioAssetItem(
            id = "dod_green_tornado",
            title = "Spiral Drop",
            subtitle = "Neon swirl arrow",
            category = AssetCategory.DOODLES,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFF4ADE80L
        ),
        StudioAssetItem(
            id = "dod_squiggle_arrow",
            title = "Squiggle",
            subtitle = "Wavy doodle arrow",
            category = AssetCategory.DOODLES,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFFFFFFFFL
        ),
        StudioAssetItem(
            id = "dod_spark_arc",
            title = "Spark Trail",
            subtitle = "Golden sparkler arc",
            category = AssetCategory.DOODLES,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFFFFD166L
        ),
        StudioAssetItem(
            id = "dod_comic_green",
            title = "Comic Banner",
            subtitle = "Pop-art lime arrow",
            category = AssetCategory.DOODLES,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFF4ADE80L
        ),

        // ─── CENSORED (TrackType.STICKER) ───────────────────────────────────────────
        StudioAssetItem(
            id = "cen_black_bar",
            title = "Censored Bar",
            subtitle = "Editorial censor tape",
            category = AssetCategory.CENSORED,
            trackType = TrackType.STICKER,
            widthPx = 680,
            heightPx = 220,
            defaultAccentHex = 0xFFE63946L
        ),
        StudioAssetItem(
            id = "cen_pixel_mosaic",
            title = "Pixel Strip",
            subtitle = "Retro mosaic bar",
            category = AssetCategory.CENSORED,
            trackType = TrackType.STICKER,
            widthPx = 680,
            heightPx = 220,
            defaultAccentHex = 0xFF94A3B8L
        ),
        StudioAssetItem(
            id = "cen_hazard_tape",
            title = "Caution Strip",
            subtitle = "Hazard tape overlay",
            category = AssetCategory.CENSORED,
            trackType = TrackType.STICKER,
            widthPx = 680,
            heightPx = 200,
            defaultAccentHex = 0xFFFFB703L
        ),

        // ─── FRAMES (TrackType.GRAPHIC) ─────────────────────────────────────────────
        StudioAssetItem(
            id = "frame_polaroid",
            title = "Polaroid Mat",
            subtitle = "Instant film border",
            category = AssetCategory.FRAMES,
            trackType = TrackType.GRAPHIC,
            widthPx = 720,
            heightPx = 860,
            defaultAccentHex = 0xFFF8F9FAL
        ),
        StudioAssetItem(
            id = "frame_cinema_hud",
            title = "Cinema Viewfinder",
            subtitle = "Corner brackets + reticle",
            category = AssetCategory.FRAMES,
            trackType = TrackType.GRAPHIC,
            widthPx = 720,
            heightPx = 720,
            defaultAccentHex = 0xFFFFFFFFL
        ),
        StudioAssetItem(
            id = "frame_filmstrip",
            title = "35mm Filmstrip",
            subtitle = "Sprocket gate mask",
            category = AssetCategory.FRAMES,
            trackType = TrackType.GRAPHIC,
            widthPx = 720,
            heightPx = 720,
            defaultAccentHex = 0xFF15171EL
        ),
        StudioAssetItem(
            id = "frame_neon_glow",
            title = "Neon Edge",
            subtitle = "Double glowing frame",
            category = AssetCategory.FRAMES,
            trackType = TrackType.GRAPHIC,
            widthPx = 720,
            heightPx = 720,
            defaultAccentHex = 0xFF00B4D8L
        ),
        StudioAssetItem(
            id = "frame_editorial_mat",
            title = "Editorial Hairline",
            subtitle = "Fine dual keyline",
            category = AssetCategory.FRAMES,
            trackType = TrackType.GRAPHIC,
            widthPx = 720,
            heightPx = 720,
            defaultAccentHex = 0xFFFFB703L
        ),
        StudioAssetItem(
            id = "frame_tape_corners",
            title = "Studio Tape",
            subtitle = "Masking corner strips",
            category = AssetCategory.FRAMES,
            trackType = TrackType.GRAPHIC,
            widthPx = 720,
            heightPx = 720,
            defaultAccentHex = 0xFFE9D8A6L
        ),

        // ─── STICKERS (TrackType.STICKER) ───────────────────────────────────────────
        StudioAssetItem(
            id = "stk_creator_badge",
            title = "Creator Pill",
            subtitle = "Spotlight lower badge",
            category = AssetCategory.STICKERS,
            trackType = TrackType.GRAPHIC,
            widthPx = 768,
            heightPx = 220,
            defaultAccentHex = 0xFF8338ECL
        ),
        StudioAssetItem(
            id = "stk_sparkle_trio",
            title = "Sparkle Trio",
            subtitle = "Highlight stars",
            category = AssetCategory.STICKERS,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFFFFB703L
        ),
        StudioAssetItem(
            id = "stk_fire_pop",
            title = "Hype Flame",
            subtitle = "Trending flame mark",
            category = AssetCategory.STICKERS,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFFFF6B35L
        ),
        StudioAssetItem(
            id = "stk_star_burst",
            title = "Star Burst",
            subtitle = "16-point promo badge",
            category = AssetCategory.STICKERS,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFFFFB703L
        ),
        StudioAssetItem(
            id = "stk_trophy",
            title = "Trophy",
            subtitle = "Champion award icon",
            category = AssetCategory.STICKERS,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFFFFB703L
        ),
        StudioAssetItem(
            id = "stk_verified",
            title = "Verified Seal",
            subtitle = "Scalloped checkmark",
            category = AssetCategory.STICKERS,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFF00B4D8L
        ),
        StudioAssetItem(
            id = "stk_rec_live",
            title = "REC Live",
            subtitle = "Camera HUD pill",
            category = AssetCategory.STICKERS,
            trackType = TrackType.GRAPHIC,
            widthPx = 460,
            heightPx = 180,
            defaultAccentHex = 0xFFE63946L
        ),

        // ─── SHAPES (TrackType.STICKER) ─────────────────────────────────────────────
        StudioAssetItem(
            id = "shp_circle_ring",
            title = "Focus Ring",
            subtitle = "Clean stroke ring",
            category = AssetCategory.SHAPES,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFFFFB703L
        ),
        StudioAssetItem(
            id = "shp_rounded_badge",
            title = "Pill Plate",
            subtitle = "Backdrop tag card",
            category = AssetCategory.SHAPES,
            trackType = TrackType.STICKER,
            widthPx = 640,
            heightPx = 280,
            defaultAccentHex = 0xFF14171FL
        ),
        StudioAssetItem(
            id = "shp_hexagon",
            title = "Hexagon",
            subtitle = "Geometric frame",
            category = AssetCategory.SHAPES,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFF2EC4B6L
        ),
        StudioAssetItem(
            id = "shp_star_polygon",
            title = "5-Point Star",
            subtitle = "Classic star mark",
            category = AssetCategory.SHAPES,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFFFFB703L
        ),
        StudioAssetItem(
            id = "shp_lightning",
            title = "Energy Bolt",
            subtitle = "Sharp flash icon",
            category = AssetCategory.SHAPES,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFFFFB703L
        ),
        StudioAssetItem(
            id = "shp_speech_bubble",
            title = "Speech Bubble",
            subtitle = "Dialogue container",
            category = AssetCategory.SHAPES,
            trackType = TrackType.STICKER,
            widthPx = 600,
            heightPx = 440,
            defaultAccentHex = 0xFFFFFFFFL
        ),
        StudioAssetItem(
            id = "shp_ribbon_banner",
            title = "Ribbon Banner",
            subtitle = "Folded title plate",
            category = AssetCategory.SHAPES,
            trackType = TrackType.GRAPHIC,
            widthPx = 700,
            heightPx = 260,
            defaultAccentHex = 0xFFE63946L
        ),
        StudioAssetItem(
            id = "shp_organic_blob",
            title = "Studio Blob",
            subtitle = "Soft organic backdrop",
            category = AssetCategory.SHAPES,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFF8338ECL
        ),

        // ─── CALLOUTS (TrackType.STICKER) ───────────────────────────────────────────
        StudioAssetItem(
            id = "cal_pointer_arrow",
            title = "Focus Arrow",
            subtitle = "Hand-style pointer",
            category = AssetCategory.CALLOUTS,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFF00B4D8L
        ),
        StudioAssetItem(
            id = "cal_underline_swoosh",
            title = "Brush Swoosh",
            subtitle = "Emphasis underline",
            category = AssetCategory.CALLOUTS,
            trackType = TrackType.STICKER,
            widthPx = 640,
            heightPx = 200,
            defaultAccentHex = 0xFFFFB703L
        ),
        StudioAssetItem(
            id = "cal_follow_pill",
            title = "Follow Badge",
            subtitle = "Creator CTA pill",
            category = AssetCategory.CALLOUTS,
            trackType = TrackType.STICKER,
            widthPx = 640,
            heightPx = 220,
            defaultAccentHex = 0xFFE63946L
        ),
        StudioAssetItem(
            id = "cal_tap_burst",
            title = "Tap Target",
            subtitle = "Concentric focus ring",
            category = AssetCategory.CALLOUTS,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFF2EC4B6L
        ),

        // ─── SOCIAL (TrackType.STICKER) ─────────────────────────────────────────────
        StudioAssetItem(
            id = "soc_heart_pop",
            title = "Heart Reaction",
            subtitle = "Like reaction badge",
            category = AssetCategory.SOCIAL,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFFE63946L
        ),
        StudioAssetItem(
            id = "soc_share_tag",
            title = "Mention Tag",
            subtitle = "@Creator pill tag",
            category = AssetCategory.SOCIAL,
            trackType = TrackType.STICKER,
            widthPx = 560,
            heightPx = 200,
            defaultAccentHex = 0xFF14171FL
        ),
        StudioAssetItem(
            id = "soc_audio_wave",
            title = "Sound Wave",
            subtitle = "Now playing bars",
            category = AssetCategory.SOCIAL,
            trackType = TrackType.STICKER,
            widthPx = 520,
            heightPx = 240,
            defaultAccentHex = 0xFF00B4D8L
        ),
        StudioAssetItem(
            id = "soc_thumbs_up",
            title = "Approve Thumb",
            subtitle = "Up-vote emblem",
            category = AssetCategory.SOCIAL,
            trackType = TrackType.STICKER,
            defaultAccentHex = 0xFF2EC4B6L
        )
    )

    fun findById(id: String): StudioAssetItem? = items.firstOrNull { it.id == id }

    fun ensureBuiltInPngFile(
        context: Context,
        item: StudioAssetItem,
        customization: AssetStyleCustomization = AssetStyleCustomization()
    ): File {
        val dir = File(context.filesDir, "kimo_assets_cache/builtin").apply { mkdirs() }
        val accentInt = (customization.tintColorHex ?: item.defaultAccentHex).toInt()
        val strokeKey = (customization.strokeWidthPx * 10).toInt()
        val alphaKey = (customization.opacity.coerceIn(0.15f, 1f) * 100).toInt()
        val file = File(dir, "kimo_${item.id}_${Integer.toHexString(accentInt)}_s${strokeKey}_a${alphaKey}.png")
        if (file.exists() && file.length() > 128L) return file

        val bitmap = renderBuiltInBitmap(item, customization)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
        return file
    }

    fun renderBuiltInBitmap(
        item: StudioAssetItem,
        customization: AssetStyleCustomization = AssetStyleCustomization()
    ): Bitmap {
        val w = item.widthPx.coerceAtLeast(128)
        val h = item.heightPx.coerceAtLeast(128)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.TRANSPARENT)
        val canvas = Canvas(bitmap)
        drawItemToCanvas(canvas, item, customization)
        return bitmap
    }

    private fun drawItemToCanvas(
        canvas: Canvas,
        item: StudioAssetItem,
        customization: AssetStyleCustomization
    ) {
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        val baseAccent = (customization.tintColorHex ?: item.defaultAccentHex).toInt()
        val alphaInt = (customization.opacity.coerceIn(0.15f, 1f) * 255f).toInt().coerceIn(25, 255)
        val accentWithAlpha = Color.argb(alphaInt, Color.red(baseAccent), Color.green(baseAccent), Color.blue(baseAccent))
        val strokeBase = customization.strokeWidthPx.coerceIn(4f, 44f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        when (item.id) {
            // ── ARROWS ──────────────────────────────────────────────────────────
            "arr_crimson_chalk", "arr_white_chalk" -> {
                val isDiag = item.id == "arr_crimson_chalk"
                val rng = kotlin.random.Random(item.id.hashCode())
                paint.style = Paint.Style.FILL
                val x1 = if (isDiag) w * 0.20f else w * 0.14f
                val y1 = if (isDiag) h * 0.82f else h * 0.50f
                val x2 = if (isDiag) w * 0.78f else w * 0.84f
                val y2 = if (isDiag) h * 0.22f else h * 0.50f
                // Chalk stipple dots along shaft + arrowhead
                fun stippleLine(ax: Float, ay: Float, bx: Float, by: Float, spread: Float, count: Int) {
                    for (i in 0 until count) {
                        val t = i.toFloat() / count.coerceAtLeast(1)
                        val px = ax + (bx - ax) * t + (rng.nextFloat() - 0.5f) * spread
                        val py = ay + (by - ay) * t + (rng.nextFloat() - 0.5f) * spread
                        paint.color = Color.argb((alphaInt * (0.45f + rng.nextFloat() * 0.55f)).toInt(), Color.red(baseAccent), Color.green(baseAccent), Color.blue(baseAccent))
                        canvas.drawCircle(px, py, 3f + rng.nextFloat() * 5.5f, paint)
                    }
                }
                stippleLine(x1, y1, x2, y2, w * 0.07f, 240)
                if (isDiag) {
                    stippleLine(w * 0.54f, h * 0.22f, x2, y2, w * 0.055f, 90)
                    stippleLine(w * 0.78f, h * 0.46f, x2, y2, w * 0.055f, 90)
                } else {
                    stippleLine(w * 0.62f, h * 0.30f, x2, y2, w * 0.055f, 90)
                    stippleLine(w * 0.62f, h * 0.70f, x2, y2, w * 0.055f, 90)
                }
            }
            "arr_curved_white" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = strokeBase * 1.9f
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeJoin = Paint.Join.ROUND
                paint.color = accentWithAlpha
                val p = Path().apply {
                    moveTo(w * 0.20f, h * 0.84f)
                    quadTo(w * 0.44f, h * 0.44f, w * 0.80f, h * 0.18f)
                    moveTo(w * 0.58f, h * 0.18f)
                    lineTo(w * 0.80f, h * 0.18f)
                    lineTo(w * 0.78f, h * 0.40f)
                }
                canvas.drawPath(p, paint)
            }
            "arr_loop_doodle" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = strokeBase * 1.0f
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeJoin = Paint.Join.ROUND
                paint.color = accentWithAlpha
                val p = Path().apply {
                    moveTo(w * 0.24f, h * 0.30f)
                    cubicTo(w * 0.44f, h * 0.52f, w * 0.34f, h * 0.82f, w * 0.18f, h * 0.68f)
                    cubicTo(w * 0.08f, h * 0.56f, w * 0.26f, h * 0.48f, w * 0.84f, h * 0.50f)
                    moveTo(w * 0.68f, h * 0.38f)
                    lineTo(w * 0.84f, h * 0.50f)
                    lineTo(w * 0.68f, h * 0.62f)
                }
                canvas.drawPath(p, paint)
            }
            "arr_fire_glow" -> {
                val p = Path().apply {
                    moveTo(w * 0.42f, h * 0.14f)
                    quadTo(w * 0.38f, h * 0.54f, w * 0.56f, h * 0.72f)
                    moveTo(w * 0.32f, h * 0.62f)
                    lineTo(w * 0.56f, h * 0.84f)
                    lineTo(w * 0.74f, h * 0.58f)
                }
                paint.style = Paint.Style.STROKE
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeJoin = Paint.Join.ROUND
                // Outer fiery glow
                paint.color = Color.argb((alphaInt * 0.45f).toInt(), 230, 57, 70)
                paint.strokeWidth = strokeBase * 3.8f
                canvas.drawPath(p, paint)
                paint.color = accentWithAlpha
                paint.strokeWidth = strokeBase * 2.2f
                canvas.drawPath(p, paint)
                paint.color = Color.argb(alphaInt, 255, 243, 176)
                paint.strokeWidth = strokeBase * 0.9f
                canvas.drawPath(p, paint)
            }
            "arr_pixel_loop" -> {
                paint.style = Paint.Style.FILL
                paint.color = accentWithAlpha
                val u = w / 16f
                val coords = listOf(
                    2 to 4, 3 to 4, 4 to 4, 5 to 4, 5 to 3, 6 to 2, 7 to 2, 8 to 3, 8 to 4,
                    7 to 5, 6 to 5, 5 to 5, 6 to 6, 7 to 7, 8 to 8, 9 to 9, 10 to 10, 11 to 11,
                    12 to 12, 13 to 13, 10 to 13, 11 to 13, 12 to 13, 13 to 10, 13 to 11, 13 to 12
                )
                coords.forEach { (gx, gy) ->
                    canvas.drawRect(gx * u, gy * u, (gx + 1) * u - 1.5f, (gy + 1) * u - 1.5f, paint)
                }
            }
            "arr_flame_streak" -> {
                paint.style = Paint.Style.FILL
                paint.shader = LinearGradient(
                    w * 0.14f, h * 0.5f, w * 0.88f, h * 0.5f,
                    Color.argb((alphaInt * 0.15f).toInt(), 230, 57, 70),
                    accentWithAlpha,
                    Shader.TileMode.CLAMP
                )
                val jet = Path().apply {
                    moveTo(w * 0.12f, h * 0.50f)
                    quadTo(w * 0.42f, h * 0.34f, w * 0.62f, h * 0.40f)
                    lineTo(w * 0.60f, h * 0.24f)
                    lineTo(w * 0.90f, h * 0.50f)
                    lineTo(w * 0.60f, h * 0.76f)
                    lineTo(w * 0.62f, h * 0.60f)
                    quadTo(w * 0.42f, h * 0.66f, w * 0.12f, h * 0.50f)
                    close()
                }
                canvas.drawPath(jet, paint)
                paint.shader = null
                paint.color = Color.argb((alphaInt * 0.85f).toInt(), 255, 243, 176)
                canvas.drawOval(RectF(w * 0.44f, h * 0.44f, w * 0.80f, h * 0.56f), paint)
            }
            "arr_neon_red" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeJoin = Paint.Join.ROUND
                val p = Path().apply {
                    moveTo(w * 0.20f, h * 0.82f)
                    quadTo(w * 0.48f, h * 0.46f, w * 0.80f, h * 0.18f)
                    moveTo(w * 0.56f, h * 0.20f)
                    lineTo(w * 0.80f, h * 0.18f)
                    lineTo(w * 0.76f, h * 0.42f)
                }
                paint.color = Color.argb((alphaInt * 0.36f).toInt(), Color.red(baseAccent), Color.green(baseAccent), Color.blue(baseAccent))
                paint.strokeWidth = strokeBase * 3.0f
                canvas.drawPath(p, paint)
                paint.color = accentWithAlpha
                paint.strokeWidth = strokeBase * 1.4f
                canvas.drawPath(p, paint)
            }
            "arr_3d_orange" -> {
                fun buildArrow(dx: Float, dy: Float): Path = Path().apply {
                    moveTo(w * 0.18f + dx, h * 0.42f + dy)
                    lineTo(w * 0.54f + dx, h * 0.42f + dy)
                    lineTo(w * 0.54f + dx, h * 0.22f + dy)
                    lineTo(w * 0.84f + dx, h * 0.50f + dy)
                    lineTo(w * 0.54f + dx, h * 0.78f + dy)
                    lineTo(w * 0.54f + dx, h * 0.58f + dy)
                    lineTo(w * 0.18f + dx, h * 0.58f + dy)
                    close()
                }
                paint.style = Paint.Style.FILL
                // 3D depth extrusion shadow
                paint.color = Color.argb(alphaInt, (Color.red(baseAccent) * 0.52f).toInt(), (Color.green(baseAccent) * 0.42f).toInt(), (Color.blue(baseAccent) * 0.38f).toInt())
                for (step in 1..6) {
                    canvas.drawPath(buildArrow(step * 4.2f, step * 4.5f), paint)
                }
                // Front lit face
                paint.shader = LinearGradient(
                    w * 0.2f, h * 0.2f, w * 0.85f, h * 0.8f,
                    Color.argb(alphaInt, (Color.red(baseAccent) + 35).coerceAtMost(255), (Color.green(baseAccent) + 45).coerceAtMost(255), Color.blue(baseAccent)),
                    accentWithAlpha,
                    Shader.TileMode.CLAMP
                )
                canvas.drawPath(buildArrow(0f, 0f), paint)
                paint.shader = null
            }
            "arr_magenta_pop" -> {
                val p = Path().apply {
                    moveTo(w * 0.78f, h * 0.24f)
                    lineTo(w * 0.54f, h * 0.46f)
                    lineTo(w * 0.66f, h * 0.60f)
                    lineTo(w * 0.22f, h * 0.74f)
                    lineTo(w * 0.34f, h * 0.30f)
                    lineTo(w * 0.46f, h * 0.40f)
                    lineTo(w * 0.68f, h * 0.18f)
                    close()
                }
                // Thick white die-cut sticker border
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = strokeBase * 2.8f
                paint.strokeJoin = Paint.Join.ROUND
                paint.color = Color.argb(alphaInt, 255, 255, 255)
                canvas.drawPath(p, paint)
                paint.style = Paint.Style.FILL
                paint.color = accentWithAlpha
                canvas.drawPath(p, paint)
            }
            "arr_mint_swoosh" -> {
                paint.style = Paint.Style.FILL
                paint.color = accentWithAlpha
                val swoosh = Path().apply {
                    moveTo(w * 0.14f, h * 0.56f)
                    quadTo(w * 0.42f, h * 0.26f, w * 0.70f, h * 0.44f)
                    lineTo(w * 0.74f, h * 0.30f)
                    lineTo(w * 0.88f, h * 0.56f)
                    lineTo(w * 0.62f, h * 0.66f)
                    lineTo(w * 0.66f, h * 0.54f)
                    quadTo(w * 0.42f, h * 0.44f, w * 0.18f, h * 0.66f)
                    close()
                }
                canvas.drawPath(swoosh, paint)
            }
            "arr_sketch_straight" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = strokeBase * 1.3f
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeJoin = Paint.Join.ROUND
                paint.color = accentWithAlpha
                val p = Path().apply {
                    moveTo(w * 0.14f, h * 0.50f)
                    lineTo(w * 0.84f, h * 0.50f)
                    moveTo(w * 0.64f, h * 0.34f)
                    lineTo(w * 0.84f, h * 0.50f)
                    lineTo(w * 0.64f, h * 0.66f)
                }
                canvas.drawPath(p, paint)
            }

            // ── DOODLES ─────────────────────────────────────────────────────────
            "dod_neon_pulse" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeJoin = Paint.Join.ROUND
                val p = Path().apply {
                    moveTo(w * 0.10f, h * 0.52f)
                    lineTo(w * 0.30f, h * 0.52f)
                    lineTo(w * 0.40f, h * 0.24f)
                    lineTo(w * 0.50f, h * 0.76f)
                    lineTo(w * 0.60f, h * 0.36f)
                    lineTo(w * 0.68f, h * 0.52f)
                    lineTo(w * 0.90f, h * 0.52f)
                }
                paint.shader = LinearGradient(
                    w * 0.1f, h * 0.5f, w * 0.9f, h * 0.5f,
                    intArrayOf(accentWithAlpha, Color.argb(alphaInt, 236, 72, 153), Color.argb(alphaInt, 139, 92, 246)),
                    null,
                    Shader.TileMode.CLAMP
                )
                paint.strokeWidth = strokeBase * 2.4f
                paint.alpha = (alphaInt * 0.38f).toInt()
                canvas.drawPath(p, paint)
                paint.alpha = alphaInt
                paint.strokeWidth = strokeBase * 1.1f
                canvas.drawPath(p, paint)
                paint.shader = null
            }
            "dod_zigzag_chalk" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = strokeBase * 2.1f
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeJoin = Paint.Join.MITER
                paint.color = accentWithAlpha
                val p = Path().apply {
                    moveTo(w * 0.14f, h * 0.68f)
                    lineTo(w * 0.38f, h * 0.28f)
                    lineTo(w * 0.62f, h * 0.70f)
                    lineTo(w * 0.86f, h * 0.30f)
                }
                canvas.drawPath(p, paint)
            }
            "dod_green_tornado" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = strokeBase * 0.9f
                paint.strokeCap = Paint.Cap.ROUND
                paint.color = accentWithAlpha
                val p = Path().apply {
                    moveTo(w * 0.16f, h * 0.22f)
                    cubicTo(w * 0.86f, h * 0.18f, w * 0.82f, h * 0.32f, w * 0.26f, h * 0.34f)
                    cubicTo(w * 0.72f, h * 0.36f, w * 0.70f, h * 0.48f, w * 0.36f, h * 0.48f)
                    cubicTo(w * 0.62f, h * 0.52f, w * 0.58f, h * 0.64f, w * 0.48f, h * 0.82f)
                    moveTo(w * 0.38f, h * 0.70f)
                    lineTo(w * 0.48f, h * 0.82f)
                    lineTo(w * 0.60f, h * 0.70f)
                }
                canvas.drawPath(p, paint)
            }
            "dod_squiggle_arrow" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = strokeBase * 1.15f
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeJoin = Paint.Join.ROUND
                paint.color = accentWithAlpha
                val p = Path().apply {
                    moveTo(w * 0.12f, h * 0.62f)
                    cubicTo(w * 0.24f, h * 0.24f, w * 0.36f, h * 0.84f, w * 0.52f, h * 0.46f)
                    cubicTo(w * 0.64f, h * 0.24f, w * 0.72f, h * 0.64f, w * 0.86f, h * 0.38f)
                    moveTo(w * 0.70f, h * 0.34f)
                    lineTo(w * 0.86f, h * 0.38f)
                    lineTo(w * 0.82f, h * 0.54f)
                }
                canvas.drawPath(p, paint)
            }
            "dod_spark_arc" -> {
                val p = Path().apply {
                    moveTo(w * 0.76f, h * 0.78f)
                    cubicTo(w * 0.32f, h * 0.90f, w * 0.16f, h * 0.46f, w * 0.46f, h * 0.22f)
                }
                paint.style = Paint.Style.STROKE
                paint.strokeCap = Paint.Cap.ROUND
                paint.color = Color.argb((alphaInt * 0.4f).toInt(), 255, 183, 3)
                paint.strokeWidth = strokeBase * 2.2f
                canvas.drawPath(p, paint)
                paint.color = accentWithAlpha
                paint.strokeWidth = strokeBase * 0.85f
                canvas.drawPath(p, paint)
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(alphaInt, 255, 250, 210)
                drawFourPointSparkle(canvas, w * 0.48f, h * 0.22f, w * 0.16f, paint)
            }
            "dod_comic_green" -> {
                val p = Path().apply {
                    moveTo(w * 0.22f, h * 0.24f)
                    lineTo(w * 0.78f, h * 0.26f)
                    lineTo(w * 0.70f, h * 0.46f)
                    lineTo(w * 0.84f, h * 0.66f)
                    lineTo(w * 0.30f, h * 0.76f)
                    lineTo(w * 0.22f, h * 0.64f)
                    close()
                }
                paint.style = Paint.Style.FILL
                paint.color = accentWithAlpha
                canvas.drawPath(p, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = strokeBase * 0.9f
                paint.strokeJoin = Paint.Join.ROUND
                paint.color = Color.argb(alphaInt, 18, 22, 24)
                canvas.drawPath(p, paint)
            }

            // ── CENSORED ────────────────────────────────────────────────────────
            "cen_black_bar" -> {
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(alphaInt, 14, 15, 20)
                canvas.drawRoundRect(RectF(18f, 26f, w - 18f, h - 26f), 16f, 16f, paint)
                paint.color = accentWithAlpha
                canvas.drawRect(18f, 26f, w - 18f, 44f, paint)
                canvas.drawRect(18f, h - 44f, w - 18f, h - 26f, paint)
                paint.color = Color.argb(alphaInt, 255, 255, 255)
                paint.textSize = h * 0.38f
                paint.isFakeBoldText = true
                paint.textAlign = Paint.Align.CENTER
                canvas.drawText("CENSORED", w / 2f, h * 0.63f, paint)
                paint.textAlign = Paint.Align.LEFT
            }
            "cen_pixel_mosaic" -> {
                paint.style = Paint.Style.FILL
                val cols = 14
                val rows = 4
                val cw = (w - 36f) / cols
                val ch = (h - 36f) / rows
                val rng = kotlin.random.Random(42)
                for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        val shade = 40 + rng.nextInt(190)
                        paint.color = Color.argb(alphaInt, shade, shade, (shade + 12).coerceAtMost(255))
                        canvas.drawRect(18f + c * cw, 18f + r * ch, 18f + (c + 1) * cw, 18f + (r + 1) * ch, paint)
                    }
                }
            }
            "cen_hazard_tape" -> {
                paint.style = Paint.Style.FILL
                paint.color = accentWithAlpha
                canvas.drawRect(12f, 24f, w - 12f, h - 24f, paint)
                paint.color = Color.argb(alphaInt, 16, 16, 20)
                val stripeW = 54f
                var sx = -h
                while (sx < w + h) {
                    val stripe = Path().apply {
                        moveTo(sx, h - 24f)
                        lineTo(sx + stripeW, h - 24f)
                        lineTo(sx + stripeW + 76f, 24f)
                        lineTo(sx + 76f, 24f)
                        close()
                    }
                    canvas.drawPath(stripe, paint)
                    sx += stripeW * 2.15f
                }
            }

            // ── FRAMES ──────────────────────────────────────────────────────────
            "frame_polaroid" -> {
                val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accentWithAlpha
                    style = Paint.Style.FILL
                }
                val m = 24f
                val side = 46f
                val bottomLip = 156f
                // Top, Left, Right, Bottom mat bars around transparent center
                canvas.drawRect(m, m, w - m, m + side, framePaint)
                canvas.drawRect(m, m, m + side, h - m, framePaint)
                canvas.drawRect(w - m - side, m, w - m, h - m, framePaint)
                canvas.drawRect(m, h - m - bottomLip, w - m, h - m, framePaint)
                val innerBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(alphaInt / 3, 20, 22, 30)
                    style = Paint.Style.STROKE
                    strokeWidth = 3f
                }
                canvas.drawRect(m + side, m + side, w - m - side, h - m - bottomLip, innerBorder)
            }
            "frame_cinema_hud" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = strokeBase * 1.15f
                paint.strokeCap = Paint.Cap.SQUARE
                paint.color = accentWithAlpha
                val m = 40f
                val corner = w * 0.16f
                // 4 Corners
                canvas.drawLine(m, m, m + corner, m, paint)
                canvas.drawLine(m, m, m, m + corner, paint)
                canvas.drawLine(w - m - corner, m, w - m, m, paint)
                canvas.drawLine(w - m, m, w - m, m + corner, paint)
                canvas.drawLine(m, h - m, m + corner, h - m, paint)
                canvas.drawLine(m, h - m - corner, m, h - m, paint)
                canvas.drawLine(w - m - corner, h - m, w - m, h - m, paint)
                canvas.drawLine(w - m, h - m - corner, w - m, h - m, paint)
                // Center crosshair
                paint.strokeWidth = (strokeBase * 0.45f).coerceAtLeast(3f)
                paint.alpha = (alphaInt * 0.65f).toInt()
                val cr = 26f
                canvas.drawLine(w / 2f - cr, h / 2f, w / 2f + cr, h / 2f, paint)
                canvas.drawLine(w / 2f, h / 2f - cr, w / 2f, h / 2f + cr, paint)
                // REC red dot top-left inside
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(alphaInt, 230, 57, 70)
                canvas.drawCircle(m + 34f, m + 36f, 12f, paint)
            }
            "frame_filmstrip" -> {
                paint.style = Paint.Style.FILL
                paint.color = accentWithAlpha
                val stripW = 86f
                canvas.drawRect(0f, 0f, stripW, h, paint)
                canvas.drawRect(w - stripW, 0f, w, h, paint)
                paint.color = Color.argb(alphaInt, 240, 240, 245)
                val holeW = 36f
                val holeH = 26f
                val count = 10
                val step = h / count
                for (i in 0 until count) {
                    val top = i * step + (step - holeH) / 2f
                    canvas.drawRoundRect(RectF(25f, top, 25f + holeW, top + holeH), 6f, 6f, paint)
                    canvas.drawRoundRect(RectF(w - 25f - holeW, top, w - 25f, top + holeH), 6f, 6f, paint)
                }
            }
            "frame_neon_glow" -> {
                paint.style = Paint.Style.STROKE
                paint.color = Color.argb((alphaInt * 0.35f).toInt(), Color.red(baseAccent), Color.green(baseAccent), Color.blue(baseAccent))
                paint.strokeWidth = strokeBase * 2.2f
                val outer = RectF(34f, 34f, w - 34f, h - 34f)
                canvas.drawRoundRect(outer, 48f, 48f, paint)
                paint.color = accentWithAlpha
                paint.strokeWidth = strokeBase * 0.75f
                canvas.drawRoundRect(outer, 48f, 48f, paint)
            }
            "frame_editorial_mat" -> {
                paint.style = Paint.Style.STROKE
                paint.color = accentWithAlpha
                paint.strokeWidth = (strokeBase * 0.55f).coerceAtLeast(4f)
                canvas.drawRect(28f, 28f, w - 28f, h - 28f, paint)
                paint.strokeWidth = (strokeBase * 0.28f).coerceAtLeast(2f)
                canvas.drawRect(44f, 44f, w - 44f, h - 44f, paint)
            }
            "frame_tape_corners" -> {
                paint.style = Paint.Style.FILL
                paint.color = Color.argb((alphaInt * 0.86f).toInt(), Color.red(baseAccent), Color.green(baseAccent), Color.blue(baseAccent))
                fun drawTape(cx: Float, cy: Float, angle: Float) {
                    canvas.save()
                    canvas.rotate(angle, cx, cy)
                    canvas.drawRect(cx - 76f, cy - 22f, cx + 76f, cy + 22f, paint)
                    canvas.restore()
                }
                drawTape(88f, 88f, -45f)
                drawTape(w - 88f, 88f, 45f)
                drawTape(88f, h - 88f, 45f)
                drawTape(w - 88f, h - 88f, -45f)
            }

            // ── STICKERS ────────────────────────────────────────────────────────
            "stk_creator_badge" -> {
                paint.style = Paint.Style.FILL
                paint.color = Color.argb((alphaInt * 0.90f).toInt(), 20, 22, 32)
                canvas.drawRoundRect(RectF(16f, 20f, w - 16f, h - 20f), h * 0.42f, h * 0.42f, paint)
                paint.color = accentWithAlpha
                canvas.drawRoundRect(RectF(30f, 36f, 54f, h - 36f), 12f, 12f, paint)
                paint.color = Color.argb(alphaInt, 255, 255, 255)
                paint.textSize = h * 0.27f
                paint.isFakeBoldText = true
                canvas.drawText("CREATOR SPOTLIGHT", 78f, h * 0.49f, paint)
                paint.color = Color.argb((alphaInt * 0.78f).toInt(), 210, 215, 232)
                paint.isFakeBoldText = false
                paint.textSize = h * 0.18f
                canvas.drawText("FEATURED TAKE", 78f, h * 0.76f, paint)
            }
            "stk_sparkle_trio" -> {
                paint.style = Paint.Style.FILL
                paint.color = accentWithAlpha
                drawFourPointSparkle(canvas, w * 0.44f, h * 0.52f, w * 0.30f, paint)
                drawFourPointSparkle(canvas, w * 0.74f, h * 0.28f, w * 0.14f, paint)
                drawFourPointSparkle(canvas, w * 0.72f, h * 0.74f, w * 0.10f, paint)
            }
            "stk_fire_pop" -> {
                paint.style = Paint.Style.FILL
                paint.shader = LinearGradient(
                    w / 2f, h * 0.1f, w / 2f, h * 0.9f,
                    accentWithAlpha,
                    Color.argb(alphaInt, 230, 57, 70),
                    Shader.TileMode.CLAMP
                )
                val outer = Path().apply {
                    moveTo(w * 0.50f, h * 0.08f)
                    cubicTo(w * 0.86f, h * 0.36f, w * 0.88f, h * 0.88f, w * 0.50f, h * 0.90f)
                    cubicTo(w * 0.12f, h * 0.88f, w * 0.14f, h * 0.40f, w * 0.38f, h * 0.24f)
                    cubicTo(w * 0.36f, h * 0.38f, w * 0.44f, h * 0.42f, w * 0.50f, h * 0.08f)
                    close()
                }
                canvas.drawPath(outer, paint)
                paint.shader = null
                paint.color = Color.argb(alphaInt, 255, 230, 128)
                val inner = Path().apply {
                    moveTo(w * 0.50f, h * 0.44f)
                    cubicTo(w * 0.68f, h * 0.60f, w * 0.68f, h * 0.86f, w * 0.50f, h * 0.86f)
                    cubicTo(w * 0.32f, h * 0.86f, w * 0.34f, h * 0.62f, w * 0.50f, h * 0.44f)
                    close()
                }
                canvas.drawPath(inner, paint)
            }
            "stk_star_burst" -> {
                paint.style = Paint.Style.FILL
                paint.color = accentWithAlpha
                drawStarPolygon(canvas, w / 2f, h / 2f, w * 0.44f, w * 0.22f, 16, paint)
            }
            "stk_trophy" -> {
                paint.style = Paint.Style.FILL
                paint.color = accentWithAlpha
                // Cup body
                val cup = Path().apply {
                    moveTo(w * 0.28f, h * 0.18f)
                    lineTo(w * 0.72f, h * 0.18f)
                    lineTo(w * 0.64f, h * 0.54f)
                    quadTo(w * 0.50f, h * 0.66f, w * 0.36f, h * 0.54f)
                    close()
                }
                canvas.drawPath(cup, paint)
                // Stem + base
                canvas.drawRect(w * 0.46f, h * 0.58f, w * 0.54f, h * 0.78f, paint)
                canvas.drawRoundRect(RectF(w * 0.30f, h * 0.76f, w * 0.70f, h * 0.86f), 14f, 14f, paint)
                // Handles
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = strokeBase * 1.1f
                canvas.drawArc(RectF(w * 0.14f, h * 0.22f, w * 0.34f, h * 0.48f), 90f, 180f, false, paint)
                canvas.drawArc(RectF(w * 0.66f, h * 0.22f, w * 0.86f, h * 0.48f), -90f, 180f, false, paint)
            }
            "stk_verified" -> {
                paint.style = Paint.Style.FILL
                paint.color = accentWithAlpha
                drawStarPolygon(canvas, w / 2f, h / 2f, w * 0.42f, w * 0.33f, 20, paint)
                paint.style = Paint.Style.STROKE
                paint.color = Color.argb(alphaInt, 255, 255, 255)
                paint.strokeWidth = strokeBase * 1.6f
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeJoin = Paint.Join.ROUND
                val check = Path().apply {
                    moveTo(w * 0.33f, h * 0.51f)
                    lineTo(w * 0.46f, h * 0.64f)
                    lineTo(w * 0.68f, h * 0.38f)
                }
                canvas.drawPath(check, paint)
            }
            "stk_rec_live" -> {
                paint.style = Paint.Style.FILL
                paint.color = Color.argb((alphaInt * 0.85f).toInt(), 18, 18, 22)
                canvas.drawRoundRect(RectF(16f, 20f, w - 16f, h - 20f), 42f, 42f, paint)
                paint.color = accentWithAlpha
                canvas.drawCircle(h * 0.48f, h * 0.5f, h * 0.18f, paint)
                paint.color = Color.argb(alphaInt, 255, 255, 255)
                paint.textSize = h * 0.38f
                paint.isFakeBoldText = true
                canvas.drawText("REC", h * 0.82f, h * 0.64f, paint)
            }

            // ── SHAPES ──────────────────────────────────────────────────────────
            "shp_circle_ring" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = strokeBase * 1.8f
                paint.color = accentWithAlpha
                canvas.drawCircle(w / 2f, h / 2f, w * 0.38f, paint)
            }
            "shp_rounded_badge" -> {
                paint.style = Paint.Style.FILL
                paint.color = accentWithAlpha
                canvas.drawRoundRect(RectF(28f, 28f, w - 28f, h - 28f), h * 0.42f, h * 0.42f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = (strokeBase * 0.5f).coerceAtLeast(4f)
                paint.color = Color.argb((alphaInt * 0.4f).toInt(), 255, 255, 255)
                canvas.drawRoundRect(RectF(42f, 42f, w - 42f, h - 42f), h * 0.36f, h * 0.36f, paint)
            }
            "shp_hexagon" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = strokeBase * 1.6f
                paint.strokeJoin = Paint.Join.ROUND
                paint.color = accentWithAlpha
                val p = Path()
                val r = w * 0.40f
                for (i in 0 until 6) {
                    val ang = Math.toRadians((i * 60.0) - 30.0)
                    val x = w / 2f + (r * cos(ang)).toFloat()
                    val y = h / 2f + (r * sin(ang)).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
                canvas.drawPath(p, paint)
            }
            "shp_star_polygon" -> {
                paint.style = Paint.Style.FILL
                paint.color = accentWithAlpha
                drawStarPolygon(canvas, w / 2f, h / 2f, w * 0.43f, w * 0.19f, 10, paint)
            }
            "shp_lightning" -> {
                paint.style = Paint.Style.FILL
                paint.color = accentWithAlpha
                val bolt = Path().apply {
                    moveTo(w * 0.58f, h * 0.08f)
                    lineTo(w * 0.24f, h * 0.54f)
                    lineTo(w * 0.48f, h * 0.54f)
                    lineTo(w * 0.40f, h * 0.92f)
                    lineTo(w * 0.78f, h * 0.44f)
                    lineTo(w * 0.53f, h * 0.44f)
                    close()
                }
                canvas.drawPath(bolt, paint)
            }
            "shp_speech_bubble" -> {
                paint.style = Paint.Style.FILL
                paint.color = accentWithAlpha
                val rect = RectF(32f, 32f, w - 32f, h * 0.76f)
                canvas.drawRoundRect(rect, 56f, 56f, paint)
                val tail = Path().apply {
                    moveTo(w * 0.24f, h * 0.74f)
                    lineTo(w * 0.18f, h * 0.94f)
                    lineTo(w * 0.40f, h * 0.74f)
                    close()
                }
                canvas.drawPath(tail, paint)
            }
            "shp_ribbon_banner" -> {
                paint.style = Paint.Style.FILL
                paint.color = Color.argb((alphaInt * 0.72f).toInt(), Color.red(baseAccent), Color.green(baseAccent), Color.blue(baseAccent))
                // Left/Right folded tails
                val leftTail = Path().apply {
                    moveTo(28f, h * 0.34f); lineTo(120f, h * 0.34f)
                    lineTo(120f, h * 0.78f); lineTo(28f, h * 0.78f)
                    lineTo(64f, h * 0.56f); close()
                }
                val rightTail = Path().apply {
                    moveTo(w - 28f, h * 0.34f); lineTo(w - 120f, h * 0.34f)
                    lineTo(w - 120f, h * 0.78f); lineTo(w - 28f, h * 0.78f)
                    lineTo(w - 64f, h * 0.56f); close()
                }
                canvas.drawPath(leftTail, paint)
                canvas.drawPath(rightTail, paint)
                paint.color = accentWithAlpha
                canvas.drawRoundRect(RectF(86f, h * 0.18f, w - 86f, h * 0.66f), 20f, 20f, paint)
            }
            "shp_organic_blob" -> {
                paint.style = Paint.Style.FILL
                paint.color = accentWithAlpha
                val p = Path()
                val pts = 64
                for (i in 0 until pts) {
                    val theta = (i.toDouble() / pts) * 2.0 * PI
                    val r = w * (0.35 + 0.055 * sin(3.0 * theta) + 0.03 * cos(2.0 * theta))
                    val x = w / 2f + (r * cos(theta)).toFloat()
                    val y = h / 2f + (r * sin(theta)).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
                canvas.drawPath(p, paint)
            }

            // ── CALLOUTS ────────────────────────────────────────────────────────
            "cal_pointer_arrow" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = strokeBase * 1.9f
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeJoin = Paint.Join.ROUND
                paint.color = accentWithAlpha
                val p = Path().apply {
                    moveTo(w * 0.15f, h * 0.78f)
                    quadTo(w * 0.42f, h * 0.36f, w * 0.80f, h * 0.22f)
                    moveTo(w * 0.48f, h * 0.18f)
                    lineTo(w * 0.80f, h * 0.22f)
                    lineTo(w * 0.72f, h * 0.52f)
                }
                canvas.drawPath(p, paint)
            }
            "cal_underline_swoosh" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = strokeBase * 1.4f
                paint.strokeCap = Paint.Cap.ROUND
                paint.color = accentWithAlpha
                val p = Path().apply {
                    moveTo(40f, h * 0.56f)
                    quadTo(w * 0.5f, h * 0.18f, w - 40f, h * 0.48f)
                    moveTo(110f, h * 0.78f)
                    quadTo(w * 0.55f, h * 0.50f, w - 88f, h * 0.72f)
                }
                canvas.drawPath(p, paint)
            }
            "cal_follow_pill" -> {
                paint.style = Paint.Style.FILL
                paint.color = accentWithAlpha
                canvas.drawRoundRect(RectF(16f, 22f, w - 16f, h - 22f), h * 0.45f, h * 0.45f, paint)
                paint.color = Color.argb(alphaInt, 255, 255, 255)
                canvas.drawCircle(h * 0.48f, h * 0.5f, h * 0.24f, paint)
                paint.color = accentWithAlpha
                val tri = Path().apply {
                    moveTo(h * 0.42f, h * 0.37f)
                    lineTo(h * 0.60f, h * 0.5f)
                    lineTo(h * 0.42f, h * 0.63f)
                    close()
                }
                canvas.drawPath(tri, paint)
                paint.color = Color.argb(alphaInt, 255, 255, 255)
                paint.textSize = h * 0.30f
                paint.isFakeBoldText = true
                canvas.drawText("FOLLOW", h * 0.88f, h * 0.61f, paint)
            }
            "cal_tap_burst" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = strokeBase * 0.9f
                paint.color = accentWithAlpha
                canvas.drawCircle(w * 0.46f, h * 0.44f, w * 0.16f, paint)
                paint.alpha = (alphaInt * 0.55f).toInt()
                canvas.drawCircle(w * 0.46f, h * 0.44f, w * 0.28f, paint)
                paint.style = Paint.Style.FILL
                paint.alpha = alphaInt
                val cursor = Path().apply {
                    moveTo(w * 0.48f, h * 0.46f)
                    lineTo(w * 0.82f, h * 0.62f)
                    lineTo(w * 0.64f, h * 0.68f)
                    lineTo(w * 0.56f, h * 0.86f)
                    close()
                }
                canvas.drawPath(cursor, paint)
            }

            // ── SOCIAL ──────────────────────────────────────────────────────────
            "soc_heart_pop" -> {
                paint.style = Paint.Style.FILL
                paint.color = accentWithAlpha
                val heart = Path().apply {
                    moveTo(w * 0.50f, h * 0.84f)
                    cubicTo(w * 0.14f, h * 0.60f, w * 0.08f, h * 0.26f, w * 0.32f, h * 0.18f)
                    cubicTo(w * 0.43f, h * 0.14f, w * 0.50f, h * 0.26f, w * 0.50f, h * 0.32f)
                    cubicTo(w * 0.50f, h * 0.26f, w * 0.57f, h * 0.14f, w * 0.68f, h * 0.18f)
                    cubicTo(w * 0.92f, h * 0.26f, w * 0.86f, h * 0.60f, w * 0.50f, h * 0.84f)
                    close()
                }
                canvas.drawPath(heart, paint)
            }
            "soc_share_tag" -> {
                paint.style = Paint.Style.FILL
                paint.color = accentWithAlpha
                canvas.drawRoundRect(RectF(20f, 24f, w - 20f, h - 24f), h * 0.42f, h * 0.42f, paint)
                paint.color = Color.argb(alphaInt, 255, 255, 255)
                paint.textSize = h * 0.34f
                paint.isFakeBoldText = true
                canvas.drawText("@CREATOR", 68f, h * 0.62f, paint)
            }
            "soc_audio_wave" -> {
                paint.style = Paint.Style.FILL
                paint.color = accentWithAlpha
                val heights = floatArrayOf(0.35f, 0.72f, 0.94f, 0.58f, 0.40f)
                val barW = w / 11f
                val gap = barW * 0.85f
                val startX = (w - (heights.size * barW + (heights.size - 1) * gap)) / 2f
                heights.forEachIndexed { i, ratio ->
                    val bh = h * 0.76f * ratio
                    val left = startX + i * (barW + gap)
                    val top = (h - bh) / 2f
                    canvas.drawRoundRect(RectF(left, top, left + barW, top + bh), barW / 2f, barW / 2f, paint)
                }
            }
            "soc_thumbs_up" -> {
                paint.style = Paint.Style.FILL
                paint.color = accentWithAlpha
                // Cuff
                canvas.drawRoundRect(RectF(w * 0.16f, h * 0.44f, w * 0.32f, h * 0.82f), 16f, 16f, paint)
                // Palm + Thumb
                val hand = Path().apply {
                    moveTo(w * 0.36f, h * 0.44f)
                    lineTo(w * 0.52f, h * 0.18f)
                    quadTo(w * 0.62f, h * 0.14f, w * 0.62f, h * 0.28f)
                    lineTo(w * 0.58f, h * 0.40f)
                    lineTo(w * 0.78f, h * 0.40f)
                    quadTo(w * 0.86f, h * 0.42f, w * 0.82f, h * 0.60f)
                    lineTo(w * 0.76f, h * 0.78f)
                    quadTo(w * 0.72f, h * 0.84f, w * 0.60f, h * 0.82f)
                    lineTo(w * 0.36f, h * 0.80f)
                    close()
                }
                canvas.drawPath(hand, paint)
            }
        }
    }

    private fun drawStarPolygon(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        outerR: Float,
        innerR: Float,
        points: Int,
        paint: Paint
    ) {
        val path = Path()
        for (i in 0 until points) {
            val r = if (i % 2 == 0) outerR else innerR
            val angle = Math.toRadians((i * 360.0 / points) - 90.0)
            val x = cx + (r * cos(angle)).toFloat()
            val y = cy + (r * sin(angle)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        canvas.drawPath(path, paint)
    }

    private fun drawFourPointSparkle(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        paint: Paint
    ) {
        val inner = radius * 0.22f
        val p = Path().apply {
            moveTo(cx, cy - radius)
            quadTo(cx + inner, cy - inner, cx + radius, cy)
            quadTo(cx + inner, cy + inner, cx, cy + radius)
            quadTo(cx - inner, cy + inner, cx - radius, cy)
            quadTo(cx - inner, cy - inner, cx, cy - radius)
            close()
        }
        canvas.drawPath(p, paint)
    }
}
