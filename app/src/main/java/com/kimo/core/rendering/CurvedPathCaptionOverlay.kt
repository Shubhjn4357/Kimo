package com.kimo.core.rendering

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.RectF
import android.graphics.Typeface
import androidx.annotation.OptIn
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import com.kimo.ai.inspector.SubjectSafeZone
import com.kimo.core.model.EditorProject
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * Shared vector curved-path caption renderer (`drawTextOnPath`) used 1:1 by both
 * Media3 [CurvedPathCaptionOverlay] export burn-in and live Compose preview canvas.
 *
 * Supports:
 * - [CurvedCaptionPathMode.ARC_BELOW_SHOULDERS]: bezier/arc wrapping below speaker shoulders
 * - [CurvedCaptionPathMode.ARC_OVERHEAD]: curved halo arc overhead
 * - [CurvedCaptionPathMode.ORBIT_ELLIPSE]: 360° orbiting ellipse around center focal point
 * - Word-by-word 130ms spring scale pop & mixed-font crimson (`#C81912`) emphasis words
 * - Automatic [SubjectSafeZone] collision avoidance so captions never cross faces
 */
object CurvedPathCaptionRenderer {

    /**
     * Evaluates a 130 ms spring overshoot curve (`0f..1.14f -> 1f`).
     */
    fun evaluateSpringPop130ms(elapsedMs: Long): Float {
        if (elapsedMs <= 0L) return 0.65f
        if (elapsedMs >= 220L) return 1.0f
        val x = (elapsedMs.toFloat() / 130f).coerceIn(0f, 1.8f)
        val decay = exp(-5.2f * x)
        return (1f - decay * cos(x * 8.2f) * 0.45f).coerceIn(0.65f, 1.15f)
    }

    /**
     * Computes a face-safe Y center coordinate so [CurvedCaptionPathMode.ARC_BELOW_SHOULDERS]
     * stays cleanly clear of [safeZone] without clipping out of the bottom edge.
     */
    fun resolveSafeCenterY(spec: CurvedCaptionCueSpec, safeZone: SubjectSafeZone?): Float {
        if (safeZone == null) return spec.centerY.coerceIn(0.14f, 0.88f)
        return when (spec.pathMode) {
            CurvedCaptionPathMode.ARC_BELOW_SHOULDERS -> {
                val minSafeY = (safeZone.bottom + 0.12f).coerceAtMost(0.84f)
                maxOf(spec.centerY, minSafeY).coerceIn(0.64f, 0.88f)
            }
            CurvedCaptionPathMode.ARC_OVERHEAD -> {
                val maxSafeY = (safeZone.top - 0.08f).coerceAtLeast(0.14f)
                minOf(spec.centerY, maxSafeY).coerceIn(0.12f, 0.34f)
            }
            CurvedCaptionPathMode.ORBIT_ELLIPSE -> spec.centerY.coerceIn(0.32f, 0.68f)
        }
    }

    fun resolveTypeface(context: Context, role: BarsolFontRole, cache: MutableMap<BarsolFontRole, Typeface>): Typeface {
        return cache.getOrPut(role) {
            runCatching { ResourcesCompat.getFont(context, role.resId) }.getOrNull()
                ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
    }

    fun drawCurvedCaptionsAt(
        context: Context,
        canvas: Canvas,
        widthPx: Float,
        heightPx: Float,
        cues: List<CurvedCaptionCueSpec>,
        safeZone: SubjectSafeZone?,
        presentationTimeUs: Long,
        typefaceCache: MutableMap<BarsolFontRole, Typeface> = mutableMapOf()
    ) {
        val active = cues.filter { presentationTimeUs in it.startUs..it.endUs && it.text.isNotBlank() }
        if (active.isEmpty()) return

        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.LEFT
            setShadowLayer(8f, 0f, 3f, Color.argb(210, 0, 0, 0))
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.LEFT
            setShadowLayer(12f, 0f, 3f, Color.argb(220, 12, 0, 0))
        }
        val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(220, 10, 10, 10)
        }

        val minDim = minOf(widthPx, heightPx).coerceAtLeast(320f)
        val path = Path()

        active.forEach { cue ->
            val elapsedMs = ((presentationTimeUs - cue.startUs) / 1_000L).coerceAtLeast(0L)
            val totalMs = ((cue.endUs - cue.startUs) / 1_000L).coerceAtLeast(250L)
            val springScale = evaluateSpringPop130ms(elapsedMs)
            val words = cue.text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) return@forEach

            val cx = cue.centerX.coerceIn(0.15f, 0.85f) * widthPx
            val cy = resolveSafeCenterY(cue, safeZone) * heightPx
            val radius = (cue.radiusNorm.coerceIn(0.18f, 0.55f) * minDim) * springScale

            // Auto-shrink slightly if below-shoulders arc sits tight near bottom edge
            val safeShrink = if (cue.pathMode == CurvedCaptionPathMode.ARC_BELOW_SHOULDERS && cy > heightPx * 0.82f) 0.86f else 1f
            val baseSizePx = (minDim * 0.056f * cue.fontSizeScale.coerceIn(0.65f, 1.6f) * springScale * safeShrink)
                .coerceIn(18f, 78f)

