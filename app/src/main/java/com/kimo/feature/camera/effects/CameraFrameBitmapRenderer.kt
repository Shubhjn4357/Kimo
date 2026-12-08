package com.kimo.feature.camera.effects

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.kimo.feature.camera.domain.model.CameraFrameCustomization
import com.kimo.feature.camera.domain.model.CameraFrameStyleId
import com.kimo.feature.camera.domain.model.MultiPanelLayoutStyle
import com.kimo.feature.camera.domain.model.MultiPanelState
import com.kimo.feature.camera.presentation.components.computeMultiPanelNormalizedRects
import com.kimo.feature.camera.sensors.CameraLiveStampData

/**
 * Hardware-independent Android Canvas renderer that bakes:
 * 1. Multi-Panel 2/3/4-frame Split & Collage layouts (respecting user's live draggable split ratios
 *    and per-panel pinch/zoom/rotate/mirror transforms + frozen slot snapshots), AND
 * 2. Any active Custom Camera Frame + Live Clock / Date / GPS Location / Compass / Altitude / Weather / EXIF stamp
 * directly onto captured JPEG bitmaps (and transparent Media3 video overlays) so saved media matches live 1:1.
 */
object CameraFrameBitmapRenderer {

    /**
     * Composes a Multi-Panel 2/3/4-frame collage bitmap from [primaryBitmap], optional [secondaryBitmap],
     * and any user-frozen [frozenSlotBitmaps] using the exact draggable ratios & slot transforms.
     */
    fun composeMultiPanelBitmap(
        primaryBitmap: Bitmap,
        secondaryBitmap: Bitmap?,
        frozenSlotBitmaps: Map<Int, Bitmap>,
        panelState: MultiPanelState
    ): Bitmap {
        val w = primaryBitmap.width.coerceAtLeast(1)
        val h = primaryBitmap.height.coerceAtLeast(1)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.parseColor("#0A0B0E"))

