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
import android.graphics.BlurMaskFilter
import android.graphics.Camera
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.PorterDuffColorFilter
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
import com.kimo.core.model.EditorProject
import com.kimo.core.model.MediaType
import com.kimo.core.timeline.TimelineEngine
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Hardware-accelerated Media3 [BitmapOverlay] that bakes all 25 parameter-driven
 * Depth Typography templates AND ML Kit foreground subject alpha cutouts directly
 * into exported MP4 frames with parity to the live Studio preview.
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

    private val spec: DepthTypographySpec = project.depthTypography
    private val plan: DepthRenderModulePlan = DepthTextTemplateEngine.resolveModulePlan(spec)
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
    private val layerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = headlineTypeface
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
        val signature = DepthTextTemplateEngine.specRenderSignature(
            spec = spec,
            quantizedAnimStep = quantizedAnimStep,
            cutoutBucketMs = cutoutBucketMs
        )
        if (signature == lastFrameSignature) {
            return frameBitmap
        }
        lastFrameSignature = signature

        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

        // Optional Volumetric light beams behind text
        if (plan.lightingMode == DepthLightingMode.VOLUMETRIC) {
            drawVolumetricRays(rawProgress)
        }

        // LAYER 2: Draw parameter-driven typography behind subject
        drawEditorialTypography(rawProgress, eased)

        // LAYER 3: Composite Subject Shadow, Rim Halo, and ML Kit foreground cutout
        if (plan.requiresForegroundCutout) {
            val cutout = extractActiveCutoutAt(presentationTimeUs)
            if (cutout != null && !cutout.isRecycled) {
                drawSubjectShadowAndRim(cutout)
                drawCenterCropBitmap(cutout, cutoutPaint, 0f, 0f)
            }
        }

        // LAYER 4: SPLIT_SANDWICH front kicker floating in front of subject
        if (plan.splitSandwich && spec.kicker.isNotBlank()) {
            drawSplitSandwichFrontKicker(eased)
        }

        return frameBitmap
    }

    private fun drawVolumetricRays(progress: Float) {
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

    private fun drawSubjectShadowAndRim(cutout: Bitmap) {
        val accentArgb = spec.accentColorHex.toInt()
        if (plan.subjectShadowEnabled) {
            val alpha = ((0.35f + spec.shadowOpacity.coerceIn(0f, 1f) * 0.55f) * 255f).roundToInt().coerceIn(50, 225)
            shadowCutoutPaint.colorFilter = PorterDuffColorFilter(Color.argb(alpha, 0, 0, 0), PorterDuff.Mode.SRC_IN)
            drawCenterCropBitmap(cutout, shadowCutoutPaint, 16f, 20f)
            shadowCutoutPaint.colorFilter = null
        }
        if (plan.subjectEdgeRimEnabled) {
            val rimAlpha = ((0.45f + spec.glowIntensity.coerceIn(0.1f, 1f) * 0.45f) * 255f).roundToInt().coerceIn(80, 240)
            shadowCutoutPaint.colorFilter = PorterDuffColorFilter(
                Color.argb(rimAlpha, Color.red(accentArgb), Color.green(accentArgb), Color.blue(accentArgb)),
                PorterDuff.Mode.SRC_IN
            )
            drawCenterCropBitmap(cutout, shadowCutoutPaint, -6f, 0f)
            drawCenterCropBitmap(cutout, shadowCutoutPaint, 6f, 0f)
            shadowCutoutPaint.colorFilter = null
        }
    }

    private fun drawSplitSandwichFrontKicker(eased: Float) {
        val w = targetWidth.toFloat()
        val h = targetHeight.toFloat()
        val baseTextPx = (w * 0.21f * spec.scaleFactor.coerceIn(0.65f, 1.65f)).coerceIn(w * 0.09f, w * 0.34f)
        val kickerPx = (baseTextPx * 0.28f).coerceIn(22f, baseTextPx * 0.34f)
        val centerX = w * spec.horizontalBias.coerceIn(0.05f, 0.95f)
        val frontY = h * (spec.verticalBias + 0.30f).coerceIn(0.05f, 0.95f)
        kickerPaint.textSize = kickerPx
        kickerPaint.letterSpacing = 0.24f
        kickerPaint.color = spec.accentColorHex.toInt()
        kickerPaint.alpha = (eased * 255f).roundToInt().coerceIn(0, 255)
        kickerPaint.setShadowLayer(14f, 0f, 4f, Color.argb(180, 0, 0, 0))
        val text = if (spec.uppercase) spec.kicker.trim().uppercase() else spec.kicker.trim()
        canvas.drawText(text, centerX, frontY, kickerPaint)
    }

    private fun drawEditorialTypography(rawProgress: Float, eased: Float) {
        val w = targetWidth.toFloat()
        val h = targetHeight.toFloat()
        val giantBoost = if (plan.giantBackground) 1.24f else 1f

        val baseTextPx = (w * 0.21f * spec.scaleFactor.coerceIn(0.55f, 1.85f) * giantBoost)
            .coerceIn(w * 0.09f, w * 0.42f)
        val kickerPx = (baseTextPx * 0.24f).coerceIn(18f, baseTextPx * 0.30f)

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
            animTy += sin(rawProgress * PI.toFloat() * 3f) * (spec.distortionAmount * 9f)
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

        headlinePaint.textSize = baseTextPx
        headlinePaint.letterSpacing = spec.letterSpacingEm.coerceIn(-0.02f, 0.25f)
        headlinePaint.alpha = alphaInt
        headlinePaint.style = Paint.Style.FILL
        headlinePaint.shader = LinearGradient(
            0f, -baseTextPx, 0f, baseTextPx, gradColors, null, Shader.TileMode.CLAMP
        )
        headlinePaint.maskFilter = if (plan.depthBlurActive) {
            BlurMaskFilter((spec.blurRadius * 14f).coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
        } else {
            null
        }
        if (plan.lightingMode != DepthLightingMode.NONE) {
            val glowAlpha = ((0.38f + spec.glowIntensity.coerceIn(0f, 1f) * 0.55f) * pulseFactor * 255f)
                .roundToInt().coerceIn(45, 240)
            val glowColor = Color.argb(glowAlpha, Color.red(accentArgb), Color.green(accentArgb), Color.blue(accentArgb))
            headlinePaint.setShadowLayer(22f + spec.glowIntensity * 30f, 0f, 0f, glowColor)
        } else if (spec.shadowOpacity > 0.03f) {
            val shadowAlpha = (spec.shadowOpacity.coerceIn(0f, 1f) * 200f).roundToInt()
            headlinePaint.setShadowLayer(16f + spec.shadowOpacity * 12f, 0f, 6f, Color.argb(shadowAlpha, 0, 0, 0))
        } else {
            headlinePaint.clearShadowLayer()
        }

        canvas.save()
        canvas.translate(centerX + animTx, centerY + animTy)
        canvas.rotate(spec.rotationDegrees + spec.perspectiveZ)

        // Perspective 3D rotation via Android Camera Matrix (isometric / floor / wall)
        if (plan.perspectiveActive) {
            perspectiveCamera.save()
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

        if (spec.kicker.isNotBlank() && !plan.splitSandwich) {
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
                    canvas.drawText(line, lineOffsetX, drawY + i * 16f, layerPaint)
                }
            }

            // Glitch RGB split
            if (plan.distortionMode == DepthDistortionMode.GLITCH && spec.distortionAmount > 0.05f) {
                val split = 12f * spec.distortionAmount.coerceIn(0.1f, 1f)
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
                val step = 3.2f * (0.5f + spec.extrusionDepth)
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
                layerPaint.strokeWidth = 3f + spec.bevelSize * 5f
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

    private fun drawCenterCropBitmap(
        src: Bitmap,
        paint: Paint = cutoutPaint,
        offsetX: Float = 0f,
        offsetY: Float = 0f
    ) {
        val srcW = src.width.toFloat().coerceAtLeast(1f)
        val srcH = src.height.toFloat().coerceAtLeast(1f)
        val dstW = targetWidth.toFloat()
        val dstH = targetHeight.toFloat()

        // Match Media3 Transformer's scale-to-fit presentation so cutout aligns 1:1 with video
        val scale = minOf(dstW / srcW, dstH / srcH)
        val fittedW = srcW * scale
        val fittedH = srcH * scale
        val left = (dstW - fittedW) * 0.5f + offsetX
        val top = (dstH - fittedH) * 0.5f + offsetY

        canvas.drawBitmap(
            src,
            Rect(0, 0, src.width, src.height),
            RectF(left, top, left + fittedW, top + fittedH),
            paint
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
