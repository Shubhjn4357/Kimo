package com.kimo.core.thumbnail

import android.content.ContentValues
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
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.kimo.core.fonts.FontCatalogRepository
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.BrandKitSpec
import com.kimo.core.model.BrandWatermarkPosition
import com.kimo.core.model.EditorProject
import com.kimo.core.model.MediaType
import com.kimo.core.model.TrackType
import com.kimo.core.rendering.SubjectCutoutMaskEngine
import com.kimo.core.timeline.TimelineEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.util.UUID
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class ThumbnailPresetSize(val label: String, val width: Int, val height: Int) {
    AUTO_VIDEO("Auto Video", 1080, 1920),
    YOUTUBE_16_9("YouTube 16:9", 1280, 720),
    REELS_9_16("Reels / Shorts", 1080, 1920),
    SOCIAL_SQUARE("Square 1:1", 1080, 1080),
    PORTRAIT_4_5("Cover 4:5", 1080, 1350),
    CUSTOM("Custom", 1280, 720)
}

enum class ThumbnailSafeZoneGuide(val label: String) {
    NONE("No Guide"),
    YOUTUBE("YouTube"),
    REELS_SHORTS("Reels / Shorts"),
    GRID_4_5("4:5 Grid")
}

data class ResolvedCoverAspect(
    val matchedPreset: ThumbnailPresetSize,
    val width: Int,
    val height: Int,
    val aspectLabel: String
) {
    val aspectRatioFloat: Float
        get() = (width.toFloat() / height.coerceAtLeast(1).toFloat()).coerceIn(0.45f, 2.25f)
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
    val fontKey: String = "plus_jakarta",
    val textColorHex: Long = 0xFFFFFFFF,
    val accentColorHex: Long = 0xFFFFB703,
    val strokeEnabled: Boolean = true,
    val shadowEnabled: Boolean = true,
    val fontBold: Boolean = true,
    val shapeKind: ThumbnailShapeKind = ThumbnailShapeKind.PILL_BADGE,
    val filterKind: ThumbnailFilterKind = ThumbnailFilterKind.NONE,
    val cropInset: Float = 0f,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val hasRealCutoutAlpha: Boolean = false
)

