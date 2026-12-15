package com.kimo.core.rendering

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.annotation.OptIn
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import com.kimo.R
import com.kimo.core.model.DepthRevealAnimation
import com.kimo.core.model.DepthTypographySpec
import com.kimo.core.model.EditorProject
import com.kimo.core.model.MediaType
import com.kimo.core.timeline.TimelineEngine
import java.io.File
import kotlin.math.roundToInt

/**
 * Hardware-accelerated Media3 [BitmapOverlay] that bakes Layer 2 (animated behind-subject
 * editorial typography) AND Layer 3 (ML Kit foreground subject alpha cutout) directly into
 * exported MP4 frames with parity to the live Studio preview.
 */
@OptIn(UnstableApi::class)
class DepthTypographyBurnInOverlay(
    private val context: Context,
    private val project: EditorProject,
    private val cutoutMaskEngine: SubjectCutoutMaskEngine,
    private val targetWidth: Int,
    private val targetHeight: Int
) : BitmapOverlay() {

    private val spec: DepthTypographySpec = project.depthTypography
    private val flattenedProject: EditorProject =
        TimelineEngine.flattenCompoundClipsForPlaybackAndExport(project)
    private val assetMap = flattenedProject.assets.associateBy { it.id }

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

    private val headlineTypeface: Typeface by lazy {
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
        runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull()
            ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    private val headlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = headlineTypeface
    }
    private val kickerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    private val cutoutPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private var lastFrameSignature: String? = null

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val activeWindow = spec.enabled &&
            spec.headline.isNotBlank() &&
            presentationTimeUs in spec.startUs..spec.endUs

        if (!activeWindow) {
            if (lastFrameSignature != "EMPTY") {
                canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                lastFrameSignature = "EMPTY"
            }
            return frameBitmap
        }

        val revealSpeed = spec.revealSpeed.coerceIn(0.4f, 2.5f)
        val revealDurationUs = (1_150_000f / revealSpeed).toLong().coerceAtLeast(250_000L)
        val rawProgress = ((presentationTimeUs - spec.startUs).toFloat() / revealDurationUs.toFloat())
            .coerceIn(0f, 1f)
        val eased = 1f - (1f - rawProgress) * (1f - rawProgress) * (1f - rawProgress)

        val quantizedAnimStep = (eased * 45f).roundToInt()
        val cutoutBucketMs = SubjectCutoutMaskEngine.quantizeTimestampBucketUs(
            presentationTimeUs,
            SubjectCutoutMaskEngine.EXPORT_BUCKET_INTERVAL_US
        ) / 1_000L
        val signature = "ACTIVE|$quantizedAnimStep|$cutoutBucketMs"
        if (signature == lastFrameSignature) {
            return frameBitmap
        }
        lastFrameSignature = signature

        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

        // LAYER 2: Draw editorial behind-subject display headline & kicker
        drawEditorialTypography(eased)

        // LAYER 3: Composite ML Kit foreground subject cutout right over the text
        if (spec.cutoutOcclusionEnabled) {
            val cutout = extractActiveCutoutAt(presentationTimeUs)
            if (cutout != null && !cutout.isRecycled) {
                drawCenterCropBitmap(cutout)
            }
        }

        return frameBitmap
    }

    private fun drawEditorialTypography(eased: Float) {
        val w = targetWidth.toFloat()
        val h = targetHeight.toFloat()

        val baseTextPx = (w * 0.21f * spec.scaleFactor.coerceIn(0.65f, 1.65f))
            .coerceIn(w * 0.09f, w * 0.34f)
        val kickerPx = (baseTextPx * 0.24f).coerceIn(18f, baseTextPx * 0.30f)

        val centerX = w * spec.horizontalBias.coerceIn(0.14f, 0.86f)
        val centerY = h * spec.verticalBias.coerceIn(0.10f, 0.84f)

        var animTx = 0f
        var animTy = 0f
        var animScale = 1f
        var animAlpha = 1f

        when (spec.revealAnimation) {
            DepthRevealAnimation.RISE_BEHIND -> {
                animTy = (1f - eased) * (h * 0.08f)
                animAlpha = (eased * 1.15f).coerceIn(0f, 1f)
                animScale = 0.94f + 0.06f * eased
            }
            DepthRevealAnimation.KINETIC_ZOOM -> {
                animScale = 1.38f - 0.38f * eased
                animAlpha = (eased * 1.25f).coerceIn(0f, 1f)
            }
            DepthRevealAnimation.MASKED_SLIDE -> {
                animTx = (1f - eased) * (-w * 0.14f)
                animAlpha = (eased * 1.2f).coerceIn(0f, 1f)
            }
            DepthRevealAnimation.SPLIT_HORIZON -> {
                animAlpha = (eased * 1.2f).coerceIn(0f, 1f)
            }
        }

        val alphaInt = (animAlpha * 255f).roundToInt().coerceIn(0, 255)
        val primaryArgb = spec.primaryColorHex.toInt()
        val accentArgb = spec.accentColorHex.toInt()

        val gradColors = when (spec.gradientStyleId.lowercase()) {
            "sunset" -> intArrayOf(0xFFFFE082.toInt(), 0xFFFF8A65.toInt(), 0xFFEC4899.toInt())
            "cyber" -> intArrayOf(0xFFE0F2FE.toInt(), 0xFF38BDF8.toInt(), 0xFFA855F7.toInt())
            "gold" -> intArrayOf(0xFFFFFBEB.toInt(), 0xFFFDE047.toInt(), 0xFFD97706.toInt())
            "solid" -> intArrayOf(primaryArgb, primaryArgb)
            else -> intArrayOf(primaryArgb, accentArgb)
        }

        headlinePaint.textSize = baseTextPx
        headlinePaint.letterSpacing = spec.letterSpacingEm.coerceIn(0f, 0.25f)
        headlinePaint.alpha = alphaInt
        headlinePaint.shader = LinearGradient(
            0f,
            centerY - baseTextPx,
            0f,
            centerY + baseTextPx,
            gradColors,
            null,
            Shader.TileMode.CLAMP
        )
        if (spec.glowEnabled) {
            val glowAlpha = ((0.35f + spec.glowIntensity.coerceIn(0f, 1f) * 0.55f) * 255f)
                .roundToInt().coerceIn(40, 235)
            val glowColor = Color.argb(glowAlpha, Color.red(accentArgb), Color.green(accentArgb), Color.blue(accentArgb))
            headlinePaint.setShadowLayer(22f + spec.glowIntensity * 28f, 0f, 0f, glowColor)
        } else {
            headlinePaint.setShadowLayer(16f, 0f, 6f, Color.argb(115, 0, 0, 0))
        }

        canvas.save()
        canvas.translate(centerX + animTx, centerY + animTy)
        canvas.rotate(spec.rotationDegrees)
        canvas.scale(animScale, animScale)

        val formattedHeadline = if (spec.uppercase) spec.headline.trim().uppercase() else spec.headline.trim()
        val words = formattedHeadline.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val lines = when {
            spec.revealAnimation == DepthRevealAnimation.SPLIT_HORIZON && words.size >= 2 -> {
                val splitIdx = (words.size + 1) / 2
                listOf(words.take(splitIdx).joinToString(" "), words.drop(splitIdx).joinToString(" "))
            }
            words.size >= 3 -> {
                val splitIdx = (words.size + 1) / 2
                listOf(words.take(splitIdx).joinToString(" "), words.drop(splitIdx).joinToString(" "))
            }
            else -> listOf(formattedHeadline)
        }

        val lineHeight = baseTextPx * 0.96f
        val totalTextH = lineHeight * lines.size
        var drawY = -totalTextH / 2f + baseTextPx * 0.78f

        if (spec.kicker.isNotBlank()) {
            kickerPaint.textSize = kickerPx
            kickerPaint.letterSpacing = 0.22f
            kickerPaint.color = accentArgb
            kickerPaint.alpha = alphaInt
            val formattedKicker = if (spec.uppercase) spec.kicker.trim().uppercase() else spec.kicker.trim()
            canvas.drawText(formattedKicker, 0f, drawY - baseTextPx * 0.88f, kickerPaint)
        }

        val spreadPx = if (spec.revealAnimation == DepthRevealAnimation.SPLIT_HORIZON) {
            (1f - eased) * (w * 0.11f)
        } else {
            0f
        }

        lines.forEachIndexed { idx, line ->
            val lineOffsetX = when {
                spreadPx == 0f -> 0f
                idx == 0 -> -spreadPx
                else -> spreadPx
            }
            canvas.drawText(line, lineOffsetX, drawY, headlinePaint)
            drawY += lineHeight
        }

        canvas.restore()
    }

    private fun extractActiveCutoutAt(presentationTimeUs: Long): Bitmap? {
        val visualTrack = flattenedProject.tracks
            .firstOrNull { it.type.isVisualTrack && it.visible && it.clips.isNotEmpty() }
            ?: return null
        val clip = visualTrack.clips.firstOrNull { clip ->
            val end = clip.timelineStartUs + TimelineEngine.clipDurationUs(clip)
            presentationTimeUs in clip.timelineStartUs until end
        } ?: visualTrack.clips.firstOrNull() ?: return null

        val asset = assetMap[clip.assetId] ?: return null
        if (asset.mediaType == MediaType.AUDIO) return null

        val localSourceUs = SubjectCutoutMaskEngine.computeClipSourceTimestampUs(
            playheadUs = presentationTimeUs,
            clipTimelineStartUs = clip.timelineStartUs,
            clipSourceStartUs = clip.sourceStartUs,
            clipSpeed = clip.speed,
            clipSourceEndUs = clip.sourceEndUs
        )
        val preferredPath = asset.proxyPath?.takeIf { File(it).exists() } ?: asset.localPath

        val isManual = clip.cutout.enabled && clip.cutout.mode == com.kimo.core.model.CutoutMode.MANUAL_BRUSH
        return cutoutMaskEngine.extractForegroundCutoutBlocking(
            uriString = asset.uri,
            localPath = preferredPath,
            isImage = asset.mediaType == MediaType.IMAGE,
            timestampUs = localSourceUs,
            confidenceThreshold = spec.confidenceThreshold,
            edgeFeather = spec.edgeFeather,
            maxDimension = 420,
            manualStrokes = if (isManual) clip.cutout.manualStrokes else emptyList(),
            baseOnAutoMask = if (isManual) clip.cutout.baseOnAutoMask else true,
            trackSubjectMotion = if (isManual) clip.cutout.trackSubjectMotion else false
        )
    }

    private fun drawCenterCropBitmap(src: Bitmap) {
        val srcW = src.width.toFloat().coerceAtLeast(1f)
        val srcH = src.height.toFloat().coerceAtLeast(1f)
        val dstW = targetWidth.toFloat()
        val dstH = targetHeight.toFloat()

        // Match Media3 Transformer's scale-to-fit presentation so cutout aligns 1:1 with video
        val scale = minOf(dstW / srcW, dstH / srcH)
        val fittedW = srcW * scale
        val fittedH = srcH * scale
        val left = (dstW - fittedW) * 0.5f
        val top = (dstH - fittedH) * 0.5f

        canvas.drawBitmap(
            src,
            Rect(0, 0, src.width, src.height),
            RectF(left, top, left + fittedW, top + fittedH),
            cutoutPaint
        )
    }

    companion object {
        fun createOverlayEffect(
            context: Context,
            project: EditorProject,
            cutoutMaskEngine: SubjectCutoutMaskEngine,
            targetWidth: Int,
            targetHeight: Int
        ): OverlayEffect? {
            val spec = project.depthTypography
            if (!spec.enabled || spec.headline.isBlank()) return null
            val overlay = DepthTypographyBurnInOverlay(
                context = context,
                project = project,
                cutoutMaskEngine = cutoutMaskEngine,
                targetWidth = targetWidth,
                targetHeight = targetHeight
            )
            return OverlayEffect(listOf(overlay))
        }
    }
}
