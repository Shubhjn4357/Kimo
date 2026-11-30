package com.kimo.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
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
    val heightPx: Int = 512
)

/**
 * Generates crisp, offline transparent-background ARGB_8888 PNG graphic overlays and stickers
 * cached under filesDir/graphics/ so overlays render identically in live Canvas & Media3 Transformer export.
 */
object LocalStickerGraphicPack {

    val builtInGraphics: List<StickerGraphicSpec> = listOf(
        StickerGraphicSpec(
            id = "lower_third_pill",
            title = "Lower Third",
            subtitle = "Clean pill bar",
            trackType = TrackType.GRAPHIC,
            accentHex = 0xFF6750A4.toInt(),
            widthPx = 768,
            heightPx = 220
        ),
        StickerGraphicSpec(
            id = "subscribe_callout",
            title = "Follow Badge",
            subtitle = "Creator callout",
            trackType = TrackType.STICKER,
            accentHex = 0xFFE63946.toInt(),
            widthPx = 640,
            heightPx = 220
        ),
        StickerGraphicSpec(
            id = "star_burst",
            title = "Star Burst",
            subtitle = "Highlight spark",
            trackType = TrackType.STICKER,
            accentHex = 0xFFFFB703.toInt(),
            widthPx = 512,
            heightPx = 512
        ),
        StickerGraphicSpec(
            id = "pointer_arrow",
            title = "Focus Arrow",
            subtitle = "Callout pointer",
            trackType = TrackType.STICKER,
            accentHex = 0xFF00B4D8.toInt(),
            widthPx = 512,
            heightPx = 512
        ),
        StickerGraphicSpec(
            id = "rec_live_badge",
            title = "REC Live",
            subtitle = "Camera HUD pill",
            trackType = TrackType.GRAPHIC,
            accentHex = 0xFFD90429.toInt(),
            widthPx = 460,
            heightPx = 180
        ),
        StickerGraphicSpec(
            id = "cinema_frame_border",
            title = "Cinema Frame",
            subtitle = "Corner viewfinder",
            trackType = TrackType.GRAPHIC,
            accentHex = 0xFFF8F9FA.toInt(),
            widthPx = 720,
            heightPx = 720
        )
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
                val rect = RectF(16f, 20f, w - 16f, h - 20f)
                canvas.drawRoundRect(rect, h * 0.42f, h * 0.42f, paint)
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
            "star_burst" -> {
                paint.style = Paint.Style.FILL
                paint.color = spec.accentHex
                val cx = w / 2f
                val cy = h / 2f
                val outerR = w * 0.44f
                val innerR = w * 0.21f
                val path = Path()
                val pts = 16
                for (i in 0 until pts) {
                    val r = if (i % 2 == 0) outerR else innerR
                    val angle = Math.toRadians((i * 360.0 / pts) - 90.0)
                    val x = cx + (r * cos(angle)).toFloat()
                    val y = cy + (r * sin(angle)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                canvas.drawPath(path, paint)
            }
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
            "rec_live_badge" -> {
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(215, 18, 18, 22)
                canvas.drawRoundRect(RectF(16f, 20f, w - 16f, h - 20f), 42f, 42f, paint)
                paint.color = spec.accentHex
                canvas.drawCircle(h * 0.48f, h * 0.5f, h * 0.18f, paint)
                paint.color = Color.WHITE
                paint.textSize = h * 0.38f
                paint.isFakeBoldText = true
                canvas.drawText("REC", h * 0.82f, h * 0.64f, paint)
            }
            else -> {
                // Cinema corner viewfinder frame (transparent interior)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 22f
                paint.strokeCap = Paint.Cap.SQUARE
                paint.color = spec.accentHex
                val m = 42f
                val corner = w * 0.18f
                // Top-left
                canvas.drawLine(m, m, m + corner, m, paint)
                canvas.drawLine(m, m, m, m + corner, paint)
                // Top-right
                canvas.drawLine(w - m - corner, m, w - m, m, paint)
                canvas.drawLine(w - m, m, w - m, m + corner, paint)
                // Bottom-left
                canvas.drawLine(m, h - m, m + corner, h - m, paint)
                canvas.drawLine(m, h - m - corner, m, h - m, paint)
                // Bottom-right
                canvas.drawLine(w - m - corner, h - m, w - m, h - m, paint)
                canvas.drawLine(w - m, h - m - corner, w - m, h - m, paint)
            }
        }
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
                scaleX = if (spec.id == "cinema_frame_border") 1.0f else 0.72f,
                scaleY = if (spec.id == "cinema_frame_border") 1.0f else 0.72f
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