data class ThumbnailTemplateSpec(
    val id: String,
    val name: String,
    val bgStartHex: Long,
    val bgEndHex: Long,
    val titleSample: String,
    val badgeSample: String,
    val accentHex: Long,
    val textHex: Long,
    val fontKey: String = "space_grotesk"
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
            textHex = 0xFFFFFFFF,
            fontKey = "bebas_neue"
        ),
        ThumbnailTemplateSpec(
            id = "tech_review",
            name = "Studio Tech",
            bgStartHex = 0xFF0F2027,
            bgEndHex = 0xFF2C5364,
            titleSample = "HONEST REVIEW 2026",
            badgeSample = "PRO TESTED",
            accentHex = 0xFF00E5FF,
            textHex = 0xFFFFFFFF,
            fontKey = "space_grotesk"
        ),
        ThumbnailTemplateSpec(
            id = "cinematic_vlog",
            name = "Cinema Cover",
            bgStartHex = 0xFF1C1C24,
            bgEndHex = 0xFF3E2C36,
            titleSample = "A DAY IN KYOTO",
            badgeSample = "4K VLOG",
            accentHex = 0xFFE2955A,
            textHex = 0xFFF8F9FA,
            fontKey = "playfair_display"
        ),
        ThumbnailTemplateSpec(
            id = "clean_minimal",
            name = "Minimal Pop",
            bgStartHex = 0xFF1E293B,
            bgEndHex = 0xFF334155,
            titleSample = "3 PRO TIPS",
            badgeSample = "GUIDE",
            accentHex = 0xFF34D399,
            textHex = 0xFFFFFFFF,
            fontKey = "plus_jakarta"
        ),
        ThumbnailTemplateSpec(
            id = "spotlight_feature",
            name = "Crimson Energy",
            bgStartHex = 0xFF2B0914,
            bgEndHex = 0xFF5A1025,
            titleSample = "DON'T MISS THIS",
            badgeSample = "LIVE",
            accentHex = 0xFFFF4D6D,
            textHex = 0xFFFFFFFF,
            fontKey = "syne"
        )
    )

    /**
     * Automatically resolves the cover/thumbnail canvas dimensions & preset from the project's
     * primary video clip dimensions (accounting for 90°/270° rotation) or project aspect ratio.
     */
    fun resolveVideoAutoAspect(project: EditorProject?): ResolvedCoverAspect {
        if (project == null) {
            return ResolvedCoverAspect(
                matchedPreset = ThumbnailPresetSize.REELS_9_16,
                width = 1080,
                height = 1920,
                aspectLabel = "9:16"
            )
        }

        // 1. Inspect actual primary visual clip dimensions first so vertical/horizontal videos auto-frame accurately
        val assetMap = project.assets.associateBy { it.id }
        val primaryClip = project.tracks
            .firstOrNull { it.type.isVisualTrack && it.clips.isNotEmpty() }
            ?.clips?.firstOrNull()
        val primaryAsset = primaryClip?.let { assetMap[it.assetId] }
            ?: project.assets.firstOrNull { it.mediaType == MediaType.VIDEO || it.mediaType == MediaType.IMAGE }

        val rawW = primaryAsset?.width?.takeIf { it > 0 }
        val rawH = primaryAsset?.height?.takeIf { it > 0 }
        val rotation = ((primaryAsset?.rotation ?: 0) % 360 + 360) % 360
        val orientedW = if (rawW != null && rawH != null) {
            if (rotation == 90 || rotation == 270) rawH else rawW
        } else null
        val orientedH = if (rawW != null && rawH != null) {
            if (rotation == 90 || rotation == 270) rawW else rawH
        } else null

        // Use project aspect ratio if user explicitly changed it away from default, or derive from real video frame
        val ratio = if (project.aspectRatio != AspectRatioPreset.CUSTOM) {
            // If project aspect ratio matches video orientation or user explicitly configured it, prefer real clip when default
            val projRatio = project.aspectRatio.width.toFloat() / project.aspectRatio.height.coerceAtLeast(1).toFloat()
            if (orientedW != null && orientedH != null && project.width == 1080 && project.height == 1920 && project.aspectRatio == AspectRatioPreset.PORTRAIT_9_16) {
                orientedW.toFloat() / orientedH.toFloat()
            } else {
                projRatio
            }
        } else if (orientedW != null && orientedH != null) {
            orientedW.toFloat() / orientedH.toFloat()
        } else {
            project.width.coerceAtLeast(320).toFloat() / project.height.coerceAtLeast(320).toFloat()
        }

        return when {
            abs(ratio - (16f / 9f)) <= 0.14f -> ResolvedCoverAspect(
                matchedPreset = ThumbnailPresetSize.YOUTUBE_16_9,
                width = 1920,
                height = 1080,
                aspectLabel = "16:9"
            )
            abs(ratio - (9f / 16f)) <= 0.10f -> ResolvedCoverAspect(
                matchedPreset = ThumbnailPresetSize.REELS_9_16,
                width = 1080,
                height = 1920,
                aspectLabel = "9:16"
            )
            abs(ratio - 1f) <= 0.08f -> ResolvedCoverAspect(
                matchedPreset = ThumbnailPresetSize.SOCIAL_SQUARE,
                width = 1080,
                height = 1080,
                aspectLabel = "1:1"
            )
            abs(ratio - (4f / 5f)) <= 0.07f -> ResolvedCoverAspect(
                matchedPreset = ThumbnailPresetSize.PORTRAIT_4_5,
                width = 1080,
                height = 1350,
                aspectLabel = "4:5"
            )
            abs(ratio - (4f / 3f)) <= 0.09f -> ResolvedCoverAspect(
                matchedPreset = ThumbnailPresetSize.CUSTOM,
                width = 1440,
                height = 1080,
                aspectLabel = "4:3"
            )
            abs(ratio - (3f / 4f)) <= 0.08f -> ResolvedCoverAspect(
                matchedPreset = ThumbnailPresetSize.CUSTOM,
                width = 1080,
                height = 1440,
                aspectLabel = "3:4"
            )
            ratio > 1f -> {
                val outW = 1920
                val outH = (outW / ratio).roundToInt().coerceIn(720, 1920)
                ResolvedCoverAspect(
                    matchedPreset = ThumbnailPresetSize.CUSTOM,
                    width = outW,
                    height = outH,
                    aspectLabel = String.format(java.util.Locale.US, "%.2f:1", ratio)
                )
            }
            else -> {
                val outH = 1920
                val outW = (outH * ratio).roundToInt().coerceIn(720, 1920)
                ResolvedCoverAspect(
                    matchedPreset = ThumbnailPresetSize.CUSTOM,
                    width = outW,
                    height = outH,
                    aspectLabel = String.format(java.util.Locale.US, "1:%.2f", 1f / ratio.coerceAtLeast(0.1f))
                )
            }
        }
    }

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

    /**
     * Runs ML Kit Selfie Segmentation to extract a true transparent-background subject PNG.
     * Falls back gracefully to returning the original path with `isRealAiCutout = false` when no
     * person subject is detected (so feathered product cutouts still work cleanly).
     */
    suspend fun extractRealSubjectCutoutToFile(
        context: Context,
        sourceImagePath: String
    ): Pair<String, Boolean> = withContext(Dispatchers.Default) {
        val srcBitmap = decodeSampledBitmap(sourceImagePath, 768, 768)
            ?: return@withContext (sourceImagePath to false)
        val cutout = runCatching {
            val engine = SubjectCutoutMaskEngine(context)
            engine.extractForegroundCutout(
                source = srcBitmap,
                confidenceThreshold = 0.48f,
                edgeFeather = 0.16f
            )
        }.getOrNull()
        if (!srcBitmap.isRecycled) srcBitmap.recycle()

        if (cutout == null || !hasMeaningfulForegroundAlpha(cutout)) {
            cutout?.takeIf { !it.isRecycled }?.recycle()
            return@withContext (sourceImagePath to false)
        }

        val outDir = File(context.filesDir, "thumbnails_temp").apply { mkdirs() }
        val outFile = File(outDir, "cutout_${UUID.randomUUID().toString().take(8)}.png")
        val saved = withContext(Dispatchers.IO) {
            runCatching {
                outFile.outputStream().use { fos ->
                    cutout.compress(Bitmap.CompressFormat.PNG, 100, fos)
                }
                outFile.exists() && outFile.length() > 0L
            }.getOrDefault(false)
        }
        if (!cutout.isRecycled) cutout.recycle()
        if (saved) (outFile.absolutePath to true) else (sourceImagePath to false)
    }

    /**
     * Bakes Cover Studio title, typography, readability scrim, and optional Brand Kit watermark
     * directly onto either a captured video frame or a custom gallery cover photo at the video's
     * auto-matched aspect ratio.
     */
    suspend fun renderStyledCoverFromSource(
        context: Context,
        projectId: String,
        sourceImagePath: String,
        width: Int,
        height: Int,
        title: String,
        styleId: String,
        accentColorHex: Long,
        fontKey: String,
        brandKit: BrandKitSpec?,
        includeBrandLogo: Boolean,
        alsoSaveToGallery: Boolean = false
    ): String? = withContext(Dispatchers.Default) {
        val safeW = width.coerceIn(480, 1920)
        val safeH = height.coerceIn(480, 1920)
        val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // 1. Background cover photo (center-crop into auto-matched video frame aspect)
        val srcBmp = decodeSampledBitmap(sourceImagePath, safeW, safeH)
        if (srcBmp != null) {
            val dstRect = computeCenterCropDestRect(srcBmp.width, srcBmp.height, safeW, safeH)
            canvas.drawBitmap(srcBmp, null, dstRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            srcBmp.recycle()
        } else {
            canvas.drawColor(0xFF14171F.toInt())
        }

        val cleanTitle = title.trim()
        if (cleanTitle.isNotBlank()) {
            // 2. Subtle contrast gradient scrim for readability
            val scrim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, safeH.toFloat(),
                    intArrayOf(0x28000000, 0x18000000, 0xA8000000.toInt()),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, safeW.toFloat(), safeH.toFloat(), scrim)

            // 3. Styled Cover Title using real Brand/Catalog Typeface
            val baseTf = runCatching { FontCatalogRepository.resolveTypeface(context, fontKey) }
                .getOrDefault(Typeface.SANS_SERIF)
            val boldTf = Typeface.create(baseTf, Typeface.BOLD)
            val minEdge = minOf(safeW, safeH).toFloat()
            val accentInt = accentColorHex.toInt()
            val displayText = when (styleId) {
                "pill", "editorial", "bold_hook" -> cleanTitle.uppercase()
                else -> cleanTitle
            }
            val textSizePx = when (styleId) {
                "bold_hook" -> minEdge * 0.095f
                "editorial" -> minEdge * 0.072f
                "pill" -> minEdge * 0.056f
                else -> minEdge * 0.068f
            }

            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = boldTf
                textSize = textSizePx
                textAlign = Paint.Align.CENTER
            }
            // Fit long titles cleanly inside 86% canvas width
            val maxTextW = safeW * 0.86f
            val measured = textPaint.measureText(displayText).coerceAtLeast(1f)
            if (measured > maxTextW) {
                textPaint.textSize = (textSizePx * (maxTextW / measured)).coerceAtLeast(minEdge * 0.036f)
            }

            when (styleId) {
                "pill" -> {
                    val tw = textPaint.measureText(displayText)
                    val padX = textPaint.textSize * 0.72f
                    val padY = textPaint.textSize * 0.45f
                    val cy = safeH * 0.52f
                    val pillRect = RectF(
                        safeW / 2f - tw / 2f - padX,
                        cy - textPaint.textSize * 0.62f - padY,
                        safeW / 2f + tw / 2f + padX,
                        cy + textPaint.textSize * 0.35f + padY
                    )
                    val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentInt }
                    canvas.drawRoundRect(pillRect, pillRect.height() / 2f, pillRect.height() / 2f, pillBg)
                    textPaint.color = if (isLightColor(accentInt)) 0xFF0A0B0E.toInt() else 0xFFFFFFFF.toInt()
                    canvas.drawText(displayText, safeW / 2f, cy + textPaint.textSize * 0.16f, textPaint)
                }
                "lower_third" -> {
                    textPaint.textAlign = Paint.Align.LEFT
                    val pad = safeW * 0.08f
                    val barW = (minEdge * 0.012f).coerceAtLeast(8f)
                    val barH = textPaint.textSize * 1.28f
                    val baseY = safeH * 0.87f
                    val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentInt }
                    canvas.drawRoundRect(
                        RectF(pad, baseY - barH * 0.82f, pad + barW, baseY + barH * 0.18f),
                        barW / 2f,
                        barW / 2f,
                        barPaint
                    )
                    val shadowPaint = Paint(textPaint).apply { color = 0x99000000.toInt() }
                    canvas.drawText(displayText, pad + barW + 22f + 3f, baseY + 4f, shadowPaint)
                    textPaint.color = 0xFFFFFFFF.toInt()
                    canvas.drawText(displayText, pad + barW + 22f, baseY, textPaint)
                }
                "cinema_bar" -> {
                    val barH = safeH * 0.11f
                    val barPaint = Paint().apply { color = 0xE606080C.toInt() }
                    canvas.drawRect(0f, 0f, safeW.toFloat(), barH, barPaint)
                    canvas.drawRect(0f, safeH - barH, safeW.toFloat(), safeH.toFloat(), barPaint)
                    textPaint.letterSpacing = 0.18f
                    textPaint.color = accentInt
                    canvas.drawText(displayText, safeW / 2f, safeH - barH * 0.36f, textPaint)
                }
                "bold_hook" -> {
                    val cy = safeH * 0.78f
                    val strokePaint = Paint(textPaint).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = textPaint.textSize * 0.16f
                        strokeJoin = Paint.Join.ROUND
                        color = 0xFF090A0F.toInt()
                    }
                    canvas.drawText(displayText, safeW / 2f, cy, strokePaint)
                    textPaint.color = accentInt
                    canvas.drawText(displayText, safeW / 2f, cy, textPaint)
                }
                "editorial" -> {
                    textPaint.letterSpacing = 0.14f
                    val cy = safeH * 0.54f
                    val shadowPaint = Paint(textPaint).apply { color = 0x99000000.toInt() }
                    canvas.drawText(displayText, safeW / 2f + 4f, cy + 6f, shadowPaint)
                    textPaint.color = accentInt
                    canvas.drawText(displayText, safeW / 2f, cy, textPaint)
                }
                else -> {
                    val cy = safeH * 0.86f
                    val shadowPaint = Paint(textPaint).apply { color = 0x99000000.toInt() }
                    canvas.drawText(displayText, safeW / 2f + 3f, cy + 5f, shadowPaint)
                    textPaint.color = accentInt
                    canvas.drawText(displayText, safeW / 2f, cy, textPaint)
                }
            }
        }

        // 4. Optional Brand Kit Watermark Logo
        if (includeBrandLogo && brandKit != null && brandKit.watermarkEnabled) {
            drawBrandWatermarkOnCanvas(canvas, safeW, safeH, brandKit)
        }

        val outDir = File(context.filesDir, "project_thumbs").apply { mkdirs() }
        val outFile = File(outDir, "${projectId}_styled_cover_${System.currentTimeMillis()}.jpg")
        val saved = withContext(Dispatchers.IO) {
            runCatching {
                outFile.outputStream().use { fos ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 94, fos)
                }
                outFile.exists() && outFile.length() > 0L
            }.getOrDefault(false)
        }
        bitmap.recycle()
        if (saved && alsoSaveToGallery) {
            saveImageFileToDeviceGallery(context, outFile, "Kimo_Cover_${projectId.take(8)}")
        }
        if (saved) outFile.absolutePath else null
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
        layers: List<ThumbnailLayer>,
        bgBrightness: Float = 0f,
        bgContrast: Float = 1f,
        bgVignette: Float = 0.25f,
        brandKitWatermark: BrandKitSpec? = null,
        alsoSaveToGallery: Boolean = false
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

        // 2. Optional Background Frame Image + Grade (Filter, Brightness, Contrast, Vignette)
        if (!backgroundImagePath.isNullOrBlank()) {
            decodeSampledBitmap(backgroundImagePath, safeW, safeH)?.let { bgBmp ->
                val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    colorFilter = buildCombinedFilter(backgroundFilter, bgBrightness, bgContrast)
                }
                val dstRect = computeCenterCropDestRect(bgBmp.width, bgBmp.height, safeW, safeH)
                canvas.drawBitmap(bgBmp, null, dstRect, imgPaint)
                bgBmp.recycle()

                // Subtle contrast gradient scrim for readability
                val scrim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, safeH * 0.45f, 0f, safeH.toFloat(),
                        0x00000000, 0x88000000.toInt(),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, safeH * 0.45f, safeW.toFloat(), safeH.toFloat(), scrim)
            }
        }

        if (bgVignette > 0.02f) {
            val vignetteAlpha = (bgVignette.coerceIn(0f, 0.85f) * 215f).roundToInt().coerceIn(0, 220)
            val vigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    safeW / 2f,
                    safeH / 2f,
                    maxOf(safeW, safeH) * 0.72f,
                    intArrayOf(0x00000000, (vignetteAlpha shl 24)),
                    floatArrayOf(0.52f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, safeW.toFloat(), safeH.toFloat(), vigPaint)
        }

        // 3. Draw visible layers in back-to-front order (supports text behind cutout!)
        for (layer in layers) {
            if (!layer.visible) continue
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
                        val targetW = safeW * 0.52f
                        val aspect = bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()
                        val drawW = targetW
                        val drawH = drawW / aspect.coerceAtLeast(0.25f)
                        val rect = RectF(-drawW / 2f, -drawH / 2f, drawW / 2f, drawH / 2f)

                        if (layer.type == ThumbnailLayerType.CUTOUT_SUBJECT) {
                            if (layer.hasRealCutoutAlpha) {
                                // Real ML Kit transparent subject cutout + optional colored silhouette rim
                                if (layer.strokeEnabled) {
                                    val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                                        colorFilter = PorterDuffColorFilter(layer.accentColorHex.toInt(), PorterDuff.Mode.SRC_IN)
                                        alpha = (layer.opacity * 230f).toInt().coerceIn(0, 255)
                                    }
                                    val rimOffsets = listOf(-8f to 0f, 8f to 0f, 0f to -8f, 0f to 8f, -6f to -6f, 6f to 6f)
                                    rimOffsets.forEach { (dx, dy) ->
                                        val offsetRect = RectF(rect.left + dx, rect.top + dy, rect.right + dx, rect.bottom + dy)
                                        canvas.drawBitmap(bmp, null, offsetRect, rimPaint)
                                    }
                                }
                                canvas.drawBitmap(bmp, null, rect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                                    alpha = (layer.opacity * 255f).toInt().coerceIn(0, 255)
                                    colorFilter = buildFilter(layer.filterKind)
                                })
                            } else {
                                val cutout = createSubjectFeatheredBitmap(bmp, layer.accentColorHex.toInt(), layer.strokeEnabled)
                                canvas.drawBitmap(cutout, null, rect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                                    alpha = (layer.opacity * 255f).toInt().coerceIn(0, 255)
                                    colorFilter = buildFilter(layer.filterKind)
                                })
                                cutout.recycle()
                            }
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
                    val baseTf = runCatching { FontCatalogRepository.resolveTypeface(context, layer.fontKey) }
                        .getOrDefault(Typeface.SANS_SERIF)
                    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = layer.textColorHex.toInt()
                        textSize = textSizePx
                        typeface = Typeface.create(baseTf, Typeface.BOLD)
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
                    val baseTf = runCatching { FontCatalogRepository.resolveTypeface(context, layer.fontKey) }
                        .getOrDefault(Typeface.SANS_SERIF)
                    val tf = Typeface.create(
                        baseTf,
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

        // 4. Optional Brand Kit Watermark overlay
        if (brandKitWatermark != null && brandKitWatermark.watermarkEnabled) {
            drawBrandWatermarkOnCanvas(canvas, safeW, safeH, brandKitWatermark)
        }

        val outDir = File(context.filesDir, "project_thumbs").apply { mkdirs() }
        val suffix = if (isExportThumbnail) "export_cover" else "project_cover"
        val outFile = File(outDir, "${projectId}_${suffix}_${System.currentTimeMillis()}.jpg")
        val saved = withContext(Dispatchers.IO) {
            runCatching {
                outFile.outputStream().use { fos ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 94, fos)
                }
                outFile.exists() && outFile.length() > 0L
            }.getOrDefault(false)
        }
        bitmap.recycle()
        if (saved && alsoSaveToGallery) {
            saveImageFileToDeviceGallery(context, outFile, "Kimo_Thumbnail_${projectId.take(8)}")
        }
        if (saved) outFile.absolutePath else null
    }

    /**
     * Zero-permission MediaStore gallery export for saving HD covers/thumbnails to Pictures/Kimo Covers.
     */
    suspend fun saveImageFileToDeviceGallery(
        context: Context,
        imageFile: File,
        displayTitle: String
    ): Boolean = withContext(Dispatchers.IO) {
        if (!imageFile.exists() || imageFile.length() <= 0L) return@withContext false
        runCatching {
            val fileName = "${displayTitle}_${System.currentTimeMillis()}.jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Kimo Covers")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@runCatching false
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(imageFile).use { input -> input.copyTo(out) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            true
        }.getOrDefault(false)
    }

    private fun drawBrandWatermarkOnCanvas(
        canvas: Canvas,
        width: Int,
        height: Int,
        brandKit: BrandKitSpec
    ) {
        val logoFile = brandKit.logoAssetId?.let { File(it) }?.takeIf { it.exists() } ?: return
        val logoBmp = runCatching { BitmapFactory.decodeFile(logoFile.absolutePath) }.getOrNull() ?: return
        try {
            val minEdge = minOf(width, height).toFloat()
            val scale = brandKit.watermarkScale.coerceIn(0.6f, 1.8f)
            val sizePx = (minEdge * 0.09f * scale).coerceIn(48f, 240f)
            val margin = (minEdge * 0.035f).coerceIn(20f, 56f)
            val dst = when (brandKit.watermarkPosition) {
                BrandWatermarkPosition.TOP_LEFT -> RectF(margin, margin, margin + sizePx, margin + sizePx)
                BrandWatermarkPosition.TOP_RIGHT -> RectF(width - margin - sizePx, margin, width - margin, margin + sizePx)
                BrandWatermarkPosition.BOTTOM_LEFT -> RectF(margin, height - margin - sizePx, margin + sizePx, height - margin)
                BrandWatermarkPosition.BOTTOM_RIGHT -> RectF(width - margin - sizePx, height - margin - sizePx, width - margin, height - margin)
            }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = (brandKit.watermarkOpacity.coerceIn(0.15f, 1f) * 255f).roundToInt()
            }
            canvas.drawBitmap(logoBmp, Rect(0, 0, logoBmp.width, logoBmp.height), dst, paint)
        } finally {
            if (!logoBmp.isRecycled) logoBmp.recycle()
        }
    }

    private fun hasMeaningfulForegroundAlpha(bmp: Bitmap): Boolean {
        val stepX = (bmp.width / 24).coerceAtLeast(1)
        val stepY = (bmp.height / 24).coerceAtLeast(1)
        var opaqueCount = 0
        var total = 0
        var y = 0
        while (y < bmp.height) {
            var x = 0
            while (x < bmp.width) {
                total++
                if (android.graphics.Color.alpha(bmp.getPixel(x, y)) > 128) opaqueCount++
                x += stepX
            }
            y += stepY
        }
        return total > 0 && (opaqueCount.toFloat() / total.toFloat()) in 0.02f..0.96f
    }

    private fun isLightColor(colorInt: Int): Boolean {
        val r = android.graphics.Color.red(colorInt)
        val g = android.graphics.Color.green(colorInt)
        val b = android.graphics.Color.blue(colorInt)
        val luma = 0.299f * r + 0.587f * g + 0.114f * b
        return luma > 175f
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

    private fun buildCombinedFilter(
        kind: ThumbnailFilterKind,
        brightness: Float,
        contrast: Float
    ): ColorMatrixColorFilter? {
        val hasGrade = abs(brightness) > 0.01f || abs(contrast - 1f) > 0.01f
        if (kind == ThumbnailFilterKind.NONE && !hasGrade) return null
        val matrix = ColorMatrix()
        when (kind) {
            ThumbnailFilterKind.NONE -> Unit
            ThumbnailFilterKind.VIVID -> matrix.setSaturation(1.45f)
            ThumbnailFilterKind.WARM -> matrix.set(
                floatArrayOf(
                    1.15f, 0f, 0f, 0f, 12f,
                    0f, 1.03f, 0f, 0f, 4f,
                    0f, 0f, 0.88f, 0f, -8f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            ThumbnailFilterKind.COOL -> matrix.set(
                floatArrayOf(
                    0.90f, 0f, 0f, 0f, -6f,
                    0f, 1.04f, 0f, 0f, 4f,
                    0f, 0f, 1.18f, 0f, 14f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            ThumbnailFilterKind.BW_DRAMA -> matrix.setSaturation(0f)
        }
        if (hasGrade) {
            val c = contrast.coerceIn(0.6f, 1.55f)
            val translate = (-0.5f * c + 0.5f) * 255f + (brightness.coerceIn(-0.4f, 0.4f) * 180f)
            val gradeMatrix = ColorMatrix(
                floatArrayOf(
                    c, 0f, 0f, 0f, translate,
                    0f, c, 0f, 0f, translate,
                    0f, 0f, c, 0f, translate,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            matrix.postConcat(gradeMatrix)
        }
        return ColorMatrixColorFilter(matrix)
    }

    private fun buildFilter(kind: ThumbnailFilterKind): ColorMatrixColorFilter? =
        buildCombinedFilter(kind, brightness = 0f, contrast = 1f)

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
