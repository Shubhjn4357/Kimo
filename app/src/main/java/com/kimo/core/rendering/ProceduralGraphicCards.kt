package com.kimo.core.rendering

import android.content.Context
import android.graphics.Bitmap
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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Procedural editorial motion-graphic renderers shared 1:1 between live Compose preview
 * and Media3 [BarsolGraphicCardsOverlay] export burn-in:
 * 1. [drawFannedCardDeck]: 3–10 radial 3D-tilted `#141414` UI cards with `#C81912` crimson glow border.
 * 2. [drawSilhouetteFlipCard]: alternating `#5A0D0A` crimson & `#EDE8DF` cream full-screen contrast cards
 *    with obsidian `#0A0A0A` silhouette + condensed headline.
 * 3. [drawKineticTextCard]: full-screen high-contrast editorial typography slam card (`IT / WON'T / WORK`).
 */
object ProceduralGraphicCardsRenderer {

    fun drawAllAt(
        context: Context,
        canvas: Canvas,
        widthPx: Float,
        heightPx: Float,
        decks: List<BarsolCardDeckSpec>,
        silhouetteCards: List<BarsolSilhouetteCardSpec>,
        kineticCards: List<BarsolKineticTextCardSpec>,
        silhouetteCutout: Bitmap?,
        presentationTimeUs: Long,
        typefaceCache: MutableMap<BarsolFontRole, Typeface> = mutableMapOf()
    ) {
        kineticCards
            .filter { presentationTimeUs in it.startUs..it.endUs }
            .forEach { card ->
                drawKineticTextCard(context, canvas, widthPx, heightPx, card, presentationTimeUs, typefaceCache)
            }

        silhouetteCards
            .filter { presentationTimeUs in it.startUs..it.endUs }
            .forEach { card ->
                drawSilhouetteFlipCard(context, canvas, widthPx, heightPx, card, silhouetteCutout, presentationTimeUs, typefaceCache)
            }

        decks
            .filter { presentationTimeUs in it.startUs..it.endUs }
            .forEach { deck ->
                drawFannedCardDeck(context, canvas, widthPx, heightPx, deck, presentationTimeUs, typefaceCache)
            }
    }

