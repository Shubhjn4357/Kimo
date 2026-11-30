package com.kimo.core.thumbnail

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.kimo.core.model.EditorProject
import com.kimo.core.model.MediaType
import com.kimo.core.model.TrackType
import com.kimo.core.timeline.TimelineEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin

enum class ThumbnailPresetSize(val label: String, val width: Int, val height: Int) {
    YOUTUBE_16_9("YouTube 16:9", 1280, 720),
    REELS_9_16("Reels / Shorts", 1080, 1920),
    SOCIAL_SQUARE("Square 1:1", 1080, 1080),
    PORTRAIT_4_5("Cover 4:5", 1080, 1350),
    CUSTOM("Custom", 1280, 720)
}

enum class ThumbnailLayerType(val label: String) {
    IMAGE("Image"),
    CUTOUT_SUBJECT("Cutout"),
    TEXT("Text"),
    SHAPE("Shape"),
    STICKER("Badge")
}

enum class ThumbnailShapeKind(val label: String) {
    PILL_BADGE("Pill Tag"),
    ARROW_RIGHT("Pointer"),
    STARBURST("Burst"),
    SPOTLIGHT_RING("Spotlight")
}

enum class ThumbnailFilterKind(val label: String) {
    NONE("Original"),
    VIVID("Vivid"),
    WARM("Warm Glow"),
    COOL("Studio Cool"),
    BW_DRAMA("Noir")
}

data class ThumbnailLayer(
    val id: String = "tl_${UUID.randomUUID().toString().take(8)}",
    val type: ThumbnailLayerType,
    val label: String,
    val normX: Float = 0.5f,
    val normY: Float = 0.5f,
    val scale: Float = 1.0f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1.0f,
    val imagePath: String? = null,
    val text: String = "",
    val textColorHex: Long = 0xFFFFFFFF,
    val accentColorHex: Long = 0xFFFFB703,
    val strokeEnabled: Boolean = true,
    val shadowEnabled: Boolean = true,
    val fontBold: Boolean = true,
    val shapeKind: ThumbnailShapeKind = ThumbnailShapeKind.PILL_BADGE,
    val filterKind: ThumbnailFilterKind = ThumbnailFilterKind.NONE,
    val cropInset: Float = 0f
)

data class ThumbnailTemplateSpec(
    val id: String,
    val name: String,
    val bgStartHex: Long,
    val bgEndHex: Long,
    val titleSample: String,
    val badgeSample: String,
    val accentHex: Long,
    val textHex: Long
)

object ThumbnailStudioEngine {

    val templates: List<ThumbnailTemplateSpec> = listOf(
        ThumbnailTemplateSpec(
            id = "viral_reaction",
            name = "Bold Hook",
            bgStartHex = 0xFF141E30,
            bgEndHex = 0xFF243B55,
            titleSample = "THIS CHANGED EVERYTHING",
            badgeSample = "MUST WATCH",
            accentHex = 0xFFFFB703,
            textHex = 0xFFFFFFFF
        ),
        ThumbnailTemplateSpec(
            id = "tech_review",
            name = "Studio Tech",
            bgStartHex = 0xFF0F2027,
            bgEndHex = 0xFF2C5364,
            titleSample = "HONEST REVIEW 2026",
            badgeSample = "PRO TESTED",
            accentHex = 0xFF00E5FF,
            textHex = 0xFFFFFFFF
        ),
        ThumbnailTemplateSpec(
            id = "cinematic_vlog",
            name = "Cinema Cover",
            bgStartHex = 0xFF1C1C24,
            bgEndHex = 0xFF3E2C36,
            titleSample = "A DAY IN KYOTO",
            badgeSample = "4K VLOG",
            accentHex = 0xFFE2955A,
            textHex = 0xFFF8F9FA
        ),
        ThumbnailTemplateSpec(
            id = "clean_minimal",
            name = "Minimal Pop",
            bgStartHex = 0xFF1E293B,
            bgEndHex = 0xFF334155,
            titleSample = "3 PRO TIPS",
            badgeSample = "GUIDE",
            accentHex = 0xFF34D399,
            textHex = 0xFFFFFFFF
        ),
        ThumbnailTemplateSpec(
            id = "spotlight_feature",
            name = "Crimson Energy",
            bgStartHex = 0xFF2B0914,
            bgEndHex = 0xFF5A1025,
            titleSample = "DON'T MISS THIS",
            badgeSample = "LIVE",
            accentHex = 0xFFFF4D6D,
            textHex = 0xFFFFFFFF
        )
    )