            basePaint.typeface = resolveTypeface(context, cue.fontRole, typefaceCache)
            basePaint.textSize = baseSizePx
            basePaint.color = cue.textColorHex.toInt()

            accentPaint.typeface = resolveTypeface(context, cue.accentFontRole, typefaceCache)
            accentPaint.textSize = baseSizePx * 1.18f
            accentPaint.color = cue.accentColorHex.toInt()

            val emphasisClean = cue.emphasizedWord.trim().lowercase()
            val msPerWord = (totalMs * 0.65f / words.size.coerceAtLeast(1)).coerceIn(75f, 220f)
            val visibleWordCount = ((elapsedMs / msPerWord).toInt() + 1).coerceIn(1, words.size)
            val visibleWords = words.take(visibleWordCount)

            val spaceW = basePaint.measureText(" ")
            val totalTextW = visibleWords.sumOf { w ->
                val isAccent = isWordEmphasized(w, emphasisClean)
                (if (isAccent) accentPaint.measureText(w) else basePaint.measureText(w)).toDouble()
            }.toFloat() + spaceW * (visibleWords.size - 1).coerceAtLeast(0)

            path.reset()
            when (cue.pathMode) {
                CurvedCaptionPathMode.ARC_BELOW_SHOULDERS -> {
                    val oval = RectF(cx - radius, cy - radius * 0.68f, cx + radius, cy + radius * 0.42f)
                    val sweep = cue.arcSweepDeg.coerceIn(60f, 160f)
                    path.addArc(oval, 90f + sweep * 0.5f, -sweep)
                }
                CurvedCaptionPathMode.ARC_OVERHEAD -> {
                    val oval = RectF(cx - radius, cy - radius * 0.42f, cx + radius, cy + radius * 0.68f)
                    val sweep = cue.arcSweepDeg.coerceIn(60f, 160f)
                    path.addArc(oval, 270f - sweep * 0.5f, sweep)
                }
                CurvedCaptionPathMode.ORBIT_ELLIPSE -> {
                    val phaseRotation = (elapsedMs / 16f) % 360f
                    val oval = RectF(cx - radius, cy - radius * 0.52f, cx + radius, cy + radius * 0.52f)
                    path.addArc(oval, phaseRotation - 80f, 175f)
                }
            }

            val pathMeasure = android.graphics.PathMeasure(path, false)
            val pathLen = pathMeasure.length.coerceAtLeast(1f)
            var hOffset = ((pathLen - totalTextW) * 0.5f).coerceAtLeast(4f)

            visibleWords.forEach { w ->
                val isAccent = isWordEmphasized(w, emphasisClean)
                val activePaint = if (isAccent) accentPaint else basePaint
                outlinePaint.typeface = activePaint.typeface
                outlinePaint.textSize = activePaint.textSize
                outlinePaint.strokeWidth = activePaint.textSize * 0.08f
                canvas.drawTextOnPath(w, path, hOffset, 0f, outlinePaint)
                canvas.drawTextOnPath(w, path, hOffset, 0f, activePaint)
                hOffset += activePaint.measureText(w) + spaceW
            }
        }
    }

    private fun isWordEmphasized(word: String, emphasisClean: String): Boolean {
        if (emphasisClean.isBlank()) return false
        val cleaned = word.trim { !it.isLetterOrDigit() && it != '\'' }.lowercase()
        return cleaned == emphasisClean || (emphasisClean.length >= 3 && cleaned.contains(emphasisClean))
    }
}

@OptIn(UnstableApi::class)
class CurvedPathCaptionOverlay(
    private val context: Context,
    private val cues: List<CurvedCaptionCueSpec>,
    private val safeZone: SubjectSafeZone?,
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
        val active = cues.filter { presentationTimeUs in it.startUs..it.endUs }
        val step = (presentationTimeUs / 33_333L)
        val key = if (active.isEmpty()) "EMPTY" else "${active.joinToString { it.id }}@$step"
        if (key == lastKey) return frameBitmap
        lastKey = key

        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        if (active.isNotEmpty()) {
            CurvedPathCaptionRenderer.drawCurvedCaptionsAt(
                context = context,
                canvas = canvas,
                widthPx = targetWidth.toFloat(),
                heightPx = targetHeight.toFloat(),
                cues = active,
                safeZone = safeZone,
                presentationTimeUs = presentationTimeUs,
                typefaceCache = typefaceCache
            )
        }
        return frameBitmap
    }

    companion object {
        fun createOverlayEffect(
            context: Context,
            project: EditorProject,
            cues: List<CurvedCaptionCueSpec>,
            safeZone: SubjectSafeZone?,
            targetWidth: Int,
            targetHeight: Int
        ): OverlayEffect? {
            if (cues.isEmpty()) return null
            return OverlayEffect(
                listOf(
                    CurvedPathCaptionOverlay(
                        context = context,
                        cues = cues,
                        safeZone = safeZone,
                        targetWidth = targetWidth,
                        targetHeight = targetHeight
                    )
                )
            )
        }
    }
}