        val rects = computeMultiPanelNormalizedRects(panelState)
        val isPip = panelState.layout == MultiPanelLayoutStyle.TWO_PIP_FLOAT
        val gutterPx = (panelState.gutterWidthDp / 360f) * minOf(w, h)
        val cornerPx = (panelState.panelCornerRadiusDp / 360f) * minOf(w, h)
        val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(110, 255, 255, 255)
            strokeWidth = (minOf(w, h) * 0.003f).coerceAtLeast(2f)
        }

        rects.forEachIndexed { idx, norm ->
            val left = norm.left * w + if (norm.left > 0.001f && !isPip) gutterPx * 0.5f else 0f
            val top = norm.top * h + if (norm.top > 0.001f && !isPip) gutterPx * 0.5f else 0f
            val right = norm.right * w - if (norm.right < 0.999f && !isPip) gutterPx * 0.5f else 0f
            val bottom = norm.bottom * h - if (norm.bottom < 0.999f && !isPip) gutterPx * 0.5f else 0f
            val slotRect = RectF(left, top, right.coerceAtLeast(left + 8f), bottom.coerceAtLeast(top + 8f))
            val source = frozenSlotBitmaps[idx]
                ?: if (idx == 1 && secondaryBitmap != null) secondaryBitmap else primaryBitmap
            val transform = panelState.transformFor(idx)

            canvas.save()
            if (isPip && idx == 1 && kotlin.math.abs(panelState.pipRotationDeg) > 0.2f) {
                canvas.rotate(panelState.pipRotationDeg, slotRect.centerX(), slotRect.centerY())
            }
            val clipPath = Path().apply {
                val r = if (isPip && idx == 1) cornerPx * 1.4f else cornerPx
                addRoundRect(slotRect, r, r, Path.Direction.CW)
            }
            canvas.clipPath(clipPath)

            // Center-crop source into slotRect + apply user pinch-zoom, rotation, pan, and mirror
            val srcW = source.width.toFloat().coerceAtLeast(1f)
            val srcH = source.height.toFloat().coerceAtLeast(1f)
            val baseScale = maxOf(slotRect.width() / srcW, slotRect.height() / srcH)
            val matrix = Matrix().apply {
                postTranslate(-srcW * 0.5f, -srcH * 0.5f)
                val sx = baseScale * transform.scale * if (transform.mirrored) -1f else 1f
                val sy = baseScale * transform.scale
                postScale(sx, sy)
                if (kotlin.math.abs(transform.rotationDeg) > 0.1f) {
                    postRotate(transform.rotationDeg)
                }
                postTranslate(
                    slotRect.centerX() + transform.offsetXNorm * slotRect.width(),
                    slotRect.centerY() + transform.offsetYNorm * slotRect.height()
                )
            }
            canvas.drawBitmap(source, matrix, bitmapPaint)
            canvas.restore()

            if (isPip && idx == 1) {
                canvas.save()
                canvas.rotate(panelState.pipRotationDeg, slotRect.centerX(), slotRect.centerY())
                canvas.drawRoundRect(slotRect, cornerPx * 1.4f, cornerPx * 1.4f, borderPaint)
                canvas.restore()
            }
        }
        return out
    }

    /**
     * Bakes the active [CameraFrameCustomization] and real [CameraLiveStampData] (clock, date,
     * GPS city/coordinates, compass, altitude, weather, EXIF, and user custom caption) onto [source].
     */
    fun applyFrameOverlay(
        source: Bitmap,
        customization: CameraFrameCustomization,
        stampData: CameraLiveStampData,
        exifSummary: String = "24mm · f/1.8"
    ): Bitmap {
        if (!customization.isActive) return source
        val w = source.width.coerceAtLeast(1)
        val h = source.height.coerceAtLeast(1)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        // Draw underlying photo with optional user pinch/rotate/pan feed transform
        val photoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val feedMatrix = Matrix().apply {
            postTranslate(-w * 0.5f, -h * 0.5f)
            postScale(customization.feedScale, customization.feedScale)
            if (kotlin.math.abs(customization.feedRotationDeg) > 0.1f) {
                postRotate(customization.feedRotationDeg)
            }
            postTranslate(
                w * 0.5f + customization.feedOffsetXNorm * w,
                h * 0.5f + customization.feedOffsetYNorm * h
            )
        }
        canvas.drawColor(Color.BLACK)
        canvas.drawBitmap(source, feedMatrix, photoPaint)

        drawFrameOverlayLayer(
            canvas = canvas,
            w = w.toFloat(),
            h = h.toFloat(),
            customization = customization,
            stampData = stampData,
            exifSummary = exifSummary
        )
        return out
    }

    /**
     * Draws ONLY the transparent hollow frame borders and live typographic telemetry stamps onto [canvas].
     * Shared by both still JPEG baking and Media3 [BitmapOverlay] video export.
     */
    fun drawFrameOverlayLayer(
        canvas: Canvas,
        w: Float,
        h: Float,
        customization: CameraFrameCustomization,
        stampData: CameraLiveStampData,
        exifSummary: String = "24mm · f/1.8"
    ) {
        if (!customization.isActive) return
        val unit = minOf(w, h)
        val spec = customization.spec
        val borderArgb = customization.effectiveBorderHex.toInt()
        val accentArgb = customization.effectiveAccentHex.toInt()
        val borderAlpha = Color.alpha(borderArgb)
        val isLightBorder = borderAlpha > 120 &&
            (0.299f * Color.red(borderArgb) + 0.587f * Color.green(borderArgb) + 0.114f * Color.blue(borderArgb)) > 140f
        val textArgb = if (isLightBorder) Color.rgb(20, 21, 24) else Color.rgb(246, 247, 249)
        val mutedTextArgb = Color.argb(180, Color.red(textArgb), Color.green(textArgb), Color.blue(textArgb))
        val thick = customization.borderThicknessScale.coerceIn(0.55f, 1.65f)
        val cornerPx = (customization.cornerRadiusDp / 360f) * unit

        fun drawHollowBorder(l: Float, t: Float, r: Float, b: Float, rad: Float = cornerPx) {
            if (borderAlpha <= 5) return
            val p = Path().apply {
                fillType = Path.FillType.EVEN_ODD
                addRect(0f, 0f, w, h, Path.Direction.CW)
                addRoundRect(
                    RectF(l, t, w - r, h - b),
                    rad,
                    rad,
                    Path.Direction.CW
                )
            }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = borderArgb
            }
            canvas.drawPath(p, fillPaint)
        }

        // Structural border drawing matching CameraLiveFrameOverlay
        when (spec.id) {
            CameraFrameStyleId.POLAROID_CLASSIC,
            CameraFrameStyleId.POLAROID_BLACK -> {
                drawHollowBorder(unit * 0.055f * thick, unit * 0.068f * thick, unit * 0.055f * thick, unit * 0.23f * thick, cornerPx * 0.35f)
            }
            CameraFrameStyleId.ANAMORPHIC_239 -> {
                val barH = h * 0.145f * thick.coerceIn(0.65f, 1.35f)
                val p = Paint().apply { color = borderArgb }
                canvas.drawRect(0f, 0f, w, barH, p)
                canvas.drawRect(0f, h - barH, w, h, p)
            }
            CameraFrameStyleId.KODAK_35MM_SPROCKET,
            CameraFrameStyleId.CONTACT_SHEET_PRO -> {
                val strip = unit * 0.095f * thick
                val tb = unit * 0.055f * thick
                drawHollowBorder(strip, tb, strip, tb, cornerPx * 0.2f)
                val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(46, 255, 255, 255) }
                val holeW = strip * 0.44f
                val holeH = holeW * 1.38f
                var y = tb * 0.5f
                while (y + holeH < h - tb * 0.3f) {
                    canvas.drawRoundRect(RectF((strip - holeW) * 0.5f, y, (strip + holeW) * 0.5f, y + holeH), 6f, 6f, holePaint)
                    canvas.drawRoundRect(RectF(w - strip + (strip - holeW) * 0.5f, y, w - (strip - holeW) * 0.5f, y + holeH), 6f, 6f, holePaint)
                    y += holeH * 1.85f
                }
            }
            CameraFrameStyleId.QUARTZ_DATE_98,
            CameraFrameStyleId.VOGUE_COVER,
            CameraFrameStyleId.WEATHER_GEO_CARD,
            CameraFrameStyleId.DOC_LOWER_THIRD,
            CameraFrameStyleId.LAT_LON_STAMP_CORNER,
            CameraFrameStyleId.VHS_REC_TIME,
            CameraFrameStyleId.ARRI_MONITOR_HUD,
            CameraFrameStyleId.CYBER_TELEMETRY_HUD -> Unit
            else -> {
                drawHollowBorder(unit * 0.048f * thick, unit * 0.075f * thick, unit * 0.048f * thick, unit * 0.165f * thick, cornerPx * 0.45f)
            }
        }

        // Typographic stamps (live clock, date, GPS city, compass, altitude, weather, EXIF, custom caption)
        val clockText = if (customization.showClockStamp) stampData.formattedClock(customization.use24HourClock) else ""
        val dateText = if (customization.showDateStamp) stampData.formattedDate() else ""
        val placeText = if (customization.showLocationStamp && stampData.locationPermissionGranted) {
            stampData.formattedPlace(fallback = "")
        } else ""
        val compassText = if (customization.showCompassStamp) stampData.formattedCompass().orEmpty() else ""
        val altText = if (customization.showAltitudeStamp) stampData.formattedAltitude().orEmpty() else ""
        val weatherText = if (customization.showWeatherStamp) stampData.formattedWeather().orEmpty() else ""
        val caption = customization.effectiveCaption

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (spec.id == CameraFrameStyleId.QUARTZ_DATE_98) accentArgb else textArgb
            textSize = unit * 0.042f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setShadowLayer(unit * 0.008f, 0f, unit * 0.003f, Color.argb(140, 0, 0, 0))
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedTextArgb
            textSize = unit * 0.026f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            setShadowLayer(unit * 0.006f, 0f, unit * 0.002f, Color.argb(120, 0, 0, 0))
        }

        if (spec.id == CameraFrameStyleId.QUARTZ_DATE_98) {
            titlePaint.textAlign = Paint.Align.RIGHT
            val stamp = listOf(stampData.formattedQuartzDate(), clockText).filter { it.isNotBlank() }.joinToString("  ")
            canvas.drawText(stamp, w - unit * 0.06f, h - unit * 0.06f, titlePaint)
        } else if (spec.id == CameraFrameStyleId.VOGUE_COVER) {
            titlePaint.textAlign = Paint.Align.CENTER
            titlePaint.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            titlePaint.textSize = unit * 0.095f
            titlePaint.color = accentArgb
            canvas.drawText(caption.ifBlank { "KIMO STUDIO" }.uppercase(), w * 0.5f, unit * 0.14f, titlePaint)
        } else {
            val primaryLine = caption.ifBlank { placeText.ifBlank { clockText } }
            val subLine = listOfNotNull(
                placeText.takeIf { it.isNotBlank() && it != primaryLine },
                weatherText.takeIf { it.isNotBlank() },
                compassText.takeIf { it.isNotBlank() },
                altText.takeIf { it.isNotBlank() },
                dateText.takeIf { it.isNotBlank() },
                clockText.takeIf { it.isNotBlank() && it != primaryLine },
                exifSummary.takeIf { spec.usesExif && customization.showExifStamp }
            ).take(4).joinToString(" · ")

            val centered = spec.id in setOf(
                CameraFrameStyleId.POLAROID_CLASSIC,
                CameraFrameStyleId.POLAROID_BLACK,
                CameraFrameStyleId.MUSEUM_MATTE,
                CameraFrameStyleId.PHOTOBOOTH_STRIP
            )
            titlePaint.textAlign = if (centered) Paint.Align.CENTER else Paint.Align.LEFT
            subPaint.textAlign = titlePaint.textAlign
            val anchorX = if (centered) w * 0.5f else unit * 0.065f
            val baseY = h - unit * 0.075f
            if (primaryLine.isNotBlank()) {
                canvas.drawText(primaryLine, anchorX, baseY, titlePaint)
            }
            if (subLine.isNotBlank()) {
                canvas.drawText(subLine, anchorX, baseY + unit * 0.036f, subPaint)
            }
        }
    }
}
