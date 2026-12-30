package com.kimo.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.TrackType
import com.kimo.core.model.TransformSpec
import com.kimo.core.timeline.TimelineEngine
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin

data class StickerGraphicSpec(
    val id: String,
    val title: String,
    val subtitle: String,
    val trackType: TrackType,
    val accentHex: Int,
    val widthPx: Int = 512,
    val heightPx: Int = 512,
    val category: String = "Creator"
)

/**
 * Generates crisp, offline transparent-background ARGB_8888 PNG graphic overlays and stickers
 * cached under filesDir/graphics/ so overlays render identically in live Canvas & Media3 Transformer export.
 */
object LocalStickerGraphicPack {

    val builtInGraphics: List<StickerGraphicSpec> = listOf(
        // Original 6 core specs (IDs preserved for full backwards compatibility)
        StickerGraphicSpec("lower_third_pill", "Lower Third", "Clean pill bar", TrackType.GRAPHIC, 0xFF6750A4.toInt(), 768, 220, "Callouts"),
        StickerGraphicSpec("subscribe_callout", "Follow Badge", "Creator callout", TrackType.STICKER, 0xFFE63946.toInt(), 640, 220, "Social"),
        StickerGraphicSpec("star_burst", "Star Burst", "Highlight spark", TrackType.STICKER, 0xFFFFB703.toInt(), 512, 512, "Shapes"),
        StickerGraphicSpec("pointer_arrow", "Focus Arrow", "Callout pointer", TrackType.STICKER, 0xFF00B4D8.toInt(), 512, 512, "Arrows"),
        StickerGraphicSpec("rec_live_badge", "REC Live", "Camera HUD pill", TrackType.GRAPHIC, 0xFFD90429.toInt(), 460, 180, "HUD"),
        StickerGraphicSpec("cinema_frame_border", "Cinema Frame", "Corner viewfinder", TrackType.GRAPHIC, 0xFFF8F9FA.toInt(), 720, 720, "Frames"),
        // Expanded Editorial, Creator, Social, Arrows, Shapes & HUD pack (18 more = 24 total)
        StickerGraphicSpec("live_dot_pill", "LIVE Badge", "Broadcast pill", TrackType.GRAPHIC, 0xFFC81912.toInt(), 460, 170, "HUD"),
        StickerGraphicSpec("new_tag_badge", "NEW Drop", "Sharp editorial tag", TrackType.STICKER, 0xFFC81912.toInt(), 440, 180, "Callouts"),
        StickerGraphicSpec("link_bio_pill", "Link in Bio", "Action bar", TrackType.STICKER, 0xFF111827.toInt(), 680, 190, "Social"),
        StickerGraphicSpec("swipe_up_arrow", "Swipe Up", "Double chevron", TrackType.STICKER, 0xFFFFFFFF.toInt(), 420, 420, "Arrows"),
        StickerGraphicSpec("curved_callout_arrow", "Curved Arrow", "Hand-drawn swoop", TrackType.STICKER, 0xFFFFD166.toInt(), 512, 512, "Arrows"),
        StickerGraphicSpec("circle_highlight", "Focus Ring", "Hand-drawn circle", TrackType.STICKER, 0xFFC81912.toInt(), 512, 512, "Shapes"),
        StickerGraphicSpec("check_badge", "Verified Check", "Trust stamp", TrackType.STICKER, 0xFF10B981.toInt(), 512, 512, "Social"),
        StickerGraphicSpec("sparkle_trio", "Sparkles", "Minimal 4-point trio", TrackType.STICKER, 0xFFFDE047.toInt(), 512, 512, "Shapes"),
        StickerGraphicSpec("lightning_bolt", "Bolt Hit", "Energy icon", TrackType.STICKER, 0xFFF59E0B.toInt(), 512, 512, "Shapes"),
        StickerGraphicSpec("quote_mark_editorial", "Editorial Quote", "Oversized serif marks", TrackType.GRAPHIC, 0xFFEDE8DF.toInt(), 512, 360, "Callouts"),
        StickerGraphicSpec("chapter_divider_bar", "Chapter Line", "Rule with accent dot", TrackType.GRAPHIC, 0xFFFFFFFF.toInt(), 760, 120, "Frames"),
        StickerGraphicSpec("film_corner_stamp", "Timecode HUD", "Minimal 24fps frame", TrackType.GRAPHIC, 0xFFE5E7EB.toInt(), 520, 150, "HUD"),
        StickerGraphicSpec("polaroid_frame", "Instant Frame", "Clean cream border", TrackType.GRAPHIC, 0xFFEDE8DF.toInt(), 640, 760, "Frames"),
        StickerGraphicSpec("tape_strip_cream", "Masking Tape", "Paper accent strip", TrackType.STICKER, 0xFFEFE6D5.toInt(), 580, 180, "Frames"),
        StickerGraphicSpec("warning_stamp", "WAIT! Stamp", "Hook alert badge", TrackType.STICKER, 0xFFDC2626.toInt(), 560, 210, "Callouts"),
        StickerGraphicSpec("save_bookmark_pill", "Save This", "Bookmark CTA pill", TrackType.STICKER, 0xFF1F2937.toInt(), 580, 190, "Social"),
        StickerGraphicSpec("heart_burst_minimal", "Heart Pop", "Clean vector heart", TrackType.STICKER, 0xFFEF4444.toInt(), 512, 512, "Social"),
        StickerGraphicSpec("grid_reticle", "Rule of Thirds", "Subtle guide overlay", TrackType.GRAPHIC, 0xAAFFFFFF.toInt(), 720, 720, "HUD"),
        // Expanded 9.5 Pack (+16 crisp transparent editorial & creator overlays = 40 total)
        StickerGraphicSpec("before_after_badge", "BEFORE / AFTER", "Split comparison pill", TrackType.GRAPHIC, 0xFF0F172A.toInt(), 760, 170, "Callouts"),
        StickerGraphicSpec("pro_tip_pill", "PRO TIP", "Amber callout badge", TrackType.STICKER, 0xFFF59E0B.toInt(), 480, 170, "Callouts"),
        StickerGraphicSpec("key_takeaway_bar", "KEY TAKEAWAY", "Editorial highlight bar", TrackType.GRAPHIC, 0xFF111827.toInt(), 780, 180, "Callouts"),
        StickerGraphicSpec("part_one_stamp", "PART 1", "Series chapter pill", TrackType.GRAPHIC, 0xFFC81912.toInt(), 440, 170, "HUD"),
        StickerGraphicSpec("comment_below_pill", "COMMENT BELOW", "Engagement CTA pill", TrackType.STICKER, 0xFF1E293B.toInt(), 720, 190, "Social"),
        StickerGraphicSpec("double_tap_heart", "DOUBLE TAP", "Interactive prompt", TrackType.STICKER, 0xFFE11D48.toInt(), 620, 210, "Social"),
        StickerGraphicSpec("sound_on_badge", "SOUND ON", "Audio prompt HUD", TrackType.GRAPHIC, 0xFF0EA5E9.toInt(), 520, 170, "HUD"),
        StickerGraphicSpec("step_one_circle", "STEP 1", "Numbered tutorial badge", TrackType.STICKER, 0xFF10B981.toInt(), 480, 480, "Callouts"),
        StickerGraphicSpec("stop_scrolling_stamp", "STOP SCROLLING", "High-contrast hook", TrackType.STICKER, 0xFFDC2626.toInt(), 780, 200, "Callouts"),
        StickerGraphicSpec("cross_mark_badge", "Cross Mark", "Myth/wrong stamp", TrackType.STICKER, 0xFFEF4444.toInt(), 512, 512, "Shapes"),
        StickerGraphicSpec("star_rating_five", "5-Star Proof", "Review trust bar", TrackType.GRAPHIC, 0xFFFBBF24.toInt(), 680, 170, "Social"),
        StickerGraphicSpec("progress_bar_accent", "Progress Bar", "Minimal retention track", TrackType.GRAPHIC, 0xFFC81912.toInt(), 780, 72, "Frames"),
        StickerGraphicSpec("highlight_brush_stroke", "Marker Sweep", "Underlay brush smear", TrackType.GRAPHIC, 0xFFFFE135.toInt(), 760, 190, "Shapes"),
        StickerGraphicSpec("dual_bracket_frame", "Side Brackets", "Editorial crop marks", TrackType.GRAPHIC, 0xFFF8FAFC.toInt(), 720, 520, "Frames"),
        StickerGraphicSpec("vertical_rule_accent", "Vertical Rule", "Editorial accent bar", TrackType.GRAPHIC, 0xFFC81912.toInt(), 140, 640, "Frames"),
        StickerGraphicSpec("vignette_soft_frame", "Soft Vignette", "Subtle edge darkening", TrackType.GRAPHIC, 0xFF000000.toInt(), 720, 720, "Frames")
    )

