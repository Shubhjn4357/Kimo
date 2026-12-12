package com.kimo.core.rendering

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.res.ResourcesCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.kimo.R
import com.kimo.core.ai.GeminiGatewayOutcome
import com.kimo.core.ai.KimoGeminiGateway
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.DepthTypographySpec
import com.kimo.core.model.EditorProject
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.timeline.TimelineEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.roundToInt

private const val THUMB_TAG = "AiThumbnailGen"

data class AiGeneratedCoverResult(
    val filePath: String,
    val bestFrameUs: Long,
    val headline: String,
    val kicker: String,
    val savedToGallery: Boolean,
    val scoreSummary: String
)

private data class ScoredFrameCandidate(
    val bitmap: Bitmap,
    val timelineUs: Long,
    val sourceUs: Long,
    val asset: MediaAsset,
    val score: Double,
    val hasFace: Boolean
)

/**
 * Automated AI Thumbnail & Cover Generator:
 * 1. Scans candidate frames across the timeline using local sharpness (Laplacian variance),
 *    luminance balance, and ML Kit Face Detection (expression & centered framing).
 * 2. Optionally asks Gemini (via Firebase AI Logic) to craft a punchy editorial cover headline/kicker.
 * 3. Composites a crisp high-res PNG cover with Layer 1 (hero frame + cinematic vignette),
 *    Layer 2 (behind-subject editorial typography), and Layer 3 (ML Kit foreground subject cutout).
 */
