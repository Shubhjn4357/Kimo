package com.kimo.core.rendering

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import androidx.annotation.OptIn
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import com.kimo.core.model.EditorProject
import com.kimo.core.model.TrackType
import com.kimo.core.motion.MotionCurveEvaluator
import com.kimo.core.subtitles.SubtitleStyleEngine
import com.kimo.core.timeline.TimelineEngine
import com.kimo.core.translation.SubtitleDisplayMode
import java.io.File
import kotlin.math.roundToInt

/**
 * Hardware-accelerated Media3 BitmapOverlay compositing timed styled subtitles (including karaoke
 * word highlight & stacked bilingual lines), TrackType.TEXT overlays, and Brand Kit watermark
 * into exported MP4 frames with preview parity.
 */
@OptIn(UnstableApi::class)
class SubtitleBurnInOverlay(
    private val context: Context,
    private val project: EditorProject,
    private val displayMode: SubtitleDisplayMode,
    private val targetWidth: Int,
    private val targetHeight: Int
) : BitmapOverlay() {

    private val subtitleTrackVisible: Boolean =
        project.tracks.firstOrNull { it.type == TrackType.SUBTITLE }?.visible ?: true

    private val textTrackClips = project.tracks
        .filter { it.type == TrackType.TEXT && it.visible }
        .flatMap { it.clips }

    private val subtitleTypeface: Typeface by lazy {
        runCatching {
            ResourcesCompat.getFont(
                context,
                SubtitleStyleEngine.resolveFontResId(project.subtitleStyle.fontKey)
            )
        }.getOrNull() ?: Typeface.DEFAULT_BOLD
    }

    private val brandTypeface: Typeface by lazy {
        runCatching {
            ResourcesCompat.getFont(
                context,
                SubtitleStyleEngine.resolveFontResId(project.brandKit.fontKey)
            )
        }.getOrNull() ?: Typeface.DEFAULT_BOLD
    }

    private val logoBitmap: Bitmap? by lazy {
        project.brandKit.logoAssetId
            ?.let { File(it) }
            ?.takeIf { it.exists() }
            ?.let { file -> runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() }
    }

    private val overlayScale: Float = run {
        val maxEdge = maxOf(targetWidth, targetHeight).coerceAtLeast(320)
        if (maxEdge > 960) 960f / maxEdge.toFloat() else 1f
    }
    private val renderWidth: Int = (targetWidth * overlayScale).roundToInt().coerceAtLeast(320)
    private val renderHeight: Int = (targetHeight * overlayScale).roundToInt().coerceAtLeast(320)

    private val frameBitmap: Bitmap = Bitmap.createBitmap(
        renderWidth,
        renderHeight,
        Bitmap.Config.ARGB_8888
    )
    private val canvas = Canvas(frameBitmap).apply {
        scale(overlayScale, overlayScale)
    }
    private var lastFrameSignature: String? = null

    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.LEFT
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        textAlign = Paint.Align.LEFT
    }
    private val logoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val activeSubtitle = if (project.subtitleStyle.burnInOnExport && subtitleTrackVisible) {
            SubtitleStyleEngine.resolveActiveCue(project.subtitles, presentationTimeUs)
        } else {
            null
        }
        val activeTexts = textTrackClips.filter { clip ->
            val end = clip.timelineStartUs + TimelineEngine.clipDurationUs(clip)
            presentationTimeUs in clip.timelineStartUs until end
        }

        // Quantize animation ticks to ~40ms buckets so static/steady frames skip redundant Canvas redraws
        val animBucket = presentationTimeUs / 40_000L
        val subFrame = activeSubtitle?.let {
            SubtitleStyleEngine.evaluateRenderFrame(it, presentationTimeUs, project.subtitleStyle, displayMode)
        }
        val signature = buildString {
            append(activeSubtitle?.id ?: "none")
            append(':')
            append(subFrame?.activeWordIndex ?: -1)
            append(':')
            append(((subFrame?.alpha ?: 0f) * 20f).roundToInt())
            append(':')
            append(if (activeTexts.isEmpty()) "notext" else "${activeTexts.size}_$animBucket")
            append(':')
            append(logoBitmap != null)
        }

        if (signature == lastFrameSignature) {
            return frameBitmap
        }
        lastFrameSignature = signature

        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        drawBrandWatermark()
        drawActiveTextClips(activeTexts, presentationTimeUs)
        if (subFrame != null) {
            drawSubtitleFrame(subFrame)
        }
        return frameBitmap
    }

    private fun drawBrandWatermark() {
        val logo = logoBitmap ?: return
        val minEdge = minOf(targetWidth, targetHeight).toFloat()
        val sizePx = (minEdge * 0.085f).coerceIn(48f, 140f)
        val margin = (minEdge * 0.03f).coerceIn(16f, 48f)
        val dst = RectF(
            targetWidth - margin - sizePx,
            margin,
            targetWidth - margin,
            margin + sizePx
        )
        logoPaint.alpha = (project.brandKit.watermarkOpacity.coerceIn(0.1f, 1f) * 255f).roundToInt()
        canvas.drawBitmap(logo, Rect(0, 0, logo.width, logo.height), dst, logoPaint)
    }

    private fun drawActiveTextClips(
        clips: List<com.kimo.core.model.EditorClip>,
        presentationTimeUs: Long
    ) {
        if (clips.isEmpty()) return
        val minEdge = minOf(targetWidth, targetHeight).toFloat()
        val baseSizePx = (minEdge * 0.052f).coerceIn(28f, 92f)

        clips.forEach { clip ->
            val localUs = (presentationTimeUs - clip.timelineStartUs).coerceAtLeast(0L)
            val t = MotionCurveEvaluator.evaluateTransformAt(clip, localUs)
            val alphaInt = (t.opacity.coerceIn(0f, 1f) * 255f).roundToInt()
            if (alphaInt <= 2) return@forEach

            val cx = targetWidth * 0.5f + (t.translateX * targetWidth)
            val cy = targetHeight * 0.5f + (t.translateY * targetHeight)

            textPaint.typeface = Typeface.create(brandTypeface, Typeface.BOLD)
            textPaint.textSize = baseSizePx
            textPaint.color = Color.WHITE
            textPaint.alpha = alphaInt

            val label = clip.label.ifBlank { return@forEach }
            val textWidth = textPaint.measureText(label)
            val fm = textPaint.fontMetrics
            val textHeight = fm.descent - fm.ascent
            val padX = baseSizePx * 0.55f
            val padY = baseSizePx * 0.30f

            canvas.save()
            canvas.translate(cx, cy)
            canvas.rotate(t.rotationDegrees)
            canvas.scale(t.scaleX.coerceIn(0.2f, 4f), t.scaleY.coerceIn(0.2f, 4f))

            val box = RectF(
                -(textWidth / 2f + padX),
                -(textHeight / 2f + padY),
                textWidth / 2f + padX,
                textHeight / 2f + padY
            )
            pillPaint.color = Color.argb((alphaInt * 0.68f).roundToInt(), 11, 13, 18)
            canvas.drawRoundRect(box, baseSizePx * 0.35f, baseSizePx * 0.35f, pillPaint)

            val baseline = -(fm.ascent + fm.descent) / 2f
            canvas.drawText(label, -textWidth / 2f, baseline, textPaint)
            canvas.restore()
        }
    }

    private fun drawSubtitleFrame(frame: com.kimo.core.subtitles.SubtitleRenderFrame) {
        val style = project.subtitleStyle
        val minEdge = minOf(targetWidth, targetHeight).toFloat()
        val primarySizePx = (minEdge * (style.fontSizeSp.coerceIn(10f, 36f) / 360f)).coerceAtLeast(12f)
        val secondarySizePx = (primarySizePx * 0.80f).coerceAtLeast(10f)
        val maxTextWidth = targetWidth * 0.84f
        val alphaFactor = frame.alpha.coerceIn(0f, 1f)
        val alphaInt = (alphaFactor * 255f).roundToInt()
        if (alphaInt <= 2) return

        val boldTypeface = Typeface.create(subtitleTypeface, Typeface.BOLD)
        textPaint.typeface = boldTypeface
        textPaint.textSize = primarySizePx

        // Wrap primary words into lines while preserving word index for karaoke highlight
        val wrappedPrimaryLines = wrapWordsWithIndices(frame.primaryWords, textPaint, maxTextWidth)
        val primaryFm = textPaint.fontMetrics
        val primaryLineHeight = (primaryFm.descent - primaryFm.ascent) * 1.16f

        textPaint.textSize = secondarySizePx
        val wrappedSecondaryLines = frame.secondaryLine?.let { sec ->
            wrapWordsWithIndices(sec.split(Regex("\\s+")).filter { it.isNotBlank() }, textPaint, maxTextWidth)
        }.orEmpty()
        val secondaryFm = textPaint.fontMetrics
        val secondaryLineHeight = (secondaryFm.descent - secondaryFm.ascent) * 1.16f

        val primaryBlockH = wrappedPrimaryLines.size * primaryLineHeight
        val secondaryBlockH = if (wrappedSecondaryLines.isNotEmpty()) {
            (primarySizePx * 0.25f) + (wrappedSecondaryLines.size * secondaryLineHeight)
        } else {
            0f
        }

        // Compute tight bounding width across all wrapped lines
        textPaint.textSize = primarySizePx
        val maxPrimaryW = wrappedPrimaryLines.maxOfOrNull { line ->
            textPaint.measureText(line.joinToString(" ") { it.second })
        } ?: 0f
        textPaint.textSize = secondarySizePx
        val maxSecondaryW = wrappedSecondaryLines.maxOfOrNull { line ->
            textPaint.measureText(line.joinToString(" ") { it.second })
        } ?: 0f

        val contentW = maxOf(maxPrimaryW, maxSecondaryW).coerceAtMost(maxTextWidth)
        val padX = primarySizePx * 0.65f
        val padY = primarySizePx * 0.40f
        val pillW = contentW + padX * 2f
        val pillH = primaryBlockH + secondaryBlockH + padY * 2f

        val anchorY = (style.verticalPosition.coerceIn(0.12f, 0.90f) + frame.translateYFraction) * targetHeight
        val cx = targetWidth * 0.5f
        val cy = anchorY.coerceIn(pillH / 2f + 16f, targetHeight - pillH / 2f - 16f)

        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(frame.scale, frame.scale)

        val pillRect = RectF(-pillW / 2f, -pillH / 2f, pillW / 2f, pillH / 2f)
        val radius = primarySizePx * 0.45f
        val bgAlpha = (style.backgroundAlpha.coerceIn(0f, 1f) * alphaFactor * 255f).roundToInt()
        if (bgAlpha > 4) {
            val bgRgb = style.backgroundColorHex.toInt()
            pillPaint.color = Color.argb(bgAlpha, Color.red(bgRgb), Color.green(bgRgb), Color.blue(bgRgb))
            canvas.drawRoundRect(pillRect, radius, radius, pillPaint)
        }

        if (style.templateId == "brand_kit") {
            val accentRgb = style.accentColorHex.toInt()
            borderPaint.color = Color.argb((alphaInt * 0.72f).roundToInt(), Color.red(accentRgb), Color.green(accentRgb), Color.blue(accentRgb))
            borderPaint.strokeWidth = (primarySizePx * 0.08f).coerceAtLeast(2f)
            canvas.drawRoundRect(pillRect, radius, radius, borderPaint)
        }

        val textRgb = style.textColorHex.toInt()
        val accentRgb = style.accentColorHex.toInt()
        val strokeRgb = style.strokeColorHex.toInt()
        val glowRgb = style.glowColorHex.toInt()
        var cursorY = -pillH / 2f + padY - primaryFm.ascent

        // Draw Primary Lines with per-word karaoke accent, rounded word box pill (Hormozi), stroke & glow
        textPaint.textSize = primarySizePx
        strokePaint.typeface = boldTypeface
        strokePaint.textSize = primarySizePx
        strokePaint.strokeWidth = (primarySizePx * 0.14f).coerceAtLeast(3f)
        strokePaint.color = Color.argb(alphaInt, Color.red(strokeRgb), Color.green(strokeRgb), Color.blue(strokeRgb))
        if (style.glowEnabled) {
            textPaint.setShadowLayer(
                (primarySizePx * 0.36f).coerceAtLeast(6f),
                0f,
                0f,
                Color.argb(alphaInt, Color.red(glowRgb), Color.green(glowRgb), Color.blue(glowRgb))
            )
        } else {
            textPaint.clearShadowLayer()
        }

        val spaceW = textPaint.measureText(" ")
        wrappedPrimaryLines.forEach { lineWords ->
            val lineText = lineWords.joinToString(" ") { it.second }
            val lineW = textPaint.measureText(lineText)
            var cursorX = -lineW / 2f
            lineWords.forEachIndexed { idxInLine, (globalWordIdx, word) ->
                val wordW = textPaint.measureText(word)
                val isHighlighted = globalWordIdx == frame.activeWordIndex
                val boxColor = style.wordHighlightBoxColorHex
                if (isHighlighted && boxColor != null) {
                    val boxRgb = boxColor.toInt()
                    pillPaint.color = Color.argb(alphaInt, Color.red(boxRgb), Color.green(boxRgb), Color.blue(boxRgb))
                    val hPad = primarySizePx * 0.22f
                    val wordBox = RectF(
                        cursorX - hPad,
                        cursorY + primaryFm.ascent - primarySizePx * 0.06f,
                        cursorX + wordW + hPad,
                        cursorY + primaryFm.descent + primarySizePx * 0.08f
                    )
                    canvas.drawRoundRect(wordBox, primarySizePx * 0.24f, primarySizePx * 0.24f, pillPaint)
                }
                val wordColor = if (isHighlighted && boxColor == null) accentRgb else textRgb
                textPaint.color = Color.argb(alphaInt, Color.red(wordColor), Color.green(wordColor), Color.blue(wordColor))
                if (style.strokeEnabled) {
                    canvas.drawText(word, cursorX, cursorY, strokePaint)
                }
                canvas.drawText(word, cursorX, cursorY, textPaint)
                cursorX += wordW
                if (idxInLine < lineWords.lastIndex) cursorX += spaceW
            }
            cursorY += primaryLineHeight
        }

        // Draw Bilingual Secondary Line (if present)
        if (wrappedSecondaryLines.isNotEmpty()) {
            cursorY += primarySizePx * 0.12f
            textPaint.textSize = secondarySizePx
            strokePaint.textSize = secondarySizePx
            strokePaint.strokeWidth = (secondarySizePx * 0.13f).coerceAtLeast(2.5f)
            textPaint.color = Color.argb(alphaInt, Color.red(accentRgb), Color.green(accentRgb), Color.blue(accentRgb))

            wrappedSecondaryLines.forEach { lineWords ->
                val lineText = lineWords.joinToString(" ") { it.second }
                val lineW = textPaint.measureText(lineText)
                val startX = -lineW / 2f
                if (style.strokeEnabled) {
                    canvas.drawText(lineText, startX, cursorY, strokePaint)
                }
                canvas.drawText(lineText, startX, cursorY, textPaint)
                cursorY += secondaryLineHeight
            }
        }
        textPaint.clearShadowLayer()

        canvas.restore()
    }

    private fun wrapWordsWithIndices(
        words: List<String>,
        paint: Paint,
        maxWidth: Float
    ): List<List<Pair<Int, String>>> {
        if (words.isEmpty()) return emptyList()
        val lines = mutableListOf<MutableList<Pair<Int, String>>>()
        var current = mutableListOf<Pair<Int, String>>()
        words.forEachIndexed { idx, word ->
            val candidate = if (current.isEmpty()) word else current.joinToString(" ") { it.second } + " " + word
            if (current.isNotEmpty() && paint.measureText(candidate) > maxWidth) {
                lines.add(current)
                current = mutableListOf(idx to word)
            } else {
                current.add(idx to word)
            }
        }
        if (current.isNotEmpty()) lines.add(current)
        return lines
    }

    override fun release() {
        super.release()
        if (!frameBitmap.isRecycled) {
            frameBitmap.recycle()
        }
        logoBitmap?.let { bmp ->
            if (!bmp.isRecycled) bmp.recycle()
        }
    }

    companion object {
        fun createBurnInOverlayEffect(
            context: Context,
            project: EditorProject,
            displayMode: SubtitleDisplayMode,
            targetWidth: Int,
            targetHeight: Int
        ): OverlayEffect? {
            val subtitleVisible = project.tracks.firstOrNull { it.type == TrackType.SUBTITLE }?.visible ?: true
            val hasSubtitles = project.subtitleStyle.burnInOnExport && subtitleVisible && project.subtitles.isNotEmpty()
            val hasTextClips = project.tracks.any { it.type == TrackType.TEXT && it.visible && it.clips.isNotEmpty() }
            val hasLogo = project.brandKit.logoAssetId?.let { File(it).exists() } == true
            if (!hasSubtitles && !hasTextClips && !hasLogo) return null

            val overlay = SubtitleBurnInOverlay(
                context = context,
                project = project,
                displayMode = displayMode,
                targetWidth = targetWidth,
                targetHeight = targetHeight
            )
            return OverlayEffect(listOf(overlay))
        }
    }
}