    fun drawFannedCardDeck(
        context: Context,
        canvas: Canvas,
        widthPx: Float,
        heightPx: Float,
        deck: BarsolCardDeckSpec,
        presentationTimeUs: Long,
        typefaceCache: MutableMap<BarsolFontRole, Typeface> = mutableMapOf()
    ) {
        val cards = deck.cards.take(10)
        if (cards.isEmpty()) return

        val durUs = (deck.endUs - deck.startUs).coerceAtLeast(1L)
        val p = ((presentationTimeUs - deck.startUs).toFloat() / durUs.toFloat()).coerceIn(0f, 1f)
        val spreadEase = (1f - exp(-p * 6.5f)).coerceIn(0f, 1f)

        val anchorPxX = deck.anchorX.coerceIn(0.15f, 0.85f) * widthPx
        val anchorPxY = deck.anchorY.coerceIn(0.20f, 0.78f) * heightPx
        val minDim = minOf(widthPx, heightPx)
        val cardW = minDim * 0.28f * deck.scale.coerceIn(0.6f, 1.4f)
        val cardH = cardW * 1.32f
        val pivotRadius = cardH * 0.75f

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#141414")
            setShadowLayer(18f, 0f, 8f, Color.argb(170, 200, 25, 18))
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (minDim * 0.0042f).coerceIn(2f, 5f)
            color = Color.parseColor("#C81912")
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = CurvedPathCaptionRenderer.resolveTypeface(context, BarsolFontRole.CONDENSED_DISPLAY, typefaceCache)
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = (cardW * 0.16f).coerceIn(14f, 44f)
        }
        val metricPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = CurvedPathCaptionRenderer.resolveTypeface(context, BarsolFontRole.IMPACT_BOLD, typefaceCache)
            color = Color.parseColor("#C81912")
            textAlign = Paint.Align.CENTER
            textSize = (cardW * 0.28f).coerceIn(18f, 64f)
        }
        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = CurvedPathCaptionRenderer.resolveTypeface(context, BarsolFontRole.GEOMETRIC_SANS, typefaceCache)
            color = Color.parseColor("#EDE8DF")
            textAlign = Paint.Align.CENTER
            textSize = (cardW * 0.11f).coerceIn(10f, 28f)
        }

        val count = cards.size
        val maxSpan = deck.fanSpreadDeg.coerceIn(12f, 70f)

        cards.forEachIndexed { idx, item ->
            val rel = if (count == 1) 0f else (idx.toFloat() / (count - 1).toFloat()) - 0.5f
            val angleDeg = rel * maxSpan * spreadEase
            val angleRad = (angleDeg * PI / 180.0).toFloat()

            canvas.save()
            canvas.translate(anchorPxX, anchorPxY + pivotRadius * 0.25f)
            canvas.rotate(angleDeg)
            canvas.translate(sin(angleRad) * cardW * 0.14f, -pivotRadius * 0.25f - (1f - cos(angleRad)) * 22f)

            val rect = RectF(-cardW * 0.5f, -cardH * 0.5f, cardW * 0.5f, cardH * 0.5f)
            val corner = (cardW * 0.09f).coerceIn(8f, 24f)
            canvas.drawRoundRect(rect, corner, corner, fillPaint)
            canvas.drawRoundRect(rect, corner, corner, strokePaint)

            if (item.metric.isNotBlank()) {
                canvas.drawText(item.metric.take(8), 0f, -cardH * 0.04f, metricPaint)
            }
            canvas.drawText(item.title.take(14), 0f, cardH * 0.22f, titlePaint)
            if (item.tag.isNotBlank()) {
                canvas.drawText(item.tag.take(12), 0f, -cardH * 0.30f, tagPaint)
            }
            canvas.restore()
        }
    }

    fun drawSilhouetteFlipCard(
        context: Context,
        canvas: Canvas,
        widthPx: Float,
        heightPx: Float,
        card: BarsolSilhouetteCardSpec,
        silhouetteCutout: Bitmap?,
        presentationTimeUs: Long,
        typefaceCache: MutableMap<BarsolFontRole, Typeface> = mutableMapOf()
    ) {
        val durUs = (card.endUs - card.startUs).coerceAtLeast(1L)
        val p = ((presentationTimeUs - card.startUs).toFloat() / durUs.toFloat()).coerceIn(0f, 1f)
        // High-contrast rapid background fill (#5A0D0A crimson or #EDE8DF cream)
        val bgPaint = Paint().apply {
            style = Paint.Style.FILL
            color = card.theme.bgHex.toInt()
        }
        canvas.drawRect(0f, 0f, widthPx, heightPx, bgPaint)

        // Draw obsidian/contrast subject silhouette if available
        if (card.useCutoutSilhouette && silhouetteCutout != null && !silhouetteCutout.isRecycled) {
            val silPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val scale = 0.96f + 0.06f * p
            val dstW = widthPx * scale
            val dstH = heightPx * scale
            val left = (widthPx - dstW) * 0.5f
            val top = (heightPx - dstH) * 0.5f
            canvas.drawBitmap(
                silhouetteCutout,
                Rect(0, 0, silhouetteCutout.width, silhouetteCutout.height),
                RectF(left, top, left + dstW, top + dstH),
                silPaint
            )
        }

        val minDim = minOf(widthPx, heightPx)
        val headlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = CurvedPathCaptionRenderer.resolveTypeface(context, BarsolFontRole.CONDENSED_DISPLAY, typefaceCache)
            textSize = (minDim * 0.145f).coerceIn(36f, 172f)
            color = card.theme.headlineHex.toInt()
            textAlign = Paint.Align.CENTER
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = CurvedPathCaptionRenderer.resolveTypeface(context, BarsolFontRole.IMPACT_BOLD, typefaceCache)
            textSize = (minDim * 0.155f).coerceIn(38f, 184f)
            color = card.theme.accentHex.toInt()
            textAlign = Paint.Align.CENTER
        }
        val kickerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = CurvedPathCaptionRenderer.resolveTypeface(context, BarsolFontRole.GEOMETRIC_SANS, typefaceCache)
            textSize = (minDim * 0.044f).coerceIn(16f, 48f)
            color = card.theme.accentHex.toInt()
            textAlign = Paint.Align.CENTER
        }

        if (card.kicker.isNotBlank()) {
            canvas.drawText(card.kicker.uppercase(), widthPx * 0.5f, heightPx * 0.18f, kickerPaint)
        }
        canvas.drawText(card.headline.uppercase().take(20), widthPx * 0.5f, heightPx * 0.78f, headlinePaint)
        if (card.accentWord.isNotBlank()) {
            canvas.drawText(card.accentWord.uppercase().take(16), widthPx * 0.5f, heightPx * 0.89f, accentPaint)
        }
    }

    fun drawKineticTextCard(
        context: Context,
        canvas: Canvas,
        widthPx: Float,
        heightPx: Float,
        card: BarsolKineticTextCardSpec,
        presentationTimeUs: Long,
        typefaceCache: MutableMap<BarsolFontRole, Typeface> = mutableMapOf()
    ) {
        val elapsedMs = ((presentationTimeUs - card.startUs) / 1_000L).coerceAtLeast(0L)
        val spring = CurvedPathCaptionRenderer.evaluateSpringPop130ms(elapsedMs)
        val minDim = minOf(widthPx, heightPx)

        val bgPaint = Paint().apply {
            style = Paint.Style.FILL
            color = card.backgroundColorHex.toInt()
        }
        canvas.drawRect(0f, 0f, widthPx, heightPx, bgPaint)

        val condensedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = CurvedPathCaptionRenderer.resolveTypeface(context, BarsolFontRole.CONDENSED_DISPLAY, typefaceCache)
            textAlign = Paint.Align.CENTER
            color = card.textColorHex.toInt()
            textSize = (minDim * 0.14f * spring).coerceIn(36f, 190f)
        }
        val impactPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = CurvedPathCaptionRenderer.resolveTypeface(context, BarsolFontRole.IMPACT_BOLD, typefaceCache)
            textAlign = Paint.Align.CENTER
            color = card.middleAccentColorHex.toInt()
            textSize = (minDim * 0.22f * spring).coerceIn(48f, 260f)
        }

        canvas.drawText(card.topWord.uppercase(), widthPx * 0.5f, heightPx * 0.34f, condensedPaint)
        canvas.drawText(card.middleWord.uppercase(), widthPx * 0.5f, heightPx * 0.54f, impactPaint)
        canvas.drawText(card.bottomWord.uppercase(), widthPx * 0.5f, heightPx * 0.72f, condensedPaint)
    }
}