class AiThumbnailGenerator(
    private val context: Context,
    private val cutoutMaskEngine: SubjectCutoutMaskEngine,
    private val geminiGateway: KimoGeminiGateway
) {
    private val faceDetector by lazy {
        val opts = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .build()
        FaceDetection.getClient(opts)
    }

    suspend fun generateCover(
        project: EditorProject,
        customHeadline: String? = null,
        useGeminiHeadline: Boolean = true,
        saveToGallery: Boolean = false,
        onStatusUpdate: (String) -> Unit = {}
    ): AiGeneratedCoverResult? = withContext(Dispatchers.Default) {
        val flattened = TimelineEngine.flattenCompoundClipsForPlaybackAndExport(project)
        val assetMap = flattened.assets.associateBy { it.id }
        val visualClips = flattened.tracks
            .filter { it.type.isVisualTrack && it.visible }
            .flatMap { it.clips }
            .filter { clip -> assetMap[clip.assetId]?.mediaType != MediaType.AUDIO }

        if (visualClips.isEmpty()) return@withContext null

        onStatusUpdate("Scoring sharpest expressive frames…")
        val candidates = mutableListOf<ScoredFrameCandidate>()
        val totalDurationUs = flattened.durationUs.coerceAtLeast(1_000_000L)
        val sampleCount = 6

        for (i in 0 until sampleCount) {
            val frac = if (sampleCount == 1) 0.25f else (0.08f + 0.84f * (i.toFloat() / (sampleCount - 1)))
            val targetTimelineUs = (totalDurationUs * frac).toLong()
            val clip = visualClips.firstOrNull { c ->
                val endUs = c.timelineStartUs + TimelineEngine.clipDurationUs(c)
                targetTimelineUs in c.timelineStartUs..endUs
            } ?: visualClips[i % visualClips.size]
            val asset = assetMap[clip.assetId] ?: continue
            val localSourceUs = (clip.sourceStartUs + ((targetTimelineUs - clip.timelineStartUs).coerceAtLeast(0L) * clip.speed).toLong())
                .coerceAtLeast(0L)

            val sampled = decodeSampleFrame(asset, localSourceUs, maxEdge = 640) ?: continue
            val (score, hasFace) = scoreFrame(sampled)
            candidates += ScoredFrameCandidate(
                bitmap = sampled,
                timelineUs = targetTimelineUs,
                sourceUs = localSourceUs,
                asset = asset,
                score = score,
                hasFace = hasFace
            )
        }

        val winner = candidates.maxByOrNull { it.score } ?: return@withContext null
        candidates.forEach { if (it !== winner && !it.bitmap.isRecycled) it.bitmap.recycle() }

        // Resolve editorial typography spec (optionally enhanced by Gemini)
        var coverSpec = project.depthTypography
        val preferredTitle = customHeadline?.trim().takeUnless { it.isNullOrBlank() }
            ?: project.coverTitle.trim().takeUnless { it.isBlank() }
            ?: coverSpec.headline.trim().takeUnless { it.isBlank() }

        if (useGeminiHeadline && preferredTitle == null) {
            onStatusUpdate("Gemini crafting editorial cover hook…")
            val transcriptHint = project.subtitles.take(8).joinToString(" ") { it.originalText }
            val topicNotes = buildString {
                append(project.name)
                if (transcriptHint.isNotBlank()) {
                    append(". ")
                    append(transcriptHint)
                }
            }
            val outcome = runCatching {
                geminiGateway.styleBehindSubjectTypography(
                    topicOrNotes = topicNotes,
                    currentHeadline = coverSpec.headline,
                    previewFrame = winner.bitmap,
                    onStatusUpdate = onStatusUpdate
                )
            }.getOrNull()
            if (outcome is GeminiGatewayOutcome.Success) {
                val ai = outcome.data
                coverSpec = coverSpec.copy(
                    enabled = true,
                    headline = ai.headline.ifBlank { project.name.uppercase() },
                    kicker = ai.kicker,
                    fontId = ai.fontId.ifBlank { coverSpec.fontId },
                    primaryColorHex = parseHexColorLong(ai.primaryColorHex, coverSpec.primaryColorHex),
                    accentColorHex = parseHexColorLong(ai.accentColorHex, coverSpec.accentColorHex),
                    gradientStyleId = if (coverSpec.gradientStyleId == "solid") "cyber" else coverSpec.gradientStyleId,
                    glowEnabled = true
                )
            }
        }

        val finalHeadline = (preferredTitle ?: coverSpec.headline.ifBlank { project.name }).trim().take(36)
        val finalKicker = coverSpec.kicker.ifBlank { "KIMO CUT" }.trim().take(24)
        val activeSpec = coverSpec.copy(
            enabled = true,
            headline = finalHeadline,
            kicker = finalKicker
        )

        onStatusUpdate("Extracting subject cutout & compositing HD cover…")
        val hiResHero = decodeSampleFrame(winner.asset, winner.sourceUs, maxEdge = 1440) ?: winner.bitmap
        val preferredPath = winner.asset.proxyPath?.takeIf { File(it).exists() } ?: winner.asset.localPath
        val foregroundCutout = cutoutMaskEngine.extractForegroundCutoutBlocking(
            uriString = winner.asset.uri,
            localPath = preferredPath,
            isImage = winner.asset.mediaType == MediaType.IMAGE,
            timestampUs = winner.sourceUs,
            confidenceThreshold = activeSpec.confidenceThreshold,
            edgeFeather = activeSpec.edgeFeather,
            maxDimension = 768
        )

        val (outW, outH) = when (project.aspectRatio) {
            AspectRatioPreset.LANDSCAPE_16_9 -> 1920 to 1080
            AspectRatioPreset.LANDSCAPE_4_3 -> 1440 to 1080
            AspectRatioPreset.SQUARE_1_1 -> 1080 to 1080
            AspectRatioPreset.SOCIAL_4_5 -> 1080 to 1350
            AspectRatioPreset.PORTRAIT_3_4 -> 1080 to 1440
            AspectRatioPreset.PORTRAIT_9_16 -> 1080 to 1920
            AspectRatioPreset.CUSTOM -> project.width.coerceIn(720, 1920) to project.height.coerceIn(720, 1920)
        }

        val composite = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(composite)
        val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        // Layer 1: Hero video frame (center-crop) + subtle readability vignette
        drawCenterCrop(canvas, hiResHero, outW, outH, bitmapPaint)
        val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, outH.toFloat(),
                intArrayOf(
                    Color.argb(95, 0, 0, 0),
                    Color.argb(18, 0, 0, 0),
                    Color.argb(145, 0, 0, 0)
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), vignettePaint)

        // Layer 2: Bold behind-subject editorial typography
        drawEditorialHeadline(canvas, activeSpec, outW, outH)

        // Layer 3: ML Kit foreground subject cutout placed OVER the headline
        if (foregroundCutout != null && !foregroundCutout.isRecycled) {
            drawCenterCrop(canvas, foregroundCutout, outW, outH, bitmapPaint)
        }

        val coversDir = File(context.filesDir, "covers").apply { mkdirs() }
        val outFile = File(coversDir, "ai_cover_${project.id}_${System.currentTimeMillis()}.png")
        withContext(Dispatchers.IO) {
            FileOutputStream(outFile).use { fos ->
                composite.compress(Bitmap.CompressFormat.PNG, 96, fos)
            }
        }

        val gallerySaved = if (saveToGallery) {
            saveCoverImageToGallery(outFile.absolutePath, "${project.name}_cover")
        } else false

        if (hiResHero !== winner.bitmap && !hiResHero.isRecycled) hiResHero.recycle()
        if (!winner.bitmap.isRecycled) winner.bitmap.recycle()
        if (!composite.isRecycled) composite.recycle()

        val scoreSummary = if (winner.hasFace) {
            "Best expressive face frame (${String.format("%.1fs", winner.timelineUs / 1_000_000f)})"
        } else {
            "Sharpest hero frame (${String.format("%.1fs", winner.timelineUs / 1_000_000f)})"
        }

        AiGeneratedCoverResult(
            filePath = outFile.absolutePath,
            bestFrameUs = winner.timelineUs,
            headline = finalHeadline,
            kicker = finalKicker,
            savedToGallery = gallerySaved,
            scoreSummary = scoreSummary
        )
    }

    suspend fun saveCoverImageToGallery(imagePath: String, titlePrefix: String): Boolean =
        withContext(Dispatchers.IO) {
            val file = File(imagePath)
            if (!file.exists()) return@withContext false
            val cleanName = titlePrefix.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "kimo_cover" }
            val fileName = "${cleanName}_${System.currentTimeMillis()}.png"
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(
                            MediaStore.Images.Media.RELATIVE_PATH,
                            "${Environment.DIRECTORY_PICTURES}/Kimo Editor"
                        )
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching false
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(file).use { input -> input.copyTo(out) }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                    resolver.update(uri, done, null, null)
                }
                true
            }.onFailure { err ->
                Log.w(THUMB_TAG, "Failed saving cover to gallery", err)
            }.getOrDefault(false)
        }

    private suspend fun scoreFrame(bitmap: Bitmap): Pair<Double, Boolean> {
        val sharpness = computeSharpnessAndContrast(bitmap)
        var faceBonus = 0.0
        var hasFace = false
        try {
            val faces = faceDetector.process(InputImage.fromBitmap(bitmap, 0)).await()
            if (faces.isNotEmpty()) {
                hasFace = true
                val primary = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }!!
                val smile = (primary.smilingProbability ?: 0.4f).toDouble()
                val eyesOpen = (((primary.leftEyeOpenProbability ?: 0.7f) + (primary.rightEyeOpenProbability ?: 0.7f)) * 0.5).coerceIn(0.0, 1.0)
                val centerDist = abs((primary.boundingBox.centerX().toDouble() / bitmap.width.coerceAtLeast(1)) - 0.5)
                faceBonus = 42.0 + smile * 28.0 + eyesOpen * 16.0 - centerDist * 20.0
            }
        } catch (_: Exception) {
            // Fall back cleanly to sharpness + contrast score
        }
        return (sharpness + faceBonus) to hasFace
    }

    private fun computeSharpnessAndContrast(bitmap: Bitmap): Double {
        val step = (minOf(bitmap.width, bitmap.height) / 48).coerceAtLeast(4)
        var gradSum = 0.0
        var lumSum = 0.0
        var count = 0
        var y = step
        while (y < bitmap.height - step) {
            var x = step
            while (x < bitmap.width - step) {
                val c = bitmap.getPixel(x, y)
                val r = bitmap.getPixel(x + step, y)
                val b = bitmap.getPixel(x, y + step)
                val lum = luma(c)
                gradSum += abs(lum - luma(r)) + abs(lum - luma(b))
                lumSum += lum
                count++
                x += step
            }
            y += step
        }
        if (count == 0) return 0.0
        val avgGrad = gradSum / count
        val avgLum = lumSum / count
        val exposurePenalty = abs(avgLum - 128.0) * 0.18
        return (avgGrad * 1.4 - exposurePenalty).coerceAtLeast(0.0)
    }

    private fun luma(argb: Int): Double {
        val r = Color.red(argb)
        val g = Color.green(argb)
        val b = Color.blue(argb)
        return 0.299 * r + 0.587 * g + 0.114 * b
    }

    private fun decodeSampleFrame(asset: MediaAsset, sourceUs: Long, maxEdge: Int): Bitmap? {
        val preferredPath = asset.proxyPath?.takeIf { File(it).exists() } ?: asset.localPath
        if (asset.mediaType == MediaType.IMAGE) {
            return runCatching {
                val raw = when {
                    !preferredPath.isNullOrBlank() && File(preferredPath).exists() ->
                        BitmapFactory.decodeFile(preferredPath)
                    asset.uri.isNotBlank() ->
                        context.contentResolver.openInputStream(Uri.parse(asset.uri))?.use {
                            BitmapFactory.decodeStream(it)
                        }
                    else -> null
                } ?: return@runCatching null
                scaleDownIfNeeded(raw, maxEdge)
            }.getOrNull()
        }
        val retriever = MediaMetadataRetriever()
        return try {
            when {
                !preferredPath.isNullOrBlank() && File(preferredPath).exists() ->
                    retriever.setDataSource(preferredPath)
                asset.uri.isNotBlank() ->
                    retriever.setDataSource(context, Uri.parse(asset.uri))
                else -> return null
            }
            val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    sourceUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    maxEdge,
                    maxEdge
                )
            } else {
                retriever.getFrameAtTime(sourceUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
            frame?.let { scaleDownIfNeeded(it, maxEdge) }
        } catch (e: Exception) {
            Log.w(THUMB_TAG, "Frame decode failed at $sourceUs", e)
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun scaleDownIfNeeded(src: Bitmap, maxEdge: Int): Bitmap {
        val maxDim = maxOf(src.width, src.height)
        if (maxDim <= maxEdge) return src
        val scale = maxEdge.toFloat() / maxDim.toFloat()
        val w = (src.width * scale).roundToInt().coerceAtLeast(1)
        val h = (src.height * scale).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(src, w, h, true)
        if (scaled !== src && !src.isRecycled) src.recycle()
        return scaled
    }

    private fun drawCenterCrop(canvas: Canvas, src: Bitmap, dstW: Int, dstH: Int, paint: Paint) {
        val srcW = src.width.toFloat().coerceAtLeast(1f)
        val srcH = src.height.toFloat().coerceAtLeast(1f)
        val scale = maxOf(dstW / srcW, dstH / srcH)
        val cropW = dstW / scale
        val cropH = dstH / scale
        val left = ((srcW - cropW) / 2f).roundToInt().coerceIn(0, src.width - 1)
        val top = ((srcH - cropH) / 2f).roundToInt().coerceIn(0, src.height - 1)
        val right = (left + cropW).roundToInt().coerceIn(left + 1, src.width)
        val bottom = (top + cropH).roundToInt().coerceIn(top + 1, src.height)
        canvas.drawBitmap(src, Rect(left, top, right, bottom), RectF(0f, 0f, dstW.toFloat(), dstH.toFloat()), paint)
    }

    private fun drawEditorialHeadline(canvas: Canvas, spec: DepthTypographySpec, w: Int, h: Int) {
        val wf = w.toFloat()
        val hf = h.toFloat()
        val resId = when (spec.fontId.lowercase()) {
            "anton" -> R.font.anton
            "oswald" -> R.font.oswald
            "syne" -> R.font.syne
            "playfair_display" -> R.font.playfair_display
            "bebas_neue" -> R.font.bebas_neue
            "instrument_serif" -> R.font.instrument_serif
            "space_grotesk" -> R.font.space_grotesk
            else -> R.font.anton
        }
        val tf = runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull()
            ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)

        val baseTextPx = (wf * 0.21f * spec.scaleFactor.coerceIn(0.7f, 1.5f)).coerceIn(wf * 0.10f, wf * 0.30f)
        val kickerPx = (baseTextPx * 0.22f).coerceIn(22f, baseTextPx * 0.28f)
        val centerX = wf * spec.horizontalBias.coerceIn(0.18f, 0.82f)
        val centerY = hf * spec.verticalBias.coerceIn(0.16f, 0.78f)

        val primaryArgb = spec.primaryColorHex.toInt()
        val accentArgb = spec.accentColorHex.toInt()
        val gradColors = when (spec.gradientStyleId.lowercase()) {
            "sunset" -> intArrayOf(0xFFFFE082.toInt(), 0xFFFF8A65.toInt(), 0xFFEC4899.toInt())
            "cyber" -> intArrayOf(0xFFE0F2FE.toInt(), 0xFF38BDF8.toInt(), 0xFFA855F7.toInt())
            "gold" -> intArrayOf(0xFFFFFBEB.toInt(), 0xFFFDE047.toInt(), 0xFFD97706.toInt())
            "solid" -> intArrayOf(primaryArgb, primaryArgb)
            else -> intArrayOf(primaryArgb, accentArgb)
        }

        val headlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = tf
            textSize = baseTextPx
            letterSpacing = spec.letterSpacingEm.coerceIn(0f, 0.2f)
            shader = LinearGradient(
                0f, centerY - baseTextPx, 0f, centerY + baseTextPx,
                gradColors, null, Shader.TileMode.CLAMP
            )
            setShadowLayer(28f, 0f, 8f, Color.argb(165, 0, 0, 0))
        }
        val kickerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = kickerPx
            letterSpacing = 0.24f
            color = accentArgb
            setShadowLayer(12f, 0f, 4f, Color.argb(160, 0, 0, 0))
        }

        val words = spec.headline.trim().uppercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val lines = if (words.size >= 3) {
            val mid = (words.size + 1) / 2
            listOf(words.take(mid).joinToString(" "), words.drop(mid).joinToString(" "))
        } else {
            listOf(spec.headline.trim().uppercase())
        }

        canvas.save()
        canvas.translate(centerX, centerY)
        canvas.rotate(spec.rotationDegrees)
        val lineHeight = baseTextPx * 0.96f
        var drawY = -(lineHeight * lines.size) / 2f + baseTextPx * 0.78f
        if (spec.kicker.isNotBlank()) {
            canvas.drawText(spec.kicker.trim().uppercase(), 0f, drawY - baseTextPx * 0.92f, kickerPaint)
        }
        lines.forEach { line ->
            canvas.drawText(line, 0f, drawY, headlinePaint)
            drawY += lineHeight
        }
        canvas.restore()
    }

    private fun parseHexColorLong(hex: String, fallback: Long): Long {
        val cleaned = hex.trim().removePrefix("#").removePrefix("0x").removePrefix("0X")
        return when (cleaned.length) {
            6 -> cleaned.toLongOrNull(16)?.or(0xFF000000L) ?: fallback
            8 -> cleaned.toLongOrNull(16) ?: fallback
            else -> fallback
        }
    }
}
