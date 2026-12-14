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

    private val doodleTrackClips = project.tracks
        .filter { it.visible }
        .flatMap { it.clips }
        .filter { it.doodleSpec != null && it.doodleSpec.strokes.isNotEmpty() }

    private val motionRecipeOverlayClips = project.tracks
        .filter { it.visible && it.type != TrackType.AUDIO && it.type != TrackType.VOICEOVER }
        .flatMap { it.clips }
        .filter { !it.motionRecipeId.isNullOrBlank() }

    private val assetById = project.assets.associateBy { it.id }

    private val animatedStickerClips = project.tracks
        .filter { it.type.isOverlayVisualTrack && it.visible }
        .flatMap { it.clips }
        .filter { clip -> AnimatedOverlayRenderer.isAnimatedStickerAsset(assetById[clip.assetId]) }

    private val animatedOverlayRenderer by lazy { AnimatedOverlayRenderer() }

    private val subtitleTypeface: Typeface by lazy {
        com.kimo.core.fonts.FontCatalogRepository.resolveTypeface(context, project.subtitleStyle.fontKey)
    }

    private val brandTypeface: Typeface by lazy {
        com.kimo.core.fonts.FontCatalogRepository.resolveTypeface(context, project.brandKit.fontKey)
    }

    private val logoBitmap: Bitmap? by lazy {
        if (!project.brandKit.watermarkEnabled) null
        else project.brandKit.logoAssetId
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
        val activeDoodles = doodleTrackClips.filter { clip ->
            val end = clip.timelineStartUs + TimelineEngine.clipDurationUs(clip)
            presentationTimeUs in clip.timelineStartUs until end
        }
        val activeRecipes = motionRecipeOverlayClips.filter { clip ->
            val end = clip.timelineStartUs + TimelineEngine.clipDurationUs(clip)
            presentationTimeUs in clip.timelineStartUs until end
        }
        val activeAnimatedStickers = animatedStickerClips.filter { clip ->
            val end = clip.timelineStartUs + TimelineEngine.clipDurationUs(clip)
            presentationTimeUs in clip.timelineStartUs until end
        }

        // Quantize animation ticks to ~40ms buckets so static/steady frames skip redundant Canvas redraws
        val animBucket = presentationTimeUs / 40_000L
        val frameSecBucket = if (project.activeFrame?.isActive == true) presentationTimeUs / 1_000_000L else -1L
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
            append(if (activeDoodles.isEmpty()) "nodoodle" else "${activeDoodles.size}_$animBucket")
            append(':')
            append(if (activeRecipes.isEmpty()) "norecipe" else "${activeRecipes.size}_$animBucket")
            append(':')
            append(if (activeAnimatedStickers.isEmpty()) "noanim" else "${activeAnimatedStickers.size}_$animBucket")
            append(':')
            append(logoBitmap != null)
            append(':')
            append(project.activeFrame?.frameId?.name ?: "noframe")
            append(':')
            append(frameSecBucket)
        }

        if (signature == lastFrameSignature) {
            return frameBitmap
        }
        lastFrameSignature = signature

        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        drawBrandWatermark()
        activeAnimatedStickers.forEach { clip ->
            val asset = assetById[clip.assetId] ?: return@forEach
            animatedOverlayRenderer.drawAnimatedClipFrame(
                targetCanvas = canvas,
                canvasWidth = targetWidth.toFloat(),
                canvasHeight = targetHeight.toFloat(),
                clip = clip,
                asset = asset,
                presentationTimeUs = presentationTimeUs
            )
        }
        activeRecipes.forEach { clip ->
            val recipeId = clip.motionRecipeId ?: return@forEach
            val localUs = (presentationTimeUs - clip.timelineStartUs).coerceAtLeast(0L)
            val clipDurUs = TimelineEngine.clipDurationUs(clip).coerceAtLeast(300_000L)
            com.kimo.core.motion.MotionRecipeEngine.drawMotionRecipeToAndroidCanvas(
                canvas = canvas,
                width = targetWidth.toFloat(),
                height = targetHeight.toFloat(),
                recipeId = recipeId,
                localUs = localUs,
                clipDurationUs = clipDurUs,
                intensity = clip.motionRecipeIntensity,
                speed = clip.motionRecipeSpeed
            )
        }
        activeDoodles.forEach { clip ->
            val spec = clip.doodleSpec ?: return@forEach
            val localUs = (presentationTimeUs - clip.timelineStartUs).coerceAtLeast(0L)
            val clipDurUs = TimelineEngine.clipDurationUs(clip).coerceAtLeast(300_000L)
            com.kimo.features.studio.StudioDoodleEngine.drawAnimatedDoodleToAndroidCanvas(
                canvas = canvas,
                width = targetWidth.toFloat(),
                height = targetHeight.toFloat(),
                spec = spec,
                localUs = localUs,
                clipDurationUs = clipDurUs
            )
        }
        drawActiveTextClips(activeTexts, presentationTimeUs)
        if (subFrame != null) {
            drawSubtitleFrame(subFrame)
        }
        val activeFrame = project.activeFrame
        if (activeFrame != null && activeFrame.isActive) {
            val frameStamp = com.kimo.feature.camera.sensors.CameraLiveStampData(
                epochMillis = project.createdAt + (presentationTimeUs / 1000L).coerceAtLeast(0L),
                locationPermissionGranted = false
            )
            com.kimo.feature.camera.effects.CameraFrameBitmapRenderer.drawFrameOverlayLayer(
                canvas = canvas,
                w = targetWidth.toFloat(),
                h = targetHeight.toFloat(),
                customization = activeFrame,
                stampData = frameStamp,
                exifSummary = "${project.frameRateNumerator}fps · ${project.aspectRatio.label}"
            )
        }
        return frameBitmap
    }

    private fun drawBrandWatermark() {
        if (!project.brandKit.watermarkEnabled) return
        val logo = logoBitmap ?: return
        val minEdge = minOf(targetWidth, targetHeight).toFloat()
        val scale = project.brandKit.watermarkScale.coerceIn(0.6f, 1.8f)
        val sizePx = (minEdge * 0.085f * scale).coerceIn(36f, 240f)
        val margin = (minEdge * 0.03f).coerceIn(16f, 48f)
        val dst = when (project.brandKit.watermarkPosition) {
            com.kimo.core.model.BrandWatermarkPosition.TOP_LEFT -> RectF(
                margin,
                margin,
                margin + sizePx,
                margin + sizePx
            )
            com.kimo.core.model.BrandWatermarkPosition.TOP_RIGHT -> RectF(
                targetWidth - margin - sizePx,
                margin,
                targetWidth - margin,
                margin + sizePx
            )
            com.kimo.core.model.BrandWatermarkPosition.BOTTOM_LEFT -> RectF(
                margin,
                targetHeight - margin - sizePx,
                margin + sizePx,
                targetHeight - margin
            )
            com.kimo.core.model.BrandWatermarkPosition.BOTTOM_RIGHT -> RectF(
                targetWidth - margin - sizePx,
                targetHeight - margin - sizePx,
                targetWidth - margin,
                targetHeight - margin
            )
        }
        logoPaint.alpha = (project.brandKit.watermarkOpacity.coerceIn(0.1f, 1f) * 255f).roundToInt()
        canvas.drawBitmap(logo, Rect(0, 0, logo.width, logo.height), dst, logoPaint)
    }

    private fun drawActiveTextClips(
        clips: List<com.kimo.core.model.EditorClip>,
        presentationTimeUs: Long
    ) {
        if (clips.isEmpty()) return
        val minEdge = minOf(targetWidth, targetHeight).toFloat()

        clips.forEach { clip ->
            val labelRaw = clip.label.ifBlank { return@forEach }
            val style = clip.textStyle
            val localUs = (presentationTimeUs - clip.timelineStartUs).coerceAtLeast(0L)
            val clipDurUs = TimelineEngine.clipDurationUs(clip).coerceAtLeast(1L)
            val t = MotionCurveEvaluator.evaluateTransformAt(clip, localUs)
            val tr = com.kimo.core.motion.TimelineTransitionLibrary.evaluateClipTransitions(
                inTransition = clip.inTransition,
                outTransition = clip.outTransition,
                localUs = localUs,
                clipDurationUs = clipDurUs
            )

            val speedMul = style.motionSpeed.coerceIn(0.4f, 2.5f)
            val intensityMul = style.motionIntensity.coerceIn(0.3f, 1.8f)
            val animDurUs = (650_000f / speedMul).coerceAtLeast(180_000f)
            val effectiveLocalUs = if (style.loopMotion) {
                val loopPeriodUs = (animDurUs * 2.2f).toLong().coerceAtLeast(500_000L)
                localUs % loopPeriodUs
            } else {
                localUs
            }
            val animProgress = (effectiveLocalUs.toFloat() / animDurUs).coerceIn(0f, 1f)
            val clipProgress = (localUs.toFloat() / clipDurUs.toFloat()).coerceIn(0f, 1f)
            val wavePeriodUs = (220_000.0 / speedMul).coerceAtLeast(80_000.0)
            val waveVal = kotlin.math.sin((localUs / wavePeriodUs) * Math.PI).toFloat()
            val motionScale = when (style.motion) {
                com.kimo.core.model.TextOverlayMotion.POP_IN -> {
                    val peak = 0.12f * intensityMul
                    if (animProgress < 0.6f) (1f - 0.45f * intensityMul).coerceAtLeast(0.35f) + (animProgress / 0.6f) * (0.45f * intensityMul + peak)
                    else (1f + peak) - ((animProgress - 0.6f) / 0.4f) * peak
                }
                com.kimo.core.model.TextOverlayMotion.BOUNCE -> 1f + 0.08f * intensityMul * kotlin.math.abs(waveVal)
                com.kimo.core.model.TextOverlayMotion.ZOOM_BURST -> (1f + 0.45f * intensityMul) - (0.45f * intensityMul) * animProgress
                else -> 1f
            }
            val motionOffsetY = when (style.motion) {
                com.kimo.core.model.TextOverlayMotion.SLIDE_UP -> (1f - animProgress) * (minEdge * 0.045f * intensityMul)
                com.kimo.core.model.TextOverlayMotion.WAVE -> waveVal * (minEdge * 0.01f * intensityMul)
                com.kimo.core.model.TextOverlayMotion.BOUNCE -> -kotlin.math.abs(waveVal) * (minEdge * 0.014f * intensityMul)
                else -> 0f
            }
            val motionAlpha = when (style.motion) {
                com.kimo.core.model.TextOverlayMotion.FADE_GLOW -> (0.45f + 0.55f * kotlin.math.abs(waveVal)).coerceIn(0.4f, 1f)
                com.kimo.core.model.TextOverlayMotion.POP_IN,
                com.kimo.core.model.TextOverlayMotion.SLIDE_UP,
                com.kimo.core.model.TextOverlayMotion.SLIDE_LEFT,
                com.kimo.core.model.TextOverlayMotion.ZOOM_BURST,
                com.kimo.core.model.TextOverlayMotion.TRACKING_EXPAND -> (animProgress * 2.1f).coerceIn(0.15f, 1f)
                else -> 1f
            }

            val recipeState = clip.motionRecipeId?.let { rId ->
                com.kimo.core.motion.MotionRecipeEngine.evaluateRecipeFrame(
                    recipeId = rId,
                    progress = clipProgress,
                    intensity = clip.motionRecipeIntensity,
                    speed = clip.motionRecipeSpeed
                )
            } ?: com.kimo.core.motion.MotionRecipeFrameState.Identity

            val totalAlpha = (t.opacity * tr.alpha * motionAlpha * recipeState.alpha).coerceIn(0f, 1f)
            val alphaInt = (totalAlpha * 255f).roundToInt()
            if (alphaInt <= 2) return@forEach

            val rawText = if (style.uppercase) labelRaw.uppercase() else labelRaw
            val displayText = if (style.motion == com.kimo.core.model.TextOverlayMotion.TYPEWRITER ||
                (recipeState.revealFraction < 0.99f && clip.motionRecipeId == "recipe_02_typewriter_pulse")
            ) {
                val frac = minOf(animProgress, recipeState.revealFraction)
                val visibleChars = (rawText.length * frac).roundToInt().coerceIn(1, rawText.length.coerceAtLeast(1))
                rawText.take(visibleChars)
            } else {
                rawText
            }
            if (displayText.isBlank()) return@forEach

            val baseSizePx = (minEdge * (style.fontSizeSp.coerceIn(12f, 56f) / 360f)).coerceIn(20f, 148f)
            val tfStyle = when {
                style.bold && style.italic -> Typeface.BOLD_ITALIC
                style.bold -> Typeface.BOLD
                style.italic -> Typeface.ITALIC
                else -> Typeface.NORMAL
            }
            val clipBaseTypeface = com.kimo.core.fonts.FontCatalogRepository.resolveTypeface(
                context = context,
                fontKey = style.fontKey.ifBlank { project.brandKit.fontKey }
            )
            val resolvedTypeface = Typeface.create(clipBaseTypeface, tfStyle)
            textPaint.typeface = resolvedTypeface
            textPaint.textSize = baseSizePx
            textPaint.letterSpacing = (style.letterSpacingSp / 24f).coerceIn(-0.08f, 0.45f)

            strokePaint.typeface = resolvedTypeface
            strokePaint.textSize = baseSizePx
            strokePaint.letterSpacing = textPaint.letterSpacing

            val words = displayText.split(Regex("\\s+")).filter { it.isNotEmpty() }
            val activeWordIdx = if (words.size > 1) {
                (clipProgress * words.size).toInt().coerceIn(0, words.lastIndex)
            } else -1

            val maxTextW = targetWidth * 0.86f
            val wrappedLines = wrapWordsWithIndices(words, textPaint, maxTextW)
            val fm = textPaint.fontMetrics
            val lineHeight = (fm.descent - fm.ascent) * 1.16f
            val maxLineW = wrappedLines.maxOfOrNull { line ->
                textPaint.measureText(line.joinToString(" ") { it.second })
            } ?: textPaint.measureText(displayText)
            val blockH = (wrappedLines.size.coerceAtLeast(1) * lineHeight)

            val padX = baseSizePx * 0.52f
            val padY = baseSizePx * 0.28f
            val boxW = maxLineW + padX * 2f
            val boxH = blockH + padY * 2f

            val cx = targetWidth * 0.5f + ((t.translateX + tr.translateXFraction + recipeState.translateXFraction) * targetWidth)
            val cy = targetHeight * 0.5f + ((t.translateY + tr.translateYFraction + recipeState.translateYFraction) * targetHeight) + motionOffsetY

            canvas.save()
            canvas.translate(cx, cy)
            canvas.rotate(t.rotationDegrees + tr.rotationDegrees + recipeState.rotationDegrees)
            canvas.scale(
                (t.scaleX * tr.scaleX * motionScale * recipeState.scaleX).coerceIn(0.2f, 4f),
                (t.scaleY * tr.scaleY * motionScale * recipeState.scaleY).coerceIn(0.2f, 4f)
            )

            val box = RectF(-boxW / 2f, -boxH / 2f, boxW / 2f, boxH / 2f)
            val cornerPx = (style.cornerRadiusDp / 24f) * baseSizePx
            val bgAlphaInt = (style.backgroundAlpha.coerceIn(0f, 1f) * totalAlpha * 255f).roundToInt()
            if (bgAlphaInt > 4) {
                val bgRgb = style.backgroundColorHex.toInt()
                pillPaint.color = Color.argb(bgAlphaInt, Color.red(bgRgb), Color.green(bgRgb), Color.blue(bgRgb))
                canvas.drawRoundRect(box, cornerPx, cornerPx, pillPaint)
            }

            if (style.shadowEnabled || style.motion == com.kimo.core.model.TextOverlayMotion.FADE_GLOW) {
                val shRgb = if (style.motion == com.kimo.core.model.TextOverlayMotion.FADE_GLOW) {
                    style.accentColorHex.toInt()
                } else {
                    style.shadowColorHex.toInt()
                }
                val blurPx = ((style.shadowBlurRadius / 24f) * baseSizePx).coerceIn(2f, 36f)
                textPaint.setShadowLayer(
                    blurPx,
                    0f,
                    2f,
                    Color.argb(alphaInt, Color.red(shRgb), Color.green(shRgb), Color.blue(shRgb))
                )
            } else {
                textPaint.clearShadowLayer()
            }

            val outlineRgb = style.outlineColorHex.toInt()
            strokePaint.color = Color.argb(alphaInt, Color.red(outlineRgb), Color.green(outlineRgb), Color.blue(outlineRgb))
            strokePaint.strokeWidth = ((style.outlineWidthDp / 24f) * baseSizePx * 2.2f).coerceIn(1.5f, 18f)

            val textRgb = style.textColorHex.toInt()
            val accentRgb = style.accentColorHex.toInt()
            val activeRgb = style.activeColorHex.toInt()
            val spaceW = textPaint.measureText(" ")
            var cursorY = -boxH / 2f + padY - fm.ascent

            wrappedLines.forEach { lineWords ->
                val lineText = lineWords.joinToString(" ") { it.second }
                val lineW = textPaint.measureText(lineText)
                var cursorX = when (style.alignment) {
                    "left" -> -boxW / 2f + padX
                    "right" -> boxW / 2f - padX - lineW
                    else -> -lineW / 2f
                }
                lineWords.forEachIndexed { idxInLine, (globalIdx, word) ->
                    val wordColor = when {
                        words.size > 1 && globalIdx == activeWordIdx &&
                            (style.activeColorHex and 0x00FFFFFFL) != (style.textColorHex and 0x00FFFFFFL) -> activeRgb
                        words.size > 1 && globalIdx == words.lastIndex &&
                            (style.accentColorHex and 0x00FFFFFFL) != (style.textColorHex and 0x00FFFFFFL) -> accentRgb
                        else -> textRgb
                    }
                    textPaint.color = Color.argb(alphaInt, Color.red(wordColor), Color.green(wordColor), Color.blue(wordColor))
                    if (style.outlineEnabled && style.outlineWidthDp > 0.2f) {
                        canvas.drawText(word, cursorX, cursorY, strokePaint)
                    }
                    canvas.drawText(word, cursorX, cursorY, textPaint)
                    cursorX += textPaint.measureText(word)
                    if (idxInLine < lineWords.lastIndex) cursorX += spaceW
                }
                cursorY += lineHeight
            }
            textPaint.clearShadowLayer()
            textPaint.letterSpacing = 0f
            strokePaint.letterSpacing = 0f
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

        val anchorY = (style.verticalPosition.coerceIn(0.10f, 0.92f) + frame.translateYFraction) * targetHeight
        val anchorX = style.horizontalPosition.coerceIn(0.12f, 0.88f) * targetWidth
        val cx = anchorX.coerceIn(pillW / 2f + 12f, (targetWidth - pillW / 2f - 12f).coerceAtLeast(pillW / 2f + 12f))
        val cy = anchorY.coerceIn(pillH / 2f + 16f, (targetHeight - pillH / 2f - 16f).coerceAtLeast(pillH / 2f + 16f))

        canvas.save()
        canvas.translate(cx, cy)
        if (kotlin.math.abs(style.rotationDegrees) > 0.1f) {
            canvas.rotate(style.rotationDegrees.coerceIn(-45f, 45f))
        }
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
        animatedOverlayRenderer.release()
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
            val hasDoodles = project.tracks.any { it.visible && it.clips.any { c -> c.doodleSpec != null && c.doodleSpec.strokes.isNotEmpty() } }
            val hasMotionRecipes = project.tracks.any { it.visible && it.clips.any { c -> !c.motionRecipeId.isNullOrBlank() } }
            val assetMap = project.assets.associateBy { it.id }
            val hasAnimatedStickers = project.tracks.any { track ->
                track.type.isOverlayVisualTrack && track.visible && track.clips.any { c ->
                    AnimatedOverlayRenderer.isAnimatedStickerAsset(assetMap[c.assetId])
                }
            }
            val hasLogo = project.brandKit.watermarkEnabled &&
                project.brandKit.logoAssetId?.let { File(it).exists() } == true
            val hasActiveFrame = project.activeFrame?.isActive == true
            if (!hasSubtitles && !hasTextClips && !hasDoodles && !hasMotionRecipes && !hasAnimatedStickers && !hasLogo && !hasActiveFrame) return null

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