    suspend fun captureTimelineFrameToFile(
        context: Context,
        project: EditorProject,
        playheadUs: Long
    ): String? = withContext(Dispatchers.IO) {
        val assetMap = project.assets.associateBy { it.id }
        val videoTrack = project.tracks.firstOrNull { it.type == TrackType.VIDEO }
        val clip = videoTrack?.clips?.firstOrNull { c ->
            val end = c.timelineStartUs + TimelineEngine.clipDurationUs(c)
            playheadUs in c.timelineStartUs..end
        } ?: videoTrack?.clips?.firstOrNull()

        val asset = clip?.let { assetMap[it.assetId] }
            ?: project.assets.firstOrNull { it.mediaType == MediaType.VIDEO || it.mediaType == MediaType.IMAGE }
            ?: return@withContext null

        val outDir = File(context.filesDir, "thumbnails_temp").apply { mkdirs() }
        val outFile = File(outDir, "frame_${project.id}_${System.currentTimeMillis()}.jpg")

        if (asset.mediaType == MediaType.IMAGE) {
            val src = asset.localPath?.let { File(it) }?.takeIf { it.exists() }
            if (src != null) {
                src.copyTo(outFile, overwrite = true)
                return@withContext outFile.absolutePath
            }
            return@withContext runCatching {
                context.contentResolver.openInputStream(Uri.parse(asset.uri))?.use { input ->
                    outFile.outputStream().use { output -> input.copyTo(output) }
                }
                if (outFile.exists() && outFile.length() > 0L) outFile.absolutePath else null
            }.getOrNull()
        }

        val retriever = MediaMetadataRetriever()
        val ok = runCatching {
            val localFile = asset.localPath?.let { File(it) }?.takeIf { it.exists() }
            if (localFile != null) {
                retriever.setDataSource(localFile.absolutePath)
            } else {
                retriever.setDataSource(context, Uri.parse(asset.uri))
            }
            val sourceUs = if (clip != null) {
                val offset = (playheadUs - clip.timelineStartUs).coerceAtLeast(0L)
                (clip.sourceStartUs + (offset * clip.speed).toLong()).coerceIn(
                    clip.sourceStartUs,
                    clip.sourceEndUs.coerceAtLeast(clip.sourceStartUs + 1_000L)
                )
            } else {
                playheadUs.coerceAtLeast(500_000L)
            }
            val bmp = retriever.getFrameAtTime(sourceUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
                ?: return@runCatching false
            outFile.outputStream().use { fos ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 92, fos)
            }
            bmp.recycle()
            true
        }.getOrDefault(false)
        runCatching { retriever.release() }
        if (ok && outFile.exists()) outFile.absolutePath else null
    }

