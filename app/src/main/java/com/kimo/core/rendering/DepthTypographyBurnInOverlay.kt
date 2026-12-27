package com.kimo.core.rendering

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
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
import com.kimo.core.depth.DepthDistortionMode
import com.kimo.core.depth.DepthKineticMode
import com.kimo.core.depth.DepthLightingMode
import com.kimo.core.depth.DepthMaterialMode
import com.kimo.core.depth.DepthRenderModulePlan
import com.kimo.core.depth.DepthTextTemplateEngine
import com.kimo.core.model.DepthRevealAnimation
import com.kimo.core.model.DepthTypographySpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.MediaType
import com.kimo.core.timeline.TimelineEngine
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Hardware-accelerated Media3 [BitmapOverlay] that bakes **all** active parameter-driven
 * Depth Typography layers AND ML Kit foreground subject alpha cutouts directly into exported
 * MP4 frames at crisp resolution with 1:1 scaling parity to the live Studio preview.
 * Uses its own immutable Paint/Camera/Matrix instances — never sharing mutable shaders with preview.
 */
@OptIn(UnstableApi::class)
class DepthTypographyBurnInOverlay(
    private val context: Context,
    private val project: EditorProject,
    private val cutoutMaskEngine: SubjectCutoutMaskEngine,
    private val targetWidth: Int,
    private val targetHeight: Int
) : BitmapOverlay() {

    private data class CompiledDepthLayer(
        val spec: DepthTypographySpec,
        val plan: DepthRenderModulePlan
    )

    private val layers: List<CompiledDepthLayer> = project.effectiveDepthTypographyItems()
        .filter { it.enabled && it.headline.isNotBlank() }
        .map { CompiledDepthLayer(spec = it, plan = DepthTextTemplateEngine.resolveModulePlan(it)) }

    private val flattenedProject: EditorProject =
        TimelineEngine.flattenCompoundClipsForPlaybackAndExport(project)
    private val assetMap = flattenedProject.assets.associateBy { it.id }

    // Keep full crisp resolution up to 1080p (1920px max edge); cap 4K down to 1920px to stay OOM-safe.
    private val overlayScale: Float = computeOverlayScale(targetWidth, targetHeight)
    private val renderWidth: Int = (targetWidth * overlayScale).roundToInt().coerceAtLeast(320)
    private val renderHeight: Int = (targetHeight * overlayScale).roundToInt().coerceAtLeast(320)

    // Matches Compose preview's 360.dp baseline so shadows, blurs, bevels, and 3D camera distance scale 1:1.
    private val uiScale: Float = (minOf(targetWidth, targetHeight).toFloat() / 360f).coerceAtLeast(0.5f)
    private val cutoutMaxDimension: Int = maxOf(renderWidth, renderHeight).coerceIn(640, 1080)

    private val frameBitmap: Bitmap = Bitmap.createBitmap(
        renderWidth,
        renderHeight,
        Bitmap.Config.ARGB_8888
    )
    private val canvas = Canvas(frameBitmap).apply {
        scale(overlayScale, overlayScale)
    }

    private val typefaceCache = mutableMapOf<String, Typeface>()
    private val headlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val layerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val kickerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    private val cutoutPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shadowCutoutPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val perspectiveCamera = Camera()
    private val perspectiveMatrix = Matrix()

    private var lastFrameSignature: String? = null

    private fun resolveTypeface(fontId: String): Typeface {
        val key = fontId.lowercase()
        return typefaceCache.getOrPut(key) {
            val resId = when (key) {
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
    }

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val activeLayers = layers.filter { presentationTimeUs in it.spec.startUs..it.spec.endUs }
        if (activeLayers.isEmpty()) {
            if (lastFrameSignature != "EMPTY") {
                canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                lastFrameSignature = "EMPTY"
            }
            return frameBitmap
        }

        val cutoutBucketMs = SubjectCutoutMaskEngine.quantizeTimestampBucketUs(
            presentationTimeUs,
            SubjectCutoutMaskEngine.EXPORT_BUCKET_INTERVAL_US
        ) / 1_000L

        val signature = buildString {
            activeLayers.forEach { layer ->
                val eased = computeEasedProgress(layer.spec, presentationTimeUs).second
                val quantizedAnimStep = (eased * 45f).roundToInt()
                append(layer.spec.id)
                append(':')
                append(
                    DepthTextTemplateEngine.specRenderSignature(
                        spec = layer.spec,
                        quantizedAnimStep = quantizedAnimStep,
                        cutoutBucketMs = cutoutBucketMs
                    )
                )
                append('|')
            }
        }
        if (signature == lastFrameSignature) {
            return frameBitmap
        }
        lastFrameSignature = signature

        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

        // LAYER 1: Optional volumetric light beams behind all active depth headlines
        activeLayers.forEach { layer ->
            if (layer.plan.lightingMode == DepthLightingMode.VOLUMETRIC) {
                val (rawProgress, _) = computeEasedProgress(layer.spec, presentationTimeUs)
                drawVolumetricRays(layer.spec, rawProgress)
            }
        }

        // LAYER 2: Draw every behind-subject depth text layer
        val behindLayers = activeLayers.filter { it.plan.requiresForegroundCutout }
        behindLayers.forEach { layer ->
            val (rawProgress, eased) = computeEasedProgress(layer.spec, presentationTimeUs)
            drawEditorialTypography(layer.spec, layer.plan, rawProgress, eased)
        }

        // LAYER 3: Single shared ML Kit foreground cutout composite per frame (with active clip transform parity!)
        if (behindLayers.isNotEmpty()) {
            val cutoutOwner = behindLayers.last()
            val activeClip = resolveActiveVisualClip(presentationTimeUs)
            val cutout = activeClip?.let {
                extractActiveCutoutAt(
                    clip = it,
                    spec = cutoutOwner.spec,
                    presentationTimeUs = presentationTimeUs
                )
            }
            if (cutout != null && !cutout.isRecycled && activeClip != null) {
                behindLayers.forEach { layer ->
                    if (layer.plan.subjectShadowEnabled || layer.plan.subjectEdgeRimEnabled) {
                        drawSubjectShadowAndRim(cutout, layer.spec, layer.plan, activeClip)
                    }
                }
                drawTransformedCutoutBitmap(cutout, activeClip, cutoutPaint, 0f, 0f)
            }
        }

        // LAYER 4: Draw foreground depth layers (no occlusion) and SPLIT_SANDWICH front kickers
        val frontLayers = activeLayers.filter { !it.plan.requiresForegroundCutout }
        frontLayers.forEach { layer ->
            val (rawProgress, eased) = computeEasedProgress(layer.spec, presentationTimeUs)
            drawEditorialTypography(layer.spec, layer.plan, rawProgress, eased)
        }
        activeLayers.forEach { layer ->
            if (layer.plan.splitSandwich && layer.spec.kicker.isNotBlank()) {
                val (_, eased) = computeEasedProgress(layer.spec, presentationTimeUs)
                drawSplitSandwichFrontKicker(layer.spec, layer.plan, eased)
            }
        }

        return frameBitmap
    }

    private fun computeEasedProgress(spec: DepthTypographySpec, presentationTimeUs: Long): Pair<Float, Float> {
        val revealSpeed = spec.revealSpeed.coerceIn(0.4f, 2.5f)
        val revealDurationUs = (1_150_000f / revealSpeed).toLong().coerceAtLeast(250_000L)
        val rawProgress = ((presentationTimeUs - spec.startUs).toFloat() / revealDurationUs.toFloat())
            .coerceIn(0f, 1f)
        val eased = 1f - (1f - rawProgress) * (1f - rawProgress) * (1f - rawProgress)
        return rawProgress to eased
    }

    private fun drawVolumetricRays(spec: DepthTypographySpec, progress: Float) {
        val w = targetWidth.toFloat()
        val h = targetHeight.toFloat()
        val accentArgb = spec.accentColorHex.toInt()
        val clamped = spec.glowIntensity.coerceIn(0.1f, 1f)
        val drift = (progress - 0.5f) * 0.14f
        val originX = w * (0.5f + drift)
        val originY = -h * 0.14f

        rayPaint.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(
                Color.argb((76 * clamped).roundToInt(), Color.red(accentArgb), Color.green(accentArgb), Color.blue(accentArgb)),
                Color.argb((20 * clamped).roundToInt(), Color.red(accentArgb), Color.green(accentArgb), Color.blue(accentArgb)),
                Color.TRANSPARENT
            ),
            null,
            Shader.TileMode.CLAMP
        )
        listOf(-0.34f, -0.10f, 0.16f, 0.38f).forEachIndexed { idx, spread ->
            val halfW = w * (0.10f + (idx % 2) * 0.05f)
            val endX = w * (0.5f + spread + drift * 0.8f)
            val path = Path().apply {
                moveTo(originX - halfW * 0.18f, originY)
                lineTo(originX + halfW * 0.18f, originY)
                lineTo(endX + halfW, h * 1.1f)
                lineTo(endX - halfW, h * 1.1f)
                close()
            }
            canvas.drawPath(path, rayPaint)
        }
    }

    private fun drawSubjectShadowAndRim(
        cutout: Bitmap,
        spec: DepthTypographySpec,
        plan: DepthRenderModulePlan,
        clip: EditorClip
    ) {
        val accentArgb = spec.accentColorHex.toInt()
        if (plan.subjectShadowEnabled) {
            val alpha = ((0.35f + spec.shadowOpacity.coerceIn(0f, 1f) * 0.55f) * 255f).roundToInt().coerceIn(50, 225)
            shadowCutoutPaint.colorFilter = PorterDuffColorFilter(Color.argb(alpha, 0, 0, 0), PorterDuff.Mode.SRC_IN)
            drawTransformedCutoutBitmap(cutout, clip, shadowCutoutPaint, 5.2f * uiScale, 6.5f * uiScale)
            shadowCutoutPaint.colorFilter = null
        }
        if (plan.subjectEdgeRimEnabled) {
            val rimAlpha = ((0.45f + spec.glowIntensity.coerceIn(0.1f, 1f) * 0.45f) * 255f).roundToInt().coerceIn(80, 240)
            shadowCutoutPaint.colorFilter = PorterDuffColorFilter(
                Color.argb(rimAlpha, Color.red(accentArgb), Color.green(accentArgb), Color.blue(accentArgb)),
                PorterDuff.Mode.SRC_IN
            )
            val rimOffset = 2.0f * uiScale
            drawTransformedCutoutBitmap(cutout, clip, shadowCutoutPaint, -rimOffset, 0f)
            drawTransformedCutoutBitmap(cutout, clip, shadowCutoutPaint, rimOffset, 0f)
            shadowCutoutPaint.colorFilter = null
        }
    }

    private fun drawSplitSandwichFrontKicker(
        spec: DepthTypographySpec,
        plan: DepthRenderModulePlan,
        eased: Float
    ) {
        val w = targetWidth.toFloat()
        val h = targetHeight.toFloat()
        val baseTextPx = computeExportHeadlinePx(w, h, spec, plan.giantBackground)
        val kickerPx = (baseTextPx * 0.28f).coerceIn(10f * uiScale, 28f * uiScale)
        val centerX = w * spec.horizontalBias.coerceIn(0.05f, 0.95f)
        val frontY = h * (spec.verticalBias + 0.30f).coerceIn(0.05f, 0.95f)
        kickerPaint.typeface = resolveTypeface(spec.fontId)
        kickerPaint.textSize = kickerPx
        kickerPaint.letterSpacing = 0.24f
        kickerPaint.color = spec.accentColorHex.toInt()
        kickerPaint.alpha = (eased * 255f).roundToInt().coerceIn(0, 255)
        kickerPaint.setShadowLayer(4.5f * uiScale, 0f, 1.5f * uiScale, Color.argb(180, 0, 0, 0))
        val text = if (spec.uppercase) spec.kicker.trim().uppercase() else spec.kicker.trim()
        canvas.drawText(text, centerX, frontY, kickerPaint)
    }

    private fun drawEditorialTypography(
        spec: DepthTypographySpec,
        plan: DepthRenderModulePlan,
        rawProgress: Float,
        eased: Float
    ) {
        val w = targetWidth.toFloat()
        val h = targetHeight.toFloat()
        val baseTextPx = computeExportHeadlinePx(w, h, spec, plan.giantBackground)
        val kickerPx = (baseTextPx * 0.24f).coerceIn(10f * uiScale, 24f * uiScale)

        val centerX = w * spec.horizontalBias.coerceIn(0.05f, 0.95f)
        val centerY = h * spec.verticalBias.coerceIn(0.05f, 0.95f)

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

        if (plan.parallaxActive) {
            animTx += (eased - 0.5f) * spec.parallaxStrength * w * 0.07f
            animTy += (1f - eased) * spec.parallaxStrength * h * 0.04f
        }
        if (plan.distortionMode == DepthDistortionMode.LIQUID_MELT) {
            animTy += sin(rawProgress * PI.toFloat() * 3f) * (spec.distortionAmount * 3.0f * uiScale)
        }

        val pulseFactor = if (plan.lightingMode == DepthLightingMode.ELECTRIC_PULSE) {
            0.74f + 0.26f * abs(sin(rawProgress * PI.toFloat() * 7f))
        } else {
            1f
        }
        val glassAlpha = if (plan.materialMode == DepthMaterialMode.GLASS) 0.90f else 1f
        val alphaInt = (animAlpha * pulseFactor * glassAlpha * 255f).roundToInt().coerceIn(0, 255)
        val primaryArgb = spec.primaryColorHex.toInt()
        val accentArgb = spec.accentColorHex.toInt()
        val extrusionArgb = spec.extrusionColorHex.toInt()

        val gradColors = when {
            plan.materialMode == DepthMaterialMode.CHROME || spec.gradientStyleId.equals("chrome", true) ->
                intArrayOf(0xFFFFFFFF.toInt(), 0xFF94A3B8.toInt(), 0xFF1E293B.toInt(), 0xFFF8FAFC.toInt(), 0xFF64748B.toInt())
            plan.materialMode == DepthMaterialMode.GLASS || spec.gradientStyleId.equals("glass", true) ->
                intArrayOf(0xE0FFFFFF.toInt(), 0x80E0F2FE.toInt(), 0x997DD3FC.toInt(), 0xCCFFFFFF.toInt())
            plan.materialMode == DepthMaterialMode.HOLOGRAPHIC || spec.gradientStyleId.equals("holographic", true) ->
                intArrayOf(0xFF67E8F9.toInt(), 0xFFA78BFA.toInt(), 0xFFF472B6.toInt(), 0xFFFDE047.toInt(), 0xFF6EE7B7.toInt())
            spec.gradientStyleId.equals("cyberpunk", true) ->
                intArrayOf(0xFFFF2A85.toInt(), 0xFFEC4899.toInt(), 0xFF8B5CF6.toInt(), 0xFF00F0FF.toInt())
            spec.gradientStyleId.equals("sunset", true) ->
                intArrayOf(0xFFFFE082.toInt(), 0xFFFF8A65.toInt(), 0xFFEC4899.toInt())
            spec.gradientStyleId.equals("cyber", true) ->
                intArrayOf(0xFFE0F2FE.toInt(), 0xFF38BDF8.toInt(), 0xFFA855F7.toInt())
            spec.gradientStyleId.equals("gold", true) ->
                intArrayOf(0xFFFFFBEB.toInt(), 0xFFFDE047.toInt(), 0xFFD97706.toInt())
            spec.gradientStyleId.equals("solid", true) ->
                intArrayOf(primaryArgb, primaryArgb)
            else -> intArrayOf(primaryArgb, accentArgb)
        }

        val typeface = resolveTypeface(spec.fontId)
        headlinePaint.typeface = typeface
        headlinePaint.textSize = baseTextPx
        headlinePaint.letterSpacing = spec.letterSpacingEm.coerceIn(-0.02f, 0.25f)
        headlinePaint.alpha = alphaInt
        headlinePaint.style = Paint.Style.FILL
        headlinePaint.shader = LinearGradient(
            0f, -baseTextPx, 0f, baseTextPx, gradColors, null, Shader.TileMode.CLAMP
        )
        headlinePaint.maskFilter = if (plan.depthBlurActive) {
            BlurMaskFilter((spec.blurRadius * 4.5f * uiScale).coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
        } else {
            null
        }
        if (plan.lightingMode != DepthLightingMode.NONE) {
            val glowAlpha = ((0.38f + spec.glowIntensity.coerceIn(0f, 1f) * 0.55f) * pulseFactor * 255f)
                .roundToInt().coerceIn(45, 240)
            val glowColor = Color.argb(glowAlpha, Color.red(accentArgb), Color.green(accentArgb), Color.blue(accentArgb))
            headlinePaint.setShadowLayer((7f + spec.glowIntensity * 10f) * uiScale, 0f, 0f, glowColor)
        } else if (spec.shadowOpacity > 0.03f) {
            val shadowAlpha = (spec.shadowOpacity.coerceIn(0f, 1f) * 200f).roundToInt()
            headlinePaint.setShadowLayer((5f + spec.shadowOpacity * 4f) * uiScale, 0f, 2f * uiScale, Color.argb(shadowAlpha, 0, 0, 0))
        } else {
            headlinePaint.clearShadowLayer()
        }

        canvas.save()
        canvas.translate(centerX + animTx, centerY + animTy)
        canvas.rotate(spec.rotationDegrees + spec.perspectiveZ)

        // Perspective 3D rotation via Android Camera Matrix with camera distance scaled to canvas resolution
        // so 1080p/4K exports don't over-foreshorten and shrink the headline.
        if (plan.perspectiveActive) {
            perspectiveCamera.save()
            perspectiveCamera.setLocation(0f, 0f, -8f * uiScale)
            perspectiveCamera.rotateX(spec.perspectiveX.coerceIn(-45f, 45f))
            perspectiveCamera.rotateY(spec.perspectiveY.coerceIn(-45f, 45f))
            perspectiveCamera.getMatrix(perspectiveMatrix)
            perspectiveCamera.restore()
            canvas.concat(perspectiveMatrix)
        }

        val stretchX = if (plan.kineticMode == DepthKineticMode.STRETCH) 1f + (1f - eased) * 0.34f else 1f
        val stretchY = if (plan.kineticMode == DepthKineticMode.STRETCH) 1f - (1f - eased) * 0.14f else 1f
        canvas.scale(animScale * stretchX, animScale * stretchY)

        val formattedHeadline = if (spec.uppercase) spec.headline.trim().uppercase() else spec.headline.trim()
        val maxLineWidth = w * 0.90f
        val lines = wrapHeadlineLines(formattedHeadline, spec.revealAnimation, maxLineWidth, headlinePaint)

        val lineHeight = baseTextPx * 0.94f
        val totalTextH = lineHeight * lines.size
        var drawY = -totalTextH / 2f + baseTextPx * 0.78f

        if (spec.kicker.isNotBlank() && !plan.splitSandwich) {
            kickerPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            kickerPaint.textSize = kickerPx
            kickerPaint.letterSpacing = 0.22f
            kickerPaint.color = accentArgb
            kickerPaint.alpha = alphaInt
            kickerPaint.clearShadowLayer()
            val formattedKicker = if (spec.uppercase) spec.kicker.trim().uppercase() else spec.kicker.trim()
            canvas.drawText(formattedKicker, 0f, drawY - baseTextPx * 0.88f, kickerPaint)
        }

        val spreadPx = if (spec.revealAnimation == DepthRevealAnimation.SPLIT_HORIZON) {
            (1f - eased) * (w * 0.11f)
        } else {
            0f
        }

        layerPaint.typeface = typeface
        layerPaint.textSize = baseTextPx
        layerPaint.letterSpacing = headlinePaint.letterSpacing
        layerPaint.shader = null

        lines.forEachIndexed { idx, line ->
            val lineOffsetX = when {
                spreadPx == 0f -> 0f
                idx == 0 -> -spreadPx
                else -> spreadPx
            }

            // Motion Echo copies
            if (plan.echoLayerCount > 0) {
                layerPaint.style = Paint.Style.FILL
                for (i in plan.echoLayerCount downTo 1) {
                    val ratio = i.toFloat() / (plan.echoLayerCount + 1).toFloat()
                    layerPaint.color = accentArgb
                    layerPaint.alpha = ((0.34f * (1f - ratio * 0.72f)) * alphaInt).roundToInt().coerceIn(0, 255)
                    canvas.drawText(line, lineOffsetX, drawY + i * 5.2f * uiScale, layerPaint)
                }
            }

            // Glitch RGB split
            if (plan.distortionMode == DepthDistortionMode.GLITCH && spec.distortionAmount > 0.05f) {
                val split = 4.0f * uiScale * spec.distortionAmount.coerceIn(0.1f, 1f)
                layerPaint.style = Paint.Style.FILL
                layerPaint.color = 0xFFFF006E.toInt()
                layerPaint.alpha = (alphaInt * 0.82f).roundToInt()
                canvas.drawText(line, lineOffsetX - split, drawY + split * 0.16f, layerPaint)
                layerPaint.color = 0xFF00F5D4.toInt()
                layerPaint.alpha = (alphaInt * 0.82f).roundToInt()
                canvas.drawText(line, lineOffsetX + split, drawY - split * 0.16f, layerPaint)
            }

            // 3D Extrusion stack
            if (plan.extrusionActive && plan.extrusionLayerCount > 0) {
                layerPaint.style = Paint.Style.FILL
                val step = 1.15f * uiScale * (0.5f + spec.extrusionDepth)
                for (i in plan.extrusionLayerCount downTo 1) {
                    val shade = 0.55f + 0.45f * (1f - i.toFloat() / plan.extrusionLayerCount.toFloat())
                    layerPaint.color = Color.argb(
                        alphaInt,
                        (Color.red(extrusionArgb) * shade).roundToInt().coerceIn(0, 255),
                        (Color.green(extrusionArgb) * shade).roundToInt().coerceIn(0, 255),
                        (Color.blue(extrusionArgb) * shade).roundToInt().coerceIn(0, 255)
                    )
                    canvas.drawText(line, lineOffsetX + i * step, drawY + i * step * 1.15f, layerPaint)
                }
            }

            // Bevel / Glass specular stroke
            if (spec.bevelSize > 0.08f || plan.materialMode == DepthMaterialMode.GLASS || plan.materialMode == DepthMaterialMode.BUBBLE) {
                layerPaint.style = Paint.Style.STROKE
                layerPaint.strokeWidth = (1.0f + spec.bevelSize * 1.6f) * uiScale
                layerPaint.color = Color.WHITE
                layerPaint.alpha = ((0.42f + spec.bevelSize * 0.35f) * alphaInt).roundToInt().coerceIn(0, 255)
                canvas.drawText(line, lineOffsetX, drawY, layerPaint)
            }

            // Primary face
            canvas.drawText(line, lineOffsetX, drawY, headlinePaint)
            drawY += lineHeight
        }

        canvas.restore()
    }

    private fun wrapHeadlineLines(
        formattedHeadline: String,
        revealAnimation: DepthRevealAnimation,
        maxLineWidth: Float,
        paint: Paint
    ): List<String> {
        val words = formattedHeadline.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return listOf(formattedHeadline)
        if (revealAnimation == DepthRevealAnimation.SPLIT_HORIZON && words.size >= 2) {
            val splitIdx = (words.size + 1) / 2
            return listOf(words.take(splitIdx).joinToString(" "), words.drop(splitIdx).joinToString(" "))
        }
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        words.forEach { word ->
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (current.isEmpty() || paint.measureText(candidate) <= maxLineWidth) {
                current = StringBuilder(candidate)
            } else {
                lines.add(current.toString())
                current = StringBuilder(word)
            }
        }
        if (current.isNotEmpty()) lines.add(current.toString())
        return lines
    }

    private fun resolveActiveVisualClip(presentationTimeUs: Long): EditorClip? {
        val visualTrack = flattenedProject.tracks
            .firstOrNull { it.type.isVisualTrack && it.visible && it.clips.isNotEmpty() }
            ?: return null
        return visualTrack.clips.firstOrNull { clip ->
            val end = clip.timelineStartUs + TimelineEngine.clipDurationUs(clip)
            presentationTimeUs in clip.timelineStartUs until end
        } ?: visualTrack.clips.firstOrNull()
    }

    private fun extractActiveCutoutAt(
        clip: EditorClip,
        spec: DepthTypographySpec,
        presentationTimeUs: Long
    ): Bitmap? {
        val asset = assetMap[clip.assetId] ?: return null
        if (asset.mediaType == MediaType.AUDIO) return null

        val localSourceUs = SubjectCutoutMaskEngine.computeClipSourceTimestampUs(
            playheadUs = presentationTimeUs,
            clipTimelineStartUs = clip.timelineStartUs,
            clipSourceStartUs = clip.sourceStartUs,
            clipSpeed = clip.speed,
            clipSourceEndUs = clip.sourceEndUs
        )
        // Prefer original high-res localPath during export so the cutout edges match full video quality.
        val preferredPath = asset.localPath?.takeIf { File(it).exists() }
            ?: asset.proxyPath?.takeIf { File(it).exists() }

        val isManual = clip.cutout.enabled && clip.cutout.mode == com.kimo.core.model.CutoutMode.MANUAL_BRUSH
        return cutoutMaskEngine.extractForegroundCutoutBlocking(
            uriString = asset.uri,
            localPath = preferredPath,
            isImage = asset.mediaType == MediaType.IMAGE,
            timestampUs = localSourceUs,
            confidenceThreshold = spec.confidenceThreshold,
            edgeFeather = spec.edgeFeather,
            maxDimension = cutoutMaxDimension,
            timeoutMs = 2500L,
            manualStrokes = if (isManual) clip.cutout.manualStrokes else emptyList(),
            baseOnAutoMask = if (isManual) clip.cutout.baseOnAutoMask else true,
            trackSubjectMotion = if (isManual) clip.cutout.trackSubjectMotion else false
        )
    }

    private fun drawTransformedCutoutBitmap(
        src: Bitmap,
        clip: EditorClip,
        paint: Paint = cutoutPaint,
        offsetX: Float = 0f,
        offsetY: Float = 0f
    ) {
        val srcW = src.width.toFloat().coerceAtLeast(1f)
        val srcH = src.height.toFloat().coerceAtLeast(1f)
        val dstW = targetWidth.toFloat()
        val dstH = targetHeight.toFloat()

        // Match Media3 Transformer's scale-to-fit presentation AND mirror the active video clip's
        // transform (zoom, pan, rotation, flip) so the cutout always aligns 1:1 with the exported frame.
        val scale = minOf(dstW / srcW, dstH / srcH)
        val fittedW = srcW * scale
        val fittedH = srcH * scale
        val left = (dstW - fittedW) * 0.5f
        val top = (dstH - fittedH) * 0.5f

        val t = clip.transform
        val hasTransform = t.scaleX != 1f || t.scaleY != 1f ||
            t.translateX != 0f || t.translateY != 0f ||
            t.rotationDegrees != 0f || t.flipHorizontal || t.flipVertical

        canvas.save()
        if (offsetX != 0f || offsetY != 0f) {
            canvas.translate(offsetX, offsetY)
        }
        if (hasTransform) {
            val pivotX = dstW * t.anchorX.coerceIn(0f, 1f)
            val pivotY = dstH * t.anchorY.coerceIn(0f, 1f)
            canvas.translate(t.translateX * dstW * 0.5f, t.translateY * dstH * 0.5f)
            canvas.translate(pivotX, pivotY)
            if (t.rotationDegrees != 0f) canvas.rotate(t.rotationDegrees)
            val sx = t.scaleX * (if (t.flipHorizontal) -1f else 1f)
            val sy = t.scaleY * (if (t.flipVertical) -1f else 1f)
            canvas.scale(sx, sy)
            canvas.translate(-pivotX, -pivotY)
        }
        canvas.drawBitmap(
            src,
            Rect(0, 0, src.width, src.height),
            RectF(left, top, left + fittedW, top + fittedH),
            paint
        )
        canvas.restore()
    }

    companion object {
        /**
         * Keeps export overlays at native 1:1 resolution up to 1080p (1920px max edge),
         * downscaling only 4K/ultra-high-res exports to avoid excessive bitmap allocations.
         */
        fun computeOverlayScale(targetWidth: Int, targetHeight: Int): Float {
            val maxEdge = maxOf(targetWidth, targetHeight).coerceAtLeast(320)
            return if (maxEdge > 1920) 1920f / maxEdge.toFloat() else 1f
        }

        /**
         * Matches the live Compose preview formula (`minOf(maxW*0.21, maxH*0.24) * scaleFactor * giantBoost`)
         * so exported depth headlines render at the exact same relative size on portrait and landscape videos.
         */
        fun computeExportHeadlinePx(
            targetWidth: Float,
            targetHeight: Float,
            spec: DepthTypographySpec,
            giantBackground: Boolean
        ): Float {
            val minDim = minOf(targetWidth, targetHeight).coerceAtLeast(1f)
            val giantBoost = if (giantBackground) 1.24f else 1f
            val basePx = minOf(targetWidth * 0.21f, targetHeight * 0.24f) *
                spec.scaleFactor.coerceIn(0.55f, 1.85f) *
                giantBoost
            val minPx = (20f / 360f) * minDim
            val maxPx = (168f / 360f) * minDim
            return basePx.coerceIn(minPx, maxPx)
        }

        fun createOverlayEffect(
            context: Context,
            project: EditorProject,
            cutoutMaskEngine: SubjectCutoutMaskEngine,
            targetWidth: Int,
            targetHeight: Int
        ): OverlayEffect? {
            val activeSpecs = project.effectiveDepthTypographyItems()
                .filter { it.enabled && it.headline.isNotBlank() }
            if (activeSpecs.isEmpty()) return null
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