@OptIn(UnstableApi::class)
class BarsolGraphicCardsOverlay(
    private val context: Context,
    private val decks: List<BarsolCardDeckSpec>,
    private val silhouetteCards: List<BarsolSilhouetteCardSpec>,
    private val kineticCards: List<BarsolKineticTextCardSpec>,
    private val cutoutMaskEngine: SubjectCutoutMaskEngine,
    private val primaryClipUri: String?,
    private val primaryClipPath: String?,
    private val targetWidth: Int,
    private val targetHeight: Int
) : BitmapOverlay() {

    private val overlayScale: Float = run {
        val maxEdge = maxOf(targetWidth, targetHeight).coerceAtLeast(320)
        if (maxEdge > 960) 960f / maxEdge.toFloat() else 1f
    }
    private val renderWidth = (targetWidth * overlayScale).roundToInt().coerceAtLeast(320)
    private val renderHeight = (targetHeight * overlayScale).roundToInt().coerceAtLeast(320)
    private val frameBitmap = Bitmap.createBitmap(renderWidth, renderHeight, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(frameBitmap).apply { scale(overlayScale, overlayScale) }
    private val typefaceCache = mutableMapOf<BarsolFontRole, Typeface>()
    private var lastKey: String? = null

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val activeDeck = decks.any { presentationTimeUs in it.startUs..it.endUs }
        val activeSil = silhouetteCards.firstOrNull { presentationTimeUs in it.startUs..it.endUs }
        val activeKin = kineticCards.any { presentationTimeUs in it.startUs..it.endUs }

        val key = if (!activeDeck && activeSil == null && !activeKin) {
            "EMPTY"
        } else {
            "${presentationTimeUs / 33_333L}:$activeDeck:${activeSil?.id}:$activeKin"
        }
        if (key == lastKey) return frameBitmap
        lastKey = key

        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        if (key == "EMPTY") return frameBitmap

        val silhouetteBmp: Bitmap? = if (activeSil != null && activeSil.useCutoutSilhouette && !primaryClipUri.isNullOrBlank()) {
            val rawCutout = kotlinx.coroutines.runBlocking {
                cutoutMaskEngine.extractForegroundCutoutFromMedia(
                    uriString = primaryClipUri,
                    localPath = primaryClipPath,
                    isImage = false,
                    timestampUs = presentationTimeUs,
                    maxDimension = 540
                )
            }
            rawCutout?.let { bmp ->
                val w = bmp.width
                val h = bmp.height
                val px = IntArray(w * h)
                bmp.getPixels(px, 0, w, 0, 0, w, h)
                val alpha = FloatArray(w * h) { i -> ((px[i] ushr 24) and 0xFF) / 255f }
                SubjectDepthCompositeEffect.buildSilhouetteBitmap(
                    width = w,
                    height = h,
                    maskAlpha = SubjectDepthCompositeEffect.applySteepSigmoid(alpha),
                    silhouetteColorArgb = activeSil.theme.subjectHex.toInt()
                )
            }
        } else null

        ProceduralGraphicCardsRenderer.drawAllAt(
            context = context,
            canvas = canvas,
            widthPx = targetWidth.toFloat(),
            heightPx = targetHeight.toFloat(),
            decks = decks,
            silhouetteCards = silhouetteCards,
            kineticCards = kineticCards,
            silhouetteCutout = silhouetteBmp,
            presentationTimeUs = presentationTimeUs,
            typefaceCache = typefaceCache
        )
        if (silhouetteBmp != null && !silhouetteBmp.isRecycled) silhouetteBmp.recycle()
        return frameBitmap
    }

    companion object {
        fun createOverlayEffect(
            context: Context,
            decks: List<BarsolCardDeckSpec>,
            silhouetteCards: List<BarsolSilhouetteCardSpec>,
            kineticCards: List<BarsolKineticTextCardSpec>,
            cutoutMaskEngine: SubjectCutoutMaskEngine,
            primaryClipUri: String?,
            primaryClipPath: String?,
            targetWidth: Int,
            targetHeight: Int
        ): OverlayEffect? {
            if (decks.isEmpty() && silhouetteCards.isEmpty() && kineticCards.isEmpty()) return null
            return OverlayEffect(
                listOf(
                    BarsolGraphicCardsOverlay(
                        context = context,
                        decks = decks,
                        silhouetteCards = silhouetteCards,
                        kineticCards = kineticCards,
                        cutoutMaskEngine = cutoutMaskEngine,
                        primaryClipUri = primaryClipUri,
                        primaryClipPath = primaryClipPath,
                        targetWidth = targetWidth,
                        targetHeight = targetHeight
                    )
                )
            )
        }
    }
}
