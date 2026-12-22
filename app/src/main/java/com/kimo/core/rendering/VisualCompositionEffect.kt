package com.kimo.core.rendering

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import com.kimo.core.model.EditorProject
import com.kimo.core.visualelements.VisualElement
import com.kimo.core.visualelements.VisualElementAnimationEngine
import com.kimo.core.visualelements.VisualElementType
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Hardware-accelerated Media3 [BitmapOverlay] that bakes all active [VisualElement] props,
 * floating cards, labels, callouts, charts, counters, and cinematic overlays into exported MP4 frames.
 * Uses normalized coordinates (`0f..1f`) and the exact same [VisualElementAnimationEngine] math
 * as the live Compose preview, with its own immutable Paint/Canvas instances.
 */
@OptIn(UnstableApi::class)
class VisualCompositionEffect(
    private val elements: List<VisualElement>,
    private val targetWidth: Int,
    private val targetHeight: Int
) : BitmapOverlay() {

    private val overlayScale: Float = run {
        val maxEdge = maxOf(targetWidth, targetHeight).coerceAtLeast(320)
        if (maxEdge > 960) 960f / maxEdge.toFloat() else 1f
    }
    private val renderWidth: Int = (targetWidth * overlayScale).roundToInt().coerceAtLeast(320)
    private val renderHeight: Int = (targetHeight * overlayScale).roundToInt().coerceAtLeast(320)

    private val frameBitmap: Bitmap = Bitmap.createBitmap(renderWidth, renderHeight, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(frameBitmap).apply { scale(overlayScale, overlayScale) }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    private val subTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }

    private var lastSignature: String? = null

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val playheadMs = presentationTimeUs / 1_000L
        val active = VisualElementAnimationEngine.activeElementsAt(elements, playheadMs)
        val sig = VisualElementAnimationEngine.frameSignature(active, playheadMs)
        if (sig == lastSignature) return frameBitmap
        lastSignature = sig

        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        if (active.isEmpty()) return frameBitmap

        val cw = targetWidth.toFloat()
        val ch = targetHeight.toFloat()

        active.forEach { el ->
            val anim = VisualElementAnimationEngine.evaluateAt(el, playheadMs)
            val boxW = cw * el.width.coerceIn(0.08f, 1.0f)
            val boxH = ch * el.height.coerceIn(0.04f, 1.0f)
            val cx = (el.x + anim.translationXNorm) * cw
            val cy = (el.y + anim.translationYNorm) * ch
            val alphaInt = (anim.alpha * 255f).roundToInt().coerceIn(0, 255)

            canvas.save()
            canvas.translate(cx, cy)
            canvas.rotate(anim.rotationDeg)
            canvas.scale(anim.scale, anim.scale)

            drawElement(el, boxW, boxH, alphaInt, anim.counterProgress, anim.loopPhase)
            canvas.restore()
        }

        return frameBitmap
    }

    private fun drawElement(
        el: VisualElement,
        w: Float,
        h: Float,
        alphaInt: Int,
        counterProgress: Float,
        loopPhase: Float
    ) {
        val halfW = w / 2f
        val halfH = h / 2f
        val rect = RectF(-halfW, -halfH, halfW, halfH)
        val bg = applyAlpha(el.backgroundColor.toInt(), alphaInt)
        val fg = applyAlpha(el.foregroundColor.toInt(), alphaInt)
        val accent = applyAlpha(el.accentColor.toInt(), alphaInt)
        val radius = el.cornerRadius.coerceIn(0f, minOf(halfW, halfH))

        when (el.type) {
            VisualElementType.CARD, VisualElementType.LABEL, VisualElementType.BADGE, VisualElementType.STICKER, VisualElementType.CUSTOM -> {
                fillPaint.shader = null
                fillPaint.color = bg
                canvas.drawRoundRect(rect, radius, radius, fillPaint)
                if (el.borderWidth > 0.2f) {
                    strokePaint.color = applyAlpha(accent, (alphaInt * 0.72f).roundToInt())
                    strokePaint.strokeWidth = el.borderWidth * 2f
                    canvas.drawRoundRect(rect, radius, radius, strokePaint)
                }
                val titleSize = (h * 0.24f).coerceIn(22f, 54f)
                textPaint.textSize = titleSize
                textPaint.color = fg
                textPaint.textAlign = Paint.Align.CENTER
                val primaryY = if (el.subtext.isNotBlank()) -titleSize * 0.15f else titleSize * 0.34f
                canvas.drawText(el.text.take(36), 0f, primaryY, textPaint)
                if (el.subtext.isNotBlank()) {
                    subTextPaint.textSize = (titleSize * 0.68f).coerceAtLeast(16f)
                    subTextPaint.color = applyAlpha(fg, (alphaInt * 0.78f).roundToInt())
                    subTextPaint.textAlign = Paint.Align.CENTER
                    canvas.drawText(el.subtext.take(44), 0f, titleSize * 0.82f, subTextPaint)
                }
            }

            VisualElementType.COUNTER -> {
                fillPaint.shader = null
                fillPaint.color = bg
                canvas.drawRoundRect(rect, radius, radius, fillPaint)
                strokePaint.color = accent
                strokePaint.strokeWidth = 3f
                canvas.drawRoundRect(rect, radius, radius, strokePaint)
                val shown = (el.counterTarget * counterProgress).roundToInt()
                textPaint.textSize = (h * 0.42f).coerceIn(32f, 88f)
                textPaint.color = accent
                textPaint.textAlign = Paint.Align.CENTER
                canvas.drawText("${el.counterPrefix}$shown${el.counterSuffix}", 0f, h * 0.08f, textPaint)
                subTextPaint.textSize = (h * 0.18f).coerceIn(18f, 34f)
                subTextPaint.color = fg
                subTextPaint.textAlign = Paint.Align.CENTER
                canvas.drawText(el.text.take(28), 0f, h * 0.34f, subTextPaint)
            }

            VisualElementType.CHART -> {
                fillPaint.shader = null
                fillPaint.color = bg
                canvas.drawRoundRect(rect, radius, radius, fillPaint)
                if (el.templateId == "20_progress_ring") {
                    val pct = (el.counterTarget.coerceIn(0f, 100f) * counterProgress)
                    val r = minOf(halfW, halfH) * 0.68f
                    val arcRect = RectF(-r, -r, r, r)
                    strokePaint.strokeWidth = 14f
                    strokePaint.color = applyAlpha(fg, (alphaInt * 0.22f).roundToInt())
                    canvas.drawOval(arcRect, strokePaint)
                    strokePaint.color = accent
                    canvas.drawArc(arcRect, -90f, (pct / 100f) * 360f, false, strokePaint)
                    textPaint.textSize = (r * 0.56f).coerceIn(24f, 64f)
                    textPaint.color = fg
                    textPaint.textAlign = Paint.Align.CENTER
                    canvas.drawText("${pct.roundToInt()}${el.counterSuffix}", 0f, r * 0.18f, textPaint)
                } else {
                    val bars = el.chartBars.ifEmpty {
                        listOf(
                            com.kimo.core.visualelements.VisualChartBar("Q1", 0.35f),
                            com.kimo.core.visualelements.VisualChartBar("Q2", 0.62f),
                            com.kimo.core.visualelements.VisualChartBar("Q3", 0.80f),
                            com.kimo.core.visualelements.VisualChartBar("Q4", 0.96f)
                        )
                    }
                    val padX = w * 0.10f
                    val usableW = w - padX * 2f
                    val slotW = usableW / bars.size
                    val baseLine = halfH * 0.72f
                    val maxBarH = h * 0.64f
                    fillPaint.color = accent
                    bars.forEachIndexed { idx, bar ->
                        val bh = maxBarH * bar.value.coerceIn(0.08f, 1f) * counterProgress
                        val left = -halfW + padX + idx * slotW + slotW * 0.14f
                        val right = -halfW + padX + (idx + 1) * slotW - slotW * 0.14f
                        canvas.drawRoundRect(RectF(left, baseLine - bh, right, baseLine), 8f, 8f, fillPaint)
                    }
                }
            }

            VisualElementType.CALLOUT -> {
                if (el.templateId == "13_focus_ring") {
                    val r = minOf(halfW, halfH) * 0.88f
                    strokePaint.color = accent
                    strokePaint.strokeWidth = el.borderWidth * 3f
                    canvas.drawCircle(0f, 0f, r, strokePaint)
                } else {
                    fillPaint.shader = null
                    fillPaint.color = bg
                    canvas.drawRoundRect(rect, radius, radius, fillPaint)
                    strokePaint.color = accent
                    strokePaint.strokeWidth = el.borderWidth * 2.5f
                    canvas.drawRoundRect(rect, radius, radius, strokePaint)
                    textPaint.textSize = (h * 0.24f).coerceIn(22f, 44f)
                    textPaint.color = fg
                    textPaint.textAlign = Paint.Align.CENTER
                    canvas.drawText(el.text.take(28), 0f, h * 0.08f, textPaint)
                }
            }

            VisualElementType.ARROW -> {
                canvas.save()
                canvas.rotate(el.pointerAngleDeg - 180f)
                strokePaint.color = accent
                strokePaint.strokeWidth = el.borderWidth * 3f
                canvas.drawLine(halfW * 0.75f, 0f, -halfW * 0.52f, 0f, strokePaint)
                val head = Path().apply {
                    moveTo(-halfW * 0.78f, 0f)
                    lineTo(-halfW * 0.36f, -halfH * 0.5f)
                    lineTo(-halfW * 0.36f, halfH * 0.5f)
                    close()
                }
                fillPaint.shader = null
                fillPaint.color = accent
                canvas.drawPath(head, fillPaint)
                canvas.restore()
            }

            VisualElementType.PARTICLE -> {
                if (el.templateId == "27_light_leaks") {
                    val xShift = sin(loopPhase * PI.toFloat() * 2f) * w * 0.14f
                    fillPaint.shader = RadialGradient(
                        -halfW * 0.65f + xShift, -halfH * 0.5f, maxOf(w, h) * 0.6f,
                        applyAlpha(el.foregroundColor.toInt(), (alphaInt * 0.42f).roundToInt()),
                        Color.TRANSPARENT,
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawRect(rect, fillPaint)
                    fillPaint.shader = null
                } else {
                    val count = (12 + el.density * 28f).roundToInt().coerceIn(8, 42)
                    fillPaint.shader = null
                    for (i in 0 until count) {
                        val sx = (((i * 73) % 100) / 100f - 0.5f) * w
                        val sy = ((((i * 41) % 100) / 100f + loopPhase * 0.22f) % 1f - 0.5f) * h
                        fillPaint.color = applyAlpha(if (i % 3 == 0) accent else fg, (alphaInt * 0.46f).roundToInt())
                        canvas.drawCircle(sx, sy, 3f + (i % 5) * 1.8f, fillPaint)
                    }
                }
            }

            VisualElementType.SHAPE -> {
                fillPaint.shader = LinearGradient(-halfW, -halfH, halfW, halfH, bg, accent, Shader.TileMode.CLAMP)
                canvas.drawOval(rect, fillPaint)
                fillPaint.shader = null
            }

            VisualElementType.FRAME -> {
                val barH = h * 0.10f
                fillPaint.shader = null
                fillPaint.color = bg
                canvas.drawRect(-halfW, -halfH, halfW, -halfH + barH, fillPaint)
                canvas.drawRect(-halfW, halfH - barH, halfW, halfH, fillPaint)
                if (el.text.isNotBlank()) {
                    textPaint.textSize = 24f
                    textPaint.color = fg
                    textPaint.textAlign = Paint.Align.RIGHT
                    canvas.drawText(el.text, halfW - 36f, -halfH + barH * 0.65f, textPaint)
                }
            }

            VisualElementType.PRODUCT, VisualElementType.MOCKUP, VisualElementType.IMAGE -> {
                fillPaint.shader = null
                fillPaint.color = bg
                canvas.drawRoundRect(rect, radius, radius, fillPaint)
                strokePaint.color = accent
                strokePaint.strokeWidth = if (el.type == VisualElementType.MOCKUP) 6f else 3f
                canvas.drawRoundRect(rect, radius, radius, strokePaint)
                textPaint.textSize = (h * 0.10f).coerceIn(22f, 38f)
                textPaint.color = fg
                textPaint.textAlign = Paint.Align.CENTER
                canvas.drawText(el.text.take(26), 0f, halfH - 28f, textPaint)
            }
        }
    }

    private fun applyAlpha(argb: Int, alpha: Int): Int {
        val srcA = Color.alpha(argb)
        val combined = ((srcA / 255f) * (alpha / 255f) * 255f).roundToInt().coerceIn(0, 255)
        return Color.argb(combined, Color.red(argb), Color.green(argb), Color.blue(argb))
    }

    companion object {
        fun createOverlayEffect(
            project: EditorProject,
            targetWidth: Int,
            targetHeight: Int
        ): OverlayEffect? {
            if (project.visualElements.none { it.visible }) return null
            val overlay = VisualCompositionEffect(
                elements = project.visualElements,
                targetWidth = targetWidth,
                targetHeight = targetHeight
            )
            return OverlayEffect(listOf(overlay))
        }
    }
}