    fun ensureGraphicPngFile(context: Context, specId: String): Pair<StickerGraphicSpec, File> {
        val spec = builtInGraphics.firstOrNull { it.id == specId } ?: builtInGraphics.first()
        val dir = File(context.filesDir, "graphics").apply { mkdirs() }
        val file = File(dir, "kimo_graphic_${spec.id}.png")
        if (file.exists() && file.length() > 128L) return spec to file

        val bitmap = Bitmap.createBitmap(spec.widthPx, spec.heightPx, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.TRANSPARENT)
        val canvas = Canvas(bitmap)
        drawSpecToCanvas(canvas, spec)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
        return spec to file
    }

    private fun drawSpecToCanvas(canvas: Canvas, spec: StickerGraphicSpec) {
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        when (spec.id) {
            "lower_third_pill" -> {
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(232, 22, 24, 34)
                canvas.drawRoundRect(RectF(16f, 20f, w - 16f, h - 20f), h * 0.42f, h * 0.42f, paint)
                paint.color = spec.accentHex
                canvas.drawRoundRect(RectF(28f, 32f, 52f, h - 32f), 12f, 12f, paint)
                paint.color = Color.WHITE
                paint.textSize = h * 0.28f
                paint.isFakeBoldText = true
                canvas.drawText("CREATOR SPOTLIGHT", 78f, h * 0.48f, paint)
                paint.color = Color.argb(200, 210, 215, 230)
                paint.isFakeBoldText = false
                paint.textSize = h * 0.19f
                canvas.drawText("Tap text tool to customize label", 78f, h * 0.75f, paint)
            }
            "subscribe_callout" -> {
                paint.style = Paint.Style.FILL
                paint.color = spec.accentHex
                canvas.drawRoundRect(RectF(16f, 22f, w - 16f, h - 22f), h * 0.45f, h * 0.45f, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(h * 0.48f, h * 0.5f, h * 0.24f, paint)
                paint.color = spec.accentHex
                val tri = Path().apply {
                    moveTo(h * 0.42f, h * 0.37f)
                    lineTo(h * 0.60f, h * 0.5f)
                    lineTo(h * 0.42f, h * 0.63f)
                    close()
                }
                canvas.drawPath(tri, paint)
                paint.color = Color.WHITE
                paint.textSize = h * 0.30f
                paint.isFakeBoldText = true
                canvas.drawText("FOLLOW", h * 0.88f, h * 0.61f, paint)
            }
            "star_burst" -> drawStarBurst(canvas, w, h, spec.accentHex)
            "pointer_arrow" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 34f
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeJoin = Paint.Join.ROUND
                paint.color = spec.accentHex
                val p = Path().apply {
                    moveTo(w * 0.16f, h * 0.78f)
                    lineTo(w * 0.78f, h * 0.22f)
                    moveTo(w * 0.45f, h * 0.20f)
                    lineTo(w * 0.78f, h * 0.22f)
                    lineTo(w * 0.76f, h * 0.55f)
                }
                canvas.drawPath(p, paint)
            }
            "rec_live_badge" -> drawHudPill(canvas, w, h, spec.accentHex, "REC", true)
            "live_dot_pill" -> drawHudPill(canvas, w, h, spec.accentHex, "LIVE", true)
            "new_tag_badge" -> {
                paint.style = Paint.Style.FILL
                paint.color = spec.accentHex
                canvas.drawRoundRect(RectF(20f, 20f, w - 20f, h - 20f), 24f, 24f, paint)
                paint.color = Color.WHITE
                paint.textSize = h * 0.44f
                paint.isFakeBoldText = true
                paint.textAlign = Paint.Align.CENTER
                canvas.drawText("NEW", w / 2f, h * 0.65f, paint)
            }
            "link_bio_pill" -> {
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(235, 16, 18, 24)
                canvas.drawRoundRect(RectF(16f, 20f, w - 16f, h - 20f), h * 0.45f, h * 0.45f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 5f
                paint.color = Color.argb(120, 255, 255, 255)
                canvas.drawRoundRect(RectF(16f, 20f, w - 16f, h - 20f), h * 0.45f, h * 0.45f, paint)
                paint.style = Paint.Style.FILL
                paint.color = Color.WHITE
                paint.textSize = h * 0.30f
                paint.isFakeBoldText = true
                paint.textAlign = Paint.Align.CENTER
                canvas.drawText("LINK IN BIO  ↗", w / 2f, h * 0.60f, paint)
            }
            "swipe_up_arrow" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 28f
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeJoin = Paint.Join.ROUND
                paint.color = spec.accentHex
                listOf(0.42f, 0.68f).forEachIndexed { idx, yBase ->
                    paint.alpha = if (idx == 0) 255 else 160
                    val p = Path().apply {
                        moveTo(w * 0.24f, h * yBase)
                        lineTo(w * 0.50f, h * (yBase - 0.18f))
                        lineTo(w * 0.76f, h * yBase)
                    }
                    canvas.drawPath(p, paint)
                }
            }
            "curved_callout_arrow" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 26f
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeJoin = Paint.Join.ROUND
                paint.color = spec.accentHex
                val curve = Path().apply {
                    moveTo(w * 0.18f, h * 0.22f)
                    quadTo(w * 0.22f, h * 0.72f, w * 0.78f, h * 0.72f)
                    moveTo(w * 0.60f, h * 0.54f)
                    lineTo(w * 0.78f, h * 0.72f)
                    lineTo(w * 0.60f, h * 0.88f)
                }
                canvas.drawPath(curve, paint)
            }
            "circle_highlight" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 22f
                paint.strokeCap = Paint.Cap.ROUND
                paint.color = spec.accentHex
                canvas.drawOval(RectF(42f, 64f, w - 46f, h - 54f), paint)
                paint.strokeWidth = 10f
                paint.alpha = 185
                canvas.drawOval(RectF(56f, 52f, w - 36f, h - 68f), paint)
            }
            "check_badge" -> {
                paint.style = Paint.Style.FILL
                paint.color = spec.accentHex
                canvas.drawCircle(w / 2f, h / 2f, w * 0.42f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 38f
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeJoin = Paint.Join.ROUND
                paint.color = Color.WHITE
                val p = Path().apply {
                    moveTo(w * 0.30f, h * 0.52f)
                    lineTo(w * 0.44f, h * 0.66f)
                    lineTo(w * 0.72f, h * 0.35f)
                }
                canvas.drawPath(p, paint)
            }
            "sparkle_trio" -> {
                drawSparkle(canvas, w * 0.44f, h * 0.48f, w * 0.28f, spec.accentHex)
                drawSparkle(canvas, w * 0.75f, h * 0.27f, w * 0.14f, Color.WHITE)
                drawSparkle(canvas, w * 0.73f, h * 0.72f, w * 0.11f, spec.accentHex)
            }
            "lightning_bolt" -> {
                paint.style = Paint.Style.FILL
                paint.shader = LinearGradient(0f, 0f, w, h, 0xFFFDE047.toInt(), spec.accentHex, Shader.TileMode.CLAMP)
                val p = Path().apply {
                    moveTo(w * 0.58f, h * 0.08f)
                    lineTo(w * 0.22f, h * 0.54f)
                    lineTo(w * 0.49f, h * 0.54f)
                    lineTo(w * 0.40f, h * 0.92f)
                    lineTo(w * 0.78f, h * 0.44f)
                    lineTo(w * 0.52f, h * 0.44f)
                    close()
                }
                canvas.drawPath(p, paint)
            }
            "quote_mark_editorial" -> {
                paint.style = Paint.Style.FILL
                paint.color = spec.accentHex
                paint.textSize = h * 0.92f
                paint.isFakeBoldText = true
                paint.textAlign = Paint.Align.CENTER
                canvas.drawText("“”", w / 2f, h * 0.85f, paint)
            }
            "chapter_divider_bar" -> {
                paint.style = Paint.Style.FILL
                paint.color = spec.accentHex
                canvas.drawRoundRect(RectF(28f, h * 0.45f, w - 28f, h * 0.55f), 8f, 8f, paint)
                paint.color = 0xFFC81912.toInt()
                canvas.drawCircle(w * 0.5f, h * 0.5f, h * 0.22f, paint)
            }
            "film_corner_stamp" -> {
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(180, 10, 10, 14)
                canvas.drawRoundRect(RectF(12f, 16f, w - 12f, h - 16f), 18f, 18f, paint)
                paint.color = spec.accentHex
                paint.textSize = h * 0.36f
                paint.isFakeBoldText = true
                paint.textAlign = Paint.Align.CENTER
                canvas.drawText("24FPS  •  LOG  •  00:00", w / 2f, h * 0.62f, paint)
            }
            "polaroid_frame" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 36f
                paint.color = spec.accentHex
                canvas.drawRect(RectF(18f, 18f, w - 18f, h - 132f), paint)
                paint.style = Paint.Style.FILL
                canvas.drawRect(RectF(0f, h - 150f, w, h), paint)
            }
            "tape_strip_cream" -> {
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(228, 239, 230, 213)
                canvas.drawRoundRect(RectF(14f, 20f, w - 14f, h - 20f), 8f, 8f, paint)
                paint.color = Color.argb(40, 120, 100, 70)
                canvas.drawLine(36f, 24f, 36f, h - 24f, paint)
                canvas.drawLine(w - 36f, 24f, w - 36f, h - 24f, paint)
            }
            "warning_stamp" -> {
                paint.style = Paint.Style.FILL
                paint.color = spec.accentHex
                canvas.drawRoundRect(RectF(16f, 20f, w - 16f, h - 20f), 26f, 26f, paint)
                paint.color = Color.WHITE
                paint.textSize = h * 0.42f
                paint.isFakeBoldText = true
                paint.textAlign = Paint.Align.CENTER
                canvas.drawText("WAIT!", w / 2f, h * 0.64f, paint)
            }
            "save_bookmark_pill" -> {
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(235, 22, 24, 30)
                canvas.drawRoundRect(RectF(16f, 20f, w - 16f, h - 20f), h * 0.46f, h * 0.46f, paint)
                paint.color = 0xFFFFD166.toInt()
                val bm = Path().apply {
                    moveTo(h * 0.42f, h * 0.30f)
                    lineTo(h * 0.68f, h * 0.30f)
                    lineTo(h * 0.68f, h * 0.72f)
                    lineTo(h * 0.55f, h * 0.58f)
                    lineTo(h * 0.42f, h * 0.72f)
                    close()
                }
                canvas.drawPath(bm, paint)
                paint.color = Color.WHITE
                paint.textSize = h * 0.30f
                paint.isFakeBoldText = true
                canvas.drawText("SAVE THIS", h * 0.90f, h * 0.61f, paint)
            }
            "heart_burst_minimal" -> {
                paint.style = Paint.Style.FILL
                paint.color = spec.accentHex
                val p = Path().apply {
                    moveTo(w * 0.50f, h * 0.80f)
                    cubicTo(w * 0.14f, h * 0.54f, w * 0.14f, h * 0.20f, w * 0.38f, h * 0.22f)
                    cubicTo(w * 0.46f, h * 0.23f, w * 0.50f, h * 0.30f, w * 0.50f, h * 0.34f)
                    cubicTo(w * 0.50f, h * 0.30f, w * 0.54f, h * 0.23f, w * 0.62f, h * 0.22f)
                    cubicTo(w * 0.86f, h * 0.20f, w * 0.86f, h * 0.54f, w * 0.50f, h * 0.80f)
                    close()
                }
                canvas.drawPath(p, paint)
            }
            "grid_reticle" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 4f
                paint.color = spec.accentHex
                canvas.drawLine(w / 3f, 24f, w / 3f, h - 24f, paint)
                canvas.drawLine(w * 2f / 3f, 24f, w * 2f / 3f, h - 24f, paint)
                canvas.drawLine(24f, h / 3f, w - 24f, h / 3f, paint)
                canvas.drawLine(24f, h * 2f / 3f, w - 24f, h * 2f / 3f, paint)
            }
            "before_after_badge" -> {
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(232, 15, 23, 42)
                canvas.drawRoundRect(RectF(14f, 18f, w - 14f, h - 18f), h * 0.45f, h * 0.45f, paint)
                paint.color = 0xFFC81912.toInt()
                canvas.drawRoundRect(RectF(w * 0.50f, 18f, w - 14f, h - 18f), h * 0.45f, h * 0.45f, paint)
                canvas.drawRect(RectF(w * 0.50f, 18f, w * 0.58f, h - 18f), paint)
                paint.color = Color.WHITE
                paint.textSize = h * 0.31f
                paint.isFakeBoldText = true
                paint.textAlign = Paint.Align.CENTER
                canvas.drawText("BEFORE", w * 0.27f, h * 0.61f, paint)
                canvas.drawText("AFTER", w * 0.74f, h * 0.61f, paint)
            }
            "pro_tip_pill" -> {
                paint.style = Paint.Style.FILL
                paint.color = spec.accentHex
                canvas.drawRoundRect(RectF(16f, 20f, w - 16f, h - 20f), h * 0.44f, h * 0.44f, paint)
                paint.color = 0xFF111827.toInt()
                canvas.drawCircle(h * 0.48f, h * 0.50f, h * 0.16f, paint)
                paint.textSize = h * 0.35f
                paint.isFakeBoldText = true
                canvas.drawText("PRO TIP", h * 0.78f, h * 0.62f, paint)
            }
            "key_takeaway_bar" -> {
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(236, 17, 24, 39)
                canvas.drawRoundRect(RectF(14f, 18f, w - 14f, h - 18f), 20f, 20f, paint)
                paint.color = 0xFFFFE135.toInt()
                canvas.drawRoundRect(RectF(14f, 18f, 38f, h - 18f), 10f, 10f, paint)
                paint.color = Color.WHITE
                paint.textSize = h * 0.33f
                paint.isFakeBoldText = true
                canvas.drawText("KEY TAKEAWAY", 64f, h * 0.61f, paint)
            }
            "part_one_stamp" -> drawHudPill(canvas, w, h, spec.accentHex, "PART 1", true)
            "comment_below_pill" -> {
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(234, 20, 26, 38)
                canvas.drawRoundRect(RectF(16f, 18f, w - 16f, h - 18f), h * 0.46f, h * 0.46f, paint)
                paint.color = 0xFF38BDF8.toInt()
                canvas.drawRoundRect(RectF(h * 0.30f, h * 0.32f, h * 0.76f, h * 0.64f), 14f, 14f, paint)
                val tail = Path().apply {
                    moveTo(h * 0.42f, h * 0.63f)
                    lineTo(h * 0.38f, h * 0.75f)
                    lineTo(h * 0.54f, h * 0.63f)
                    close()
                }
                canvas.drawPath(tail, paint)
                paint.color = Color.WHITE
                paint.textSize = h * 0.28f
                paint.isFakeBoldText = true
                canvas.drawText("COMMENT BELOW", h * 0.92f, h * 0.60f, paint)
            }
            "double_tap_heart" -> {
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(232, 22, 16, 24)
                canvas.drawRoundRect(RectF(14f, 20f, w - 14f, h - 20f), h * 0.45f, h * 0.45f, paint)
                paint.color = spec.accentHex
                val cx = h * 0.50f
                val cy = h * 0.52f
                val r = h * 0.20f
                val heart = Path().apply {
                    moveTo(cx, cy + r * 0.85f)
                    cubicTo(cx - r * 1.4f, cy - r * 0.1f, cx - r * 1.2f, cy - r * 1.1f, cx, cy - r * 0.35f)
                    cubicTo(cx + r * 1.2f, cy - r * 1.1f, cx + r * 1.4f, cy - r * 0.1f, cx, cy + r * 0.85f)
                    close()
                }
                canvas.drawPath(heart, paint)
                paint.color = Color.WHITE
                paint.textSize = h * 0.28f
                paint.isFakeBoldText = true
                canvas.drawText("DOUBLE TAP", h * 0.90f, h * 0.60f, paint)
            }
            "sound_on_badge" -> drawHudPill(canvas, w, h, spec.accentHex, "SOUND ON", true)
            "step_one_circle" -> {
                paint.style = Paint.Style.FILL
                paint.color = spec.accentHex
                canvas.drawCircle(w / 2f, h / 2f, w * 0.42f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 10f
                paint.color = Color.WHITE
                canvas.drawCircle(w / 2f, h / 2f, w * 0.36f, paint)
                paint.style = Paint.Style.FILL
                paint.textAlign = Paint.Align.CENTER
                paint.isFakeBoldText = true
                paint.textSize = h * 0.14f
                canvas.drawText("STEP", w / 2f, h * 0.40f, paint)
                paint.textSize = h * 0.34f
                canvas.drawText("01", w / 2f, h * 0.70f, paint)
            }
            "stop_scrolling_stamp" -> {
                paint.style = Paint.Style.FILL
                paint.color = spec.accentHex
                canvas.drawRoundRect(RectF(14f, 20f, w - 14f, h - 20f), 26f, 26f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 8f
                paint.color = Color.WHITE
                canvas.drawRoundRect(RectF(26f, 32f, w - 26f, h - 32f), 18f, 18f, paint)
                paint.style = Paint.Style.FILL
                paint.textAlign = Paint.Align.CENTER
                paint.isFakeBoldText = true
                paint.textSize = h * 0.33f
                canvas.drawText("STOP SCROLLING", w / 2f, h * 0.62f, paint)
            }
            "cross_mark_badge" -> {
                paint.style = Paint.Style.FILL
                paint.color = spec.accentHex
                canvas.drawCircle(w / 2f, h / 2f, w * 0.42f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 40f
                paint.strokeCap = Paint.Cap.ROUND
                paint.color = Color.WHITE
                canvas.drawLine(w * 0.33f, h * 0.33f, w * 0.67f, h * 0.67f, paint)
                canvas.drawLine(w * 0.67f, h * 0.33f, w * 0.33f, h * 0.67f, paint)
            }
            "star_rating_five" -> {
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(228, 17, 20, 26)
                canvas.drawRoundRect(RectF(14f, 18f, w - 14f, h - 18f), h * 0.45f, h * 0.45f, paint)
                paint.color = spec.accentHex
                for (i in 0 until 5) {
                    val cx = w * (0.20f + i * 0.15f)
                    val cy = h * 0.50f
                    drawFivePointStar(canvas, cx, cy, h * 0.24f, spec.accentHex)
                }
            }
            "progress_bar_accent" -> {
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(95, 255, 255, 255)
                canvas.drawRoundRect(RectF(16f, h * 0.32f, w - 16f, h * 0.68f), h * 0.25f, h * 0.25f, paint)
                paint.color = spec.accentHex
                canvas.drawRoundRect(RectF(16f, h * 0.32f, w * 0.64f, h * 0.68f), h * 0.25f, h * 0.25f, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(w * 0.64f, h * 0.50f, h * 0.34f, paint)
            }
            "highlight_brush_stroke" -> {
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(205, Color.red(spec.accentHex), Color.green(spec.accentHex), Color.blue(spec.accentHex))
                val p = Path().apply {
                    moveTo(28f, h * 0.32f)
                    lineTo(w - 22f, h * 0.18f)
                    lineTo(w - 38f, h * 0.72f)
                    lineTo(18f, h * 0.84f)
                    close()
                }
                canvas.drawPath(p, paint)
            }
            "dual_bracket_frame" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 18f
                paint.strokeCap = Paint.Cap.SQUARE
                paint.color = spec.accentHex
                canvas.drawLine(40f, 34f, 118f, 34f, paint)
                canvas.drawLine(40f, 34f, 40f, h - 34f, paint)
                canvas.drawLine(40f, h - 34f, 118f, h - 34f, paint)
                canvas.drawLine(w - 40f, 34f, w - 118f, 34f, paint)
                canvas.drawLine(w - 40f, 34f, w - 40f, h - 34f, paint)
                canvas.drawLine(w - 40f, h - 34f, w - 118f, h - 34f, paint)
            }
            "vertical_rule_accent" -> {
                paint.style = Paint.Style.FILL
                paint.color = spec.accentHex
                canvas.drawRoundRect(RectF(w * 0.38f, 24f, w * 0.62f, h - 24f), 16f, 16f, paint)
            }
            "vignette_soft_frame" -> {
                paint.style = Paint.Style.FILL
                paint.shader = android.graphics.RadialGradient(
                    w / 2f,
                    h / 2f,
                    w * 0.62f,
                    intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(185, 0, 0, 0)),
                    floatArrayOf(0f, 0.56f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, w, h, paint)
            }
            else -> drawCornerFrame(canvas, w, h, spec.accentHex)
        }
    }

    private fun drawFivePointStar(canvas: Canvas, cx: Float, cy: Float, outerR: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; this.color = color }
        val innerR = outerR * 0.45f
        val path = Path()
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) outerR else innerR
            val angle = Math.toRadians((i * 36.0) - 90.0)
            val x = cx + (r * cos(angle)).toFloat()
            val y = cy + (r * sin(angle)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        canvas.drawPath(path, paint)
    }

    private fun drawStarBurst(canvas: Canvas, w: Float, h: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; this.color = color }
        val cx = w / 2f; val cy = h / 2f
        val outerR = w * 0.44f; val innerR = w * 0.21f
        val path = Path()
        for (i in 0 until 16) {
            val r = if (i % 2 == 0) outerR else innerR
            val angle = Math.toRadians((i * 360.0 / 16) - 90.0)
            val x = cx + (r * cos(angle)).toFloat()
            val y = cy + (r * sin(angle)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        canvas.drawPath(path, paint)
    }

    private fun drawSparkle(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; this.color = color }
        val p = Path().apply {
            moveTo(cx, cy - r)
            quadTo(cx, cy, cx + r, cy)
            quadTo(cx, cy, cx, cy + r)
            quadTo(cx, cy, cx - r, cy)
            quadTo(cx, cy, cx, cy - r)
            close()
        }
        canvas.drawPath(p, paint)
    }

    private fun drawHudPill(canvas: Canvas, w: Float, h: Float, dotColor: Int, label: String, hasDot: Boolean) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(220, 16, 16, 20)
        canvas.drawRoundRect(RectF(16f, 20f, w - 16f, h - 20f), 42f, 42f, paint)
        if (hasDot) {
            paint.color = dotColor
            canvas.drawCircle(h * 0.48f, h * 0.5f, h * 0.17f, paint)
        }
        paint.color = Color.WHITE
        paint.textSize = h * 0.37f
        paint.isFakeBoldText = true
        canvas.drawText(label, if (hasDot) h * 0.80f else h * 0.36f, h * 0.63f, paint)
    }

    private fun drawCornerFrame(canvas: Canvas, w: Float, h: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 22f
            strokeCap = Paint.Cap.SQUARE
            this.color = color
        }
        val m = 42f
        val corner = w * 0.18f
        canvas.drawLine(m, m, m + corner, m, paint)
        canvas.drawLine(m, m, m, m + corner, paint)
        canvas.drawLine(w - m - corner, m, w - m, m, paint)
        canvas.drawLine(w - m, m, w - m, m + corner, paint)
        canvas.drawLine(m, h - m, m + corner, h - m, paint)
        canvas.drawLine(m, h - m - corner, m, h - m, paint)
        canvas.drawLine(w - m - corner, h - m, w - m, h - m, paint)
        canvas.drawLine(w - m, h - m - corner, w - m, h - m, paint)
    }

    fun attachGraphicToProject(
        context: Context,
        project: EditorProject,
        specId: String,
        insertAtUs: Long
    ): Pair<EditorProject, Pair<String, String>> {
        val (spec, file) = ensureGraphicPngFile(context, specId)
        val existingAsset = project.assets.firstOrNull { it.localPath == file.absolutePath }
        val asset = existingAsset ?: MediaAsset(
            id = "asset_gfx_${spec.id}_${UUID.randomUUID().toString().take(4)}",
            uri = Uri.fromFile(file).toString(),
            localPath = file.absolutePath,
            displayName = spec.title,
            mediaType = MediaType.IMAGE,
            durationUs = 4_000_000L,
            width = spec.widthPx,
            height = spec.heightPx
        )
        val targetTrack = project.tracks.firstOrNull { it.type == spec.trackType }
            ?: EditorTrack(
                id = "track_${spec.trackType.name.lowercase()}_${UUID.randomUUID().toString().take(4)}",
                name = spec.trackType.displayLabel,
                type = spec.trackType
            )
        val hasTrack = project.tracks.any { it.id == targetTrack.id }
        val newClip = EditorClip(
            id = "clip_${UUID.randomUUID().toString().take(8)}",
            assetId = asset.id,
            label = spec.title,
            timelineStartUs = insertAtUs.coerceAtLeast(0L),
            sourceStartUs = 0L,
            sourceEndUs = 4_000_000L,
            transform = TransformSpec(
                translateY = if (spec.id == "lower_third_pill") 0.28f else 0f,
                scaleX = if (spec.id == "cinema_frame_border" || spec.id == "grid_reticle") 1.0f else 0.72f,
                scaleY = if (spec.id == "cinema_frame_border" || spec.id == "grid_reticle") 1.0f else 0.72f
            )
        )
        val updatedTracks = (if (hasTrack) project.tracks else project.tracks + targetTrack).map { t ->
            if (t.id == targetTrack.id) t.copy(clips = (t.clips + newClip).sortedBy { it.timelineStartUs }) else t
        }
        val updatedAssets = if (existingAsset == null) project.assets + asset else project.assets
        val baseNext = project.copy(
            tracks = updatedTracks,
            assets = updatedAssets,
            updatedAt = System.currentTimeMillis()
        )
        return baseNext.copy(durationUs = TimelineEngine.computeProjectDurationUs(baseNext)) to (targetTrack.id to newClip.id)
    }
}