    suspend fun importUserImageToTempFile(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val outDir = File(context.filesDir, "thumbnails_temp").apply { mkdirs() }
            val outFile = File(outDir, "img_${UUID.randomUUID().toString().take(8)}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output -> input.copyTo(output) }
            }
            if (outFile.exists() && outFile.length() > 0L) outFile.absolutePath else null
        }.getOrNull()
    }

    suspend fun renderAndSaveThumbnail(
        context: Context,
        projectId: String,
        isExportThumbnail: Boolean,
        width: Int,
        height: Int,
        bgStartHex: Long,
        bgEndHex: Long,
        backgroundImagePath: String?,
        backgroundFilter: ThumbnailFilterKind,
        layers: List<ThumbnailLayer>
    ): String? = withContext(Dispatchers.Default) {
        val safeW = width.coerceIn(320, 2160)
        val safeH = height.coerceIn(320, 2160)
        val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // 1. Background gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                safeW.toFloat(),
                safeH.toFloat(),
                bgStartHex.toInt(),
                bgEndHex.toInt(),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, safeW.toFloat(), safeH.toFloat(), bgPaint)

        // 2. Optional Background Frame Image
        if (!backgroundImagePath.isNullOrBlank()) {
            decodeSampledBitmap(backgroundImagePath, safeW, safeH)?.let { bgBmp ->
                val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    colorFilter = buildFilter(backgroundFilter)
                }
                val dstRect = computeCenterCropDestRect(bgBmp.width, bgBmp.height, safeW, safeH)
                canvas.drawBitmap(bgBmp, null, dstRect, imgPaint)
                bgBmp.recycle()

                // Subtle contrast gradient scrim for readability
                val scrim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, safeH * 0.45f, 0f, safeH.toFloat(),
                        0x00000000, 0x99000000.toInt(),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, safeH * 0.45f, safeW.toFloat(), safeH.toFloat(), scrim)
            }
        }

        // 3. Draw layers in back-to-front order
        for (layer in layers) {
            val cx = layer.normX.coerceIn(0f, 1f) * safeW
            val cy = layer.normY.coerceIn(0f, 1f) * safeH
            canvas.save()
            canvas.translate(cx, cy)
            canvas.rotate(layer.rotationDeg)
            canvas.scale(layer.scale, layer.scale)

            when (layer.type) {
                ThumbnailLayerType.IMAGE, ThumbnailLayerType.CUTOUT_SUBJECT -> {
                    val bmp = layer.imagePath?.let { decodeSampledBitmap(it, safeW / 2, safeH / 2) }
                    if (bmp != null) {
                        val targetW = safeW * 0.48f
                        val aspect = bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()
                        val drawW = targetW
                        val drawH = drawW / aspect.coerceAtLeast(0.25f)
                        val rect = RectF(-drawW / 2f, -drawH / 2f, drawW / 2f, drawH / 2f)

                        if (layer.type == ThumbnailLayerType.CUTOUT_SUBJECT) {
                            val cutout = createSubjectFeatheredBitmap(bmp, layer.accentColorHex.toInt(), layer.strokeEnabled)
                            canvas.drawBitmap(cutout, null, rect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                                alpha = (layer.opacity * 255f).toInt().coerceIn(0, 255)
                                colorFilter = buildFilter(layer.filterKind)
                            })
                            cutout.recycle()
                        } else {
                            val crop = layer.cropInset.coerceIn(0f, 0.35f)
                            val srcRect = Rect(
                                (bmp.width * crop).toInt(),
                                (bmp.height * crop).toInt(),
                                (bmp.width * (1f - crop)).toInt().coerceAtLeast(1),
                                (bmp.height * (1f - crop)).toInt().coerceAtLeast(1)
                            )
                            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                                alpha = (layer.opacity * 255f).toInt().coerceIn(0, 255)
                                colorFilter = buildFilter(layer.filterKind)
                            }
                            canvas.drawBitmap(bmp, srcRect, rect, paint)
                            if (layer.strokeEnabled) {
                                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    style = Paint.Style.STROKE
                                    strokeWidth = 6f
                                    color = layer.accentColorHex.toInt()
                                }
                                canvas.drawRoundRect(rect, 18f, 18f, borderPaint)
                            }
                        }
                        bmp.recycle()
                    }
                }

                ThumbnailLayerType.SHAPE -> {
                    val sizeRef = minOf(safeW, safeH) * 0.22f
                    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = layer.accentColorHex.toInt()
                        alpha = (layer.opacity * 255f).toInt().coerceIn(0, 255)
                    }
                    when (layer.shapeKind) {
                        ThumbnailShapeKind.PILL_BADGE -> {
                            val rect = RectF(-sizeRef * 1.1f, -sizeRef * 0.34f, sizeRef * 1.1f, sizeRef * 0.34f)
                            canvas.drawRoundRect(rect, sizeRef * 0.34f, sizeRef * 0.34f, fillPaint)
                        }
                        ThumbnailShapeKind.ARROW_RIGHT -> {
                            val path = Path().apply {
                                moveTo(-sizeRef, -sizeRef * 0.22f)
                                lineTo(sizeRef * 0.2f, -sizeRef * 0.22f)
                                lineTo(sizeRef * 0.2f, -sizeRef * 0.55f)
                                lineTo(sizeRef, 0f)
                                lineTo(sizeRef * 0.2f, sizeRef * 0.55f)
                                lineTo(sizeRef * 0.2f, sizeRef * 0.22f)
                                lineTo(-sizeRef, sizeRef * 0.22f)
                                close()
                            }
                            canvas.drawPath(path, fillPaint)
                        }
                        ThumbnailShapeKind.STARBURST -> {
                            val path = Path()
                            val spikes = 12
                            for (i in 0 until spikes * 2) {
                                val r = if (i % 2 == 0) sizeRef else sizeRef * 0.54f
                                val a = i * Math.PI / spikes
                                val px = (cos(a) * r).toFloat()
                                val py = (sin(a) * r).toFloat()
                                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                            }
                            path.close()
                            canvas.drawPath(path, fillPaint)
                        }
                        ThumbnailShapeKind.SPOTLIGHT_RING -> {
                            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                style = Paint.Style.STROKE
                                strokeWidth = sizeRef * 0.14f
                                color = layer.accentColorHex.toInt()
                                alpha = (layer.opacity * 255f).toInt().coerceIn(0, 255)
                            }
                            canvas.drawCircle(0f, 0f, sizeRef * 0.72f, ringPaint)
                        }
                    }
                }

                ThumbnailLayerType.STICKER -> {
                    val label = layer.text.ifBlank { "HOT" }
                    val textSizePx = minOf(safeW, safeH) * 0.055f
                    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = layer.textColorHex.toInt()
                        textSize = textSizePx
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        textAlign = Paint.Align.CENTER
                    }
                    val textW = textPaint.measureText(label)
                    val padX = textSizePx * 0.85f
                    val padY = textSizePx * 0.55f
                    val pillRect = RectF(
                        -textW / 2f - padX,
                        -textSizePx / 2f - padY,
                        textW / 2f + padX,
                        textSizePx / 2f + padY
                    )
                    val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = layer.accentColorHex.toInt()
                        alpha = (layer.opacity * 255f).toInt().coerceIn(0, 255)
                    }
                    canvas.drawRoundRect(pillRect, pillRect.height() / 2f, pillRect.height() / 2f, bg)
                    canvas.drawText(label, 0f, textSizePx * 0.34f, textPaint)
                }

                ThumbnailLayerType.TEXT -> {
                    val label = layer.text.ifBlank { "TITLE" }
                    val textSizePx = minOf(safeW, safeH) * 0.105f
                    val tf = Typeface.create(
                        Typeface.SANS_SERIF,
                        if (layer.fontBold) Typeface.BOLD else Typeface.NORMAL
                    )
                    if (layer.shadowEnabled) {
                        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = 0xAA000000.toInt()
                            textSize = textSizePx
                            typeface = tf
                            textAlign = Paint.Align.CENTER
                        }
                        canvas.drawText(label, 5f, 7f, shadowPaint)
                    }
                    if (layer.strokeEnabled) {
                        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            style = Paint.Style.STROKE
                            strokeWidth = textSizePx * 0.13f
                            strokeJoin = Paint.Join.ROUND
                            color = 0xFF0A0A0E.toInt()
                            textSize = textSizePx
                            typeface = tf
                            textAlign = Paint.Align.CENTER
                        }
                        canvas.drawText(label, 0f, 0f, strokePaint)
                    }
                    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = layer.textColorHex.toInt()
                        alpha = (layer.opacity * 255f).toInt().coerceIn(0, 255)
                        textSize = textSizePx
                        typeface = tf
                        textAlign = Paint.Align.CENTER
                    }
                    canvas.drawText(label, 0f, 0f, fillPaint)
                }
            }
            canvas.restore()
        }

        val outDir = File(context.filesDir, "project_thumbs").apply { mkdirs() }
        val suffix = if (isExportThumbnail) "export_cover" else "project_cover"
        val outFile = File(outDir, "${projectId}_${suffix}_${System.currentTimeMillis()}.jpg")
        withContext(Dispatchers.IO) {
            outFile.outputStream().use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, fos)
            }
        }
        bitmap.recycle()
        if (outFile.exists()) outFile.absolutePath else null
    }

    private fun createSubjectFeatheredBitmap(
        src: Bitmap,
        outlineColor: Int,
        drawOutline: Boolean
    ): Bitmap {
        val w = src.width
        val h = src.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = RectF(w * 0.06f, h * 0.04f, w * 0.94f, h * 0.98f)
        if (drawOutline) {
            val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = outlineColor
                style = Paint.Style.FILL
            }
            val outer = RectF(rect.left - 8f, rect.top - 8f, rect.right + 8f, rect.bottom + 8f)
            canvas.drawOval(outer, haloPaint)
        }
        val layerId = canvas.saveLayer(0f, 0f, w.toFloat(), h.toFloat(), null)
        canvas.drawOval(rect, maskPaint)
        maskPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(src, 0f, 0f, maskPaint)
        canvas.restoreToCount(layerId)
        return out
    }

    private fun buildFilter(kind: ThumbnailFilterKind): ColorMatrixColorFilter? {
        return when (kind) {
            ThumbnailFilterKind.NONE -> null
            ThumbnailFilterKind.VIVID -> ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.45f) })
            ThumbnailFilterKind.WARM -> ColorMatrixColorFilter(
                ColorMatrix(
                    floatArrayOf(
                        1.15f, 0f, 0f, 0f, 12f,
                        0f, 1.03f, 0f, 0f, 4f,
                        0f, 0f, 0.88f, 0f, -8f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            ThumbnailFilterKind.COOL -> ColorMatrixColorFilter(
                ColorMatrix(
                    floatArrayOf(
                        0.90f, 0f, 0f, 0f, -6f,
                        0f, 1.04f, 0f, 0f, 4f,
                        0f, 0f, 1.18f, 0f, 14f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            ThumbnailFilterKind.BW_DRAMA -> ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        }
    }

    private fun computeCenterCropDestRect(srcW: Int, srcH: Int, dstW: Int, dstH: Int): RectF {
        val srcRatio = srcW.toFloat() / srcH.coerceAtLeast(1)
        val dstRatio = dstW.toFloat() / dstH.coerceAtLeast(1)
        return if (srcRatio > dstRatio) {
            val scaledW = dstH * srcRatio
            val left = (dstW - scaledW) / 2f
            RectF(left, 0f, left + scaledW, dstH.toFloat())
        } else {
            val scaledH = dstW / srcRatio
            val top = (dstH - scaledH) / 2f
            RectF(0f, top, dstW.toFloat(), top + scaledH)
        }
    }

    private fun decodeSampledBitmap(path: String, reqW: Int, reqH: Int): Bitmap? {
        val file = File(path)
        if (!file.exists()) return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        var sample = 1
        while (opts.outWidth / sample > reqW * 2 && opts.outHeight / sample > reqH * 2) {
            sample *= 2
        }
        return BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample }
        )
    }
}
