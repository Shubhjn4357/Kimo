package com.kimo.feature.camera.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.design.tokens.JetBrainsMonoFontFamily
import com.kimo.feature.camera.domain.model.CameraFrameCustomization
import com.kimo.feature.camera.domain.model.CameraFrameStyleId
import com.kimo.feature.camera.sensors.CameraLiveStampData

/**
 * High-precision live-rendered Camera Frame & Stamp Overlay supporting all 33 built-in styles.
 *
 * Uses hollow even-odd [Path] masks for borders so the underlying live CameraX viewfinder remains
 * 100% live and unobstructed inside the cutout while rendering authentic film sprockets, Polaroid
 * mats, Leica EXIF footers, Nothing dot-matrix headers, quartz LED clocks, and GPS stamps at 60/120fps.
 *
 * Renders seamlessly in BOTH full-screen viewfinder mode AND compact Nothing-style preview cards.
 */
@Composable
fun CameraLiveFrameOverlay(
    customization: CameraFrameCustomization,
    stampData: CameraLiveStampData,
    exifSummary: String = "24mm · f/1.8 · ISO 100",
    horizonTiltDeg: Float = 0f,
    isCompactPreviewCard: Boolean = false,
    onRequestLocationPermission: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (!customization.isActive) return

    val spec = customization.spec
    val borderColor = Color(customization.effectiveBorderHex)
    val accentColor = Color(customization.effectiveAccentHex)
    val isLightBorder = borderColor.alpha > 0.4f && borderColor.luminance() > 0.48f
    val onBorderText = if (isLightBorder) Color(0xFF141518) else Color(0xFFF6F7F9)
    val mutedOnBorder = onBorderText.copy(alpha = 0.65f)
    val thick = customization.borderThicknessScale.coerceIn(0.55f, 1.65f)
    val scaleFactor = if (isCompactPreviewCard) 0.46f else 1.0f

    val clockText = if (customization.showClockStamp) {
        stampData.formattedClock(use24Hour = customization.use24HourClock, includeSeconds = !isCompactPreviewCard && (
            spec.id == CameraFrameStyleId.SWISS_CLOCK_MINIMAL ||
                spec.id == CameraFrameStyleId.VHS_REC_TIME ||
                spec.id == CameraFrameStyleId.NEON_DIGITAL_WATCH
            ))
    } else ""
    val dateText = if (customization.showDateStamp) stampData.formattedDate() else ""
    val placeText = if (customization.showLocationStamp) {
        stampData.formattedPlace(fallback = if (isCompactPreviewCard) "LOC STAMP" else "Tap for Location")
    } else ""
    val coordsText = if (customization.showLocationStamp) stampData.formattedCoordinates() else ""
    val compassText = if (customization.showCompassStamp && !isCompactPreviewCard) stampData.formattedCompass().orEmpty() else ""
    val altitudeText = if (customization.showAltitudeStamp && !isCompactPreviewCard) stampData.formattedAltitude().orEmpty() else ""
    val weatherText = if (customization.showWeatherStamp) stampData.formattedWeather().orEmpty() else ""
    val caption = customization.effectiveCaption

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .then(if (!isCompactPreviewCard) Modifier.testTag("camera_active_frame_overlay") else Modifier)
    ) {
        val wDp = maxWidth
        val hDp = maxHeight
        val cornerPxBase = customization.cornerRadiusDp * scaleFactor

        // 1. Structural frame Canvas (hollow borders, film sprockets, letterboxing, reticles, washi tape, stamps)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val unit = minOf(w, h)
            val cornerPx = (cornerPxBase.dp.toPx()).coerceAtMost(unit * 0.16f)

            fun drawHollowFrame(
                leftInset: Float,
                topInset: Float,
                rightInset: Float,
                bottomInset: Float,
                color: Color = borderColor,
                innerRadius: Float = cornerPx
            ) {
                if (color.alpha <= 0.01f) return
                val path = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(0f, 0f, w, h))
                    addRoundRect(
                        RoundRect(
                            left = leftInset.coerceIn(0f, w * 0.45f),
                            top = topInset.coerceIn(0f, h * 0.45f),
                            right = (w - rightInset).coerceIn(w * 0.55f, w),
                            bottom = (h - bottomInset).coerceIn(h * 0.55f, h),
                            cornerRadius = CornerRadius(innerRadius, innerRadius)
                        )
                    )
                }
                drawPath(path = path, color = color)
            }

            when (spec.id) {
                CameraFrameStyleId.NONE -> Unit

                CameraFrameStyleId.POLAROID_CLASSIC,
                CameraFrameStyleId.POLAROID_BLACK -> {
                    val side = unit * 0.055f * thick
                    val top = unit * 0.068f * thick
                    val bottom = unit * 0.23f * thick
                    drawHollowFrame(side, top, side, bottom, innerRadius = cornerPx * 0.35f)
                    drawRect(
                        color = onBorderText.copy(alpha = 0.14f),
                        topLeft = Offset(side, top),
                        size = Size(w - side * 2f, h - top - bottom),
                        style = Stroke(width = 1.2.dp.toPx() * scaleFactor)
                    )
                }

                CameraFrameStyleId.POSTCARD_CITY,
                CameraFrameStyleId.PASSPORT_TRAVEL,
                CameraFrameStyleId.MUSEUM_MATTE,
                CameraFrameStyleId.DAILY_DISPATCH,
                CameraFrameStyleId.SWISS_CLOCK_MINIMAL -> {
                    val side = unit * 0.052f * thick
                    val top = unit * 0.105f * thick
                    val bottom = unit * 0.175f * thick
                    drawHollowFrame(side, top, side, bottom, innerRadius = cornerPx * 0.3f)
                    // Inner double museum hairline
                    val inset2 = side * 0.85f
                    drawRect(
                        color = accentColor.copy(alpha = 0.48f),
                        topLeft = Offset(inset2, top - side * 0.15f),
                        size = Size(w - inset2 * 2f, h - top - bottom + side * 0.3f),
                        style = Stroke(width = 1.dp.toPx() * scaleFactor)
                    )
                    if (spec.id == CameraFrameStyleId.PASSPORT_TRAVEL) {
                        // Circular vintage passport cancellation seal
                        val sealRadius = unit * 0.095f
                        val sealCenter = Offset(w - side - sealRadius * 0.7f, h - bottom * 0.52f)
                        drawCircle(
                            color = accentColor.copy(alpha = 0.72f),
                            radius = sealRadius,
                            center = sealCenter,
                            style = Stroke(
                                width = 1.8.dp.toPx() * scaleFactor,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f * scaleFactor, 5f * scaleFactor))
                            )
                        )
                        drawCircle(
                            color = accentColor.copy(alpha = 0.55f),
                            radius = sealRadius * 0.72f,
                            center = sealCenter,
                            style = Stroke(width = 1.dp.toPx() * scaleFactor)
                        )
                    }
                }

                CameraFrameStyleId.LEICA_GALLERY_BAR,
                CameraFrameStyleId.PHOTOBOOTH_STRIP -> {
                    val side = unit * 0.036f * thick
                    val top = unit * 0.042f * thick
                    val bottom = unit * 0.165f * thick
                    drawHollowFrame(side, top, side, bottom, innerRadius = cornerPx * 0.25f)
                    if (spec.id == CameraFrameStyleId.LEICA_GALLERY_BAR) {
                        drawCircle(
                            color = accentColor,
                            radius = unit * 0.022f,
                            center = Offset(side + unit * 0.034f, h - bottom * 0.50f)
                        )
                    }
                }

                CameraFrameStyleId.KODAK_35MM_SPROCKET,
                CameraFrameStyleId.CONTACT_SHEET_PRO -> {
                    val strip = unit * 0.095f * thick
                    val tb = unit * 0.055f * thick
                    drawHollowFrame(strip, tb, strip, tb, innerRadius = cornerPx * 0.2f)
                    // Draw crisp translucent film sprocket perforations down both sides
                    val holeW = strip * 0.44f
                    val holeH = holeW * 1.38f
                    val holeGap = holeH * 1.85f
                    var y = tb * 0.5f
                    while (y + holeH < h - tb * 0.3f) {
                        val leftX = (strip - holeW) * 0.5f
                        val rightX = w - strip + (strip - holeW) * 0.5f
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.16f),
                            topLeft = Offset(leftX, y),
                            size = Size(holeW, holeH),
                            cornerRadius = CornerRadius(3.dp.toPx() * scaleFactor)
                        )
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.16f),
                            topLeft = Offset(rightX, y),
                            size = Size(holeW, holeH),
                            cornerRadius = CornerRadius(3.dp.toPx() * scaleFactor)
                        )
                        y += holeGap
                    }
                }

                CameraFrameStyleId.FUJI_MEDIUM_120 -> {
                    val side = unit * 0.062f * thick
                    val tb = unit * 0.088f * thick
                    drawHollowFrame(side, tb, side, tb, innerRadius = 2.dp.toPx())
                    // Film rebate registration notches
                    drawLine(
                        color = accentColor.copy(alpha = 0.85f),
                        start = Offset(side, tb - 6.dp.toPx() * scaleFactor),
                        end = Offset(w - side, tb - 6.dp.toPx() * scaleFactor),
                        strokeWidth = 1.dp.toPx() * scaleFactor
                    )
                }

                CameraFrameStyleId.SUPER_8_GATE -> {
                    val side = unit * 0.065f * thick
                    val tb = unit * 0.095f * thick
                    drawHollowFrame(side, tb, side, tb, innerRadius = unit * 0.085f)
                    // Film gate notch on left margin
                    drawRoundRect(
                        color = accentColor.copy(alpha = 0.85f),
                        topLeft = Offset(side * 0.22f, h * 0.44f),
                        size = Size(side * 0.55f, h * 0.12f),
                        cornerRadius = CornerRadius(4.dp.toPx() * scaleFactor)
                    )
                }

                CameraFrameStyleId.ANAMORPHIC_239 -> {
                    val barH = h * 0.145f * thick.coerceIn(0.65f, 1.35f)
                    drawRect(color = borderColor, topLeft = Offset.Zero, size = Size(w, barH))
                    drawRect(color = borderColor, topLeft = Offset(0f, h - barH), size = Size(w, barH))
                    drawLine(
                        color = accentColor.copy(alpha = 0.42f),
                        start = Offset(0f, barH),
                        end = Offset(w, barH),
                        strokeWidth = 0.8.dp.toPx()
                    )
                    drawLine(
                        color = accentColor.copy(alpha = 0.42f),
                        start = Offset(0f, h - barH),
                        end = Offset(w, h - barH),
                        strokeWidth = 0.8.dp.toPx()
                    )
                }

                CameraFrameStyleId.DIRECTOR_CLAPPER -> {
                    val topBar = h * 0.11f * thick.coerceIn(0.7f, 1.3f)
                    val bottomBar = h * 0.09f * thick.coerceIn(0.7f, 1.3f)
                    drawRect(color = borderColor, topLeft = Offset.Zero, size = Size(w, topBar))
                    drawRect(color = borderColor, topLeft = Offset(0f, h - bottomBar), size = Size(w, bottomBar))
                    // Classic diagonal clapper stripes along top bar
                    val stripeH = topBar * 0.34f
                    val step = unit * 0.09f
                    var x = -stripeH
                    var toggle = true
                    while (x < w + stripeH) {
                        if (toggle) {
                            val p = Path().apply {
                                moveTo(x, 0f)
                                lineTo(x + step * 0.55f, 0f)
                                lineTo(x + step * 0.25f, stripeH)
                                lineTo(x - step * 0.30f, stripeH)
                                close()
                            }
                            drawPath(p, color = accentColor.copy(alpha = 0.9f))
                        }
                        toggle = !toggle
                        x += step * 0.65f
                    }
                }

                CameraFrameStyleId.NOTHING_DOT_MATRIX -> {
                    val side = unit * 0.042f * thick
                    val top = unit * 0.11f * thick
                    val bottom = unit * 0.145f * thick
                    drawHollowFrame(side, top, side, bottom, innerRadius = cornerPx)
                    // Signature Nothing Red dot + dotted technical divider
                    drawCircle(
                        color = accentColor,
                        radius = 4.5.dp.toPx() * scaleFactor,
                        center = Offset(w - side - 12.dp.toPx() * scaleFactor, top * 0.54f)
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.28f),
                        start = Offset(side, h - bottom + 6.dp.toPx() * scaleFactor),
                        end = Offset(w - side, h - bottom + 6.dp.toPx() * scaleFactor),
                        strokeWidth = 1.2.dp.toPx() * scaleFactor,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f * scaleFactor, 7f * scaleFactor))
                    )
                }

                CameraFrameStyleId.COMIC_MANGA_GUTTER -> {
                    val side = unit * 0.048f * thick
                    drawHollowFrame(side, side, side, side * 1.4f, innerRadius = 2.dp.toPx())
                    // Bold black ink comic outline
                    drawRect(
                        color = accentColor,
                        topLeft = Offset(side, side),
                        size = Size(w - side * 2f, h - side * 2.4f),
                        style = Stroke(width = 3.2.dp.toPx() * scaleFactor)
                    )
                }

                CameraFrameStyleId.SCRAPBOOK_TAPE -> {
                    val side = unit * 0.056f * thick
                    val top = unit * 0.075f * thick
                    val bottom = unit * 0.165f * thick
                    drawHollowFrame(side, top, side, bottom, innerRadius = 4.dp.toPx())
                    // Angled translucent washi masking tape strips on top corners
                    val tapeW = unit * 0.18f
                    val tapeH = unit * 0.045f
                    rotate(-24f, pivot = Offset(side * 1.4f, top * 1.05f)) {
                        drawRoundRect(
                            color = accentColor.copy(alpha = 0.52f),
                            topLeft = Offset(side * 0.2f, top * 0.72f),
                            size = Size(tapeW, tapeH),
                            cornerRadius = CornerRadius(3.dp.toPx())
                        )
                    }
                    rotate(22f, pivot = Offset(w - side * 1.4f, top * 1.05f)) {
                        drawRoundRect(
                            color = accentColor.copy(alpha = 0.52f),
                            topLeft = Offset(w - side * 0.2f - tapeW, top * 0.72f),
                            size = Size(tapeW, tapeH),
                            cornerRadius = CornerRadius(3.dp.toPx())
                        )
                    }
                }

                CameraFrameStyleId.FLIP_CLOCK_MONO,
                CameraFrameStyleId.SUNDIAL_GOLDEN_HOUR,
                CameraFrameStyleId.NEON_DIGITAL_WATCH,
                CameraFrameStyleId.GPS_FIELD_LOG,
                CameraFrameStyleId.ROADTRIP_MILEPOST,
                CameraFrameStyleId.DISPOSABLE_01,
                CameraFrameStyleId.VINYL_ALBUM_SLEEVE -> {
                    val side = unit * 0.044f * thick
                    val top = unit * 0.07f * thick
                    val bottom = unit * 0.155f * thick
                    drawHollowFrame(side, top, side, bottom, innerRadius = cornerPx * 0.7f)
                    drawRoundRect(
                        color = accentColor.copy(alpha = if (spec.id == CameraFrameStyleId.NEON_DIGITAL_WATCH) 0.85f else 0.36f),
                        topLeft = Offset(side, top),
                        size = Size(w - side * 2f, h - top - bottom),
                        cornerRadius = CornerRadius(cornerPx * 0.7f, cornerPx * 0.7f),
                        style = Stroke(width = 1.4.dp.toPx() * scaleFactor)
                    )
                }

                CameraFrameStyleId.ARRI_MONITOR_HUD,
                CameraFrameStyleId.CYBER_TELEMETRY_HUD,
                CameraFrameStyleId.VHS_REC_TIME -> {
                    val inset = unit * 0.065f
                    val arm = unit * 0.075f
                    val strokeW = 2.dp.toPx() * scaleFactor
                    val c = accentColor.copy(alpha = 0.86f)
                    // Precision L-shaped corner brackets
                    // Top-Left
                    drawLine(c, Offset(inset, inset), Offset(inset + arm, inset), strokeW, StrokeCap.Square)
                    drawLine(c, Offset(inset, inset), Offset(inset, inset + arm), strokeW, StrokeCap.Square)
                    // Top-Right
                    drawLine(c, Offset(w - inset, inset), Offset(w - inset - arm, inset), strokeW, StrokeCap.Square)
                    drawLine(c, Offset(w - inset, inset), Offset(w - inset, inset + arm), strokeW, StrokeCap.Square)
                    // Bottom-Left
                    drawLine(c, Offset(inset, h - inset), Offset(inset + arm, h - inset), strokeW, StrokeCap.Square)
                    drawLine(c, Offset(inset, h - inset), Offset(inset, h - inset - arm), strokeW, StrokeCap.Square)
                    // Bottom-Right
                    drawLine(c, Offset(w - inset, h - inset), Offset(w - inset - arm, h - inset), strokeW, StrokeCap.Square)
                    drawLine(c, Offset(w - inset, h - inset), Offset(w - inset, h - inset - arm), strokeW, StrokeCap.Square)

                    if (spec.id == CameraFrameStyleId.CYBER_TELEMETRY_HUD) {
                        // Subtle center crosshair ticks
                        val cx = w * 0.5f
                        val cy = h * 0.5f
                        val r = unit * 0.04f
                        drawLine(c.copy(alpha = 0.45f), Offset(cx - r, cy), Offset(cx - r * 0.35f, cy), 1.2.dp.toPx())
                        drawLine(c.copy(alpha = 0.45f), Offset(cx + r * 0.35f, cy), Offset(cx + r, cy), 1.2.dp.toPx())
                        drawLine(c.copy(alpha = 0.45f), Offset(cx, cy - r), Offset(cx, cy - r * 0.35f), 1.2.dp.toPx())
                        drawLine(c.copy(alpha = 0.45f), Offset(cx, cy + r * 0.35f), Offset(cx, cy + r), 1.2.dp.toPx())
                    }
                }

                CameraFrameStyleId.QUARTZ_DATE_98,
                CameraFrameStyleId.WEATHER_GEO_CARD,
                CameraFrameStyleId.LAT_LON_STAMP_CORNER,
                CameraFrameStyleId.VOGUE_COVER,
                CameraFrameStyleId.DOC_LOWER_THIRD -> {
                    // Frameless / editorial floating stamp overlays with optional subtle gradient readability scrim
                    if (spec.id == CameraFrameStyleId.VOGUE_COVER) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.48f),
                                0.24f to Color.Transparent
                            ),
                            size = Size(w, h * 0.24f)
                        )
                    }
                }
            }
        }

        // 2. Live Typographic Stamps, Clocks, GPS Tags, & Custom Captions
        val labelShadow = Shadow(color = Color.Black.copy(alpha = 0.72f), offset = Offset(0f, 1.5f), blurRadius = 4f)
        val monoSize = (11f * scaleFactor).coerceAtLeast(6.5f).sp
        val titleSize = (15f * scaleFactor).coerceAtLeast(8.5f).sp
        val heroSize = (24f * scaleFactor).coerceAtLeast(11f).sp
        val padH = (18f * scaleFactor).dp
        val padV = (16f * scaleFactor).dp

        when (spec.id) {
            CameraFrameStyleId.QUARTZ_DATE_98 -> {
                val quartzGlow = Shadow(color = accentColor.copy(alpha = 0.85f), offset = Offset.Zero, blurRadius = 10f)
                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = padH * 1.2f, bottom = if (isCompactPreviewCard) 12.dp else 132.dp)
                ) {
                    if (customization.showDateStamp) {
                        Text(
                            text = stampData.formattedQuartzDate(),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = (17f * scaleFactor).coerceAtLeast(8f).sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.6.sp,
                                shadow = quartzGlow
                            ),
                            color = accentColor
                        )
                    }
                    if (clockText.isNotBlank()) {
                        Text(
                            text = clockText,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = (12f * scaleFactor).coerceAtLeast(6.5f).sp,
                                letterSpacing = 1.4.sp,
                                shadow = quartzGlow
                            ),
                            color = accentColor.copy(alpha = 0.90f)
                        )
                    }
                }
            }

            CameraFrameStyleId.VHS_REC_TIME -> {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = padH * 1.4f, vertical = if (isCompactPreviewCard) 10.dp else 72.dp)
                ) {
                    Text(
                        text = "● PLAY  SP",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = monoSize,
                            fontWeight = FontWeight.Bold,
                            shadow = labelShadow
                        ),
                        color = accentColor
                    )
                    if (clockText.isNotBlank()) {
                        Text(
                            text = clockText,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = monoSize,
                                fontWeight = FontWeight.Bold,
                                shadow = labelShadow
                            ),
                            color = Color.White
                        )
                    }
                }
                if (dateText.isNotBlank()) {
                    Text(
                        text = dateText.uppercase(),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = (13f * scaleFactor).coerceAtLeast(7f).sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                            shadow = labelShadow
                        ),
                        color = Color.White.copy(alpha = 0.94f),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = padH * 1.4f, bottom = if (isCompactPreviewCard) 12.dp else 132.dp)
                    )
                }
            }

            CameraFrameStyleId.VOGUE_COVER -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(top = if (isCompactPreviewCard) 10.dp else 64.dp, start = padH, end = padH)
                ) {
                    Text(
                        text = caption.ifBlank { "KIMO" }.uppercase(),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontFamily = FontFamily.Serif,
                            fontSize = (34f * scaleFactor).coerceAtLeast(14f).sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 4.sp,
                            shadow = labelShadow
                        ),
                        color = accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (dateText.isNotBlank()) {
                        Text(
                            text = "EDITION · ${dateText.uppercase()}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = (9.5f * scaleFactor).coerceAtLeast(5.5f).sp,
                                letterSpacing = 2.sp,
                                shadow = labelShadow
                            ),
                            color = accentColor.copy(alpha = 0.88f)
                        )
                    }
                }
            }

            CameraFrameStyleId.WEATHER_GEO_CARD,
            CameraFrameStyleId.DOC_LOWER_THIRD,
            CameraFrameStyleId.LAT_LON_STAMP_CORNER -> {
                val cardBg = if (spec.id == CameraFrameStyleId.LAT_LON_STAMP_CORNER) {
                    Color.Transparent
                } else {
                    Color.Black.copy(alpha = 0.52f)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((8f * scaleFactor).dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(
                            start = padH,
                            end = padH,
                            bottom = if (isCompactPreviewCard) 10.dp else 134.dp
                        )
                        .clip(RoundedCornerShape((12f * scaleFactor).dp))
                        .background(cardBg)
                        .then(
                            if (spec.id != CameraFrameStyleId.LAT_LON_STAMP_CORNER) {
                                Modifier.border(0.8.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape((12f * scaleFactor).dp))
                            } else Modifier
                        )
                        .then(
                            if (!isCompactPreviewCard && !stampData.locationPermissionGranted && onRequestLocationPermission != null) {
                                Modifier.clickable { onRequestLocationPermission() }
                            } else Modifier
                        )
                        .padding(horizontal = (10f * scaleFactor).dp, vertical = (7f * scaleFactor).dp)
                ) {
                    if (spec.id == CameraFrameStyleId.DOC_LOWER_THIRD) {
                        Box(
                            modifier = Modifier
                                .width((3.5f * scaleFactor).dp)
                                .height((26f * scaleFactor).dp)
                                .background(accentColor)
                        )
                    } else {
                        Icon(
                            imageVector = CameraIcons.LocationPin,
                            contentDescription = "Location stamp",
                            tint = accentColor,
                            modifier = Modifier.size((15f * scaleFactor).coerceAtLeast(8f).dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = if (spec.id == CameraFrameStyleId.DOC_LOWER_THIRD) {
                                caption.ifBlank { placeText }
                            } else {
                                placeText.ifBlank { dateText }
                            },
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = (12f * scaleFactor).coerceAtLeast(7f).sp,
                                fontWeight = FontWeight.Bold,
                                shadow = labelShadow
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val sub = listOfNotNull(
                            weatherText.takeIf { it.isNotBlank() },
                            compassText.takeIf { it.isNotBlank() && spec.id != CameraFrameStyleId.DOC_LOWER_THIRD },
                            altitudeText.takeIf { it.isNotBlank() && spec.id != CameraFrameStyleId.DOC_LOWER_THIRD },
                            clockText.takeIf { it.isNotBlank() },
                            dateText.takeIf { it.isNotBlank() },
                            coordsText.takeIf { it.isNotBlank() && spec.id == CameraFrameStyleId.LAT_LON_STAMP_CORNER },
                            exifSummary.takeIf { customization.showExifStamp && spec.id == CameraFrameStyleId.WEATHER_GEO_CARD }
                        ).take(if (isCompactPreviewCard) 2 else 4).joinToString("  ·  ")
                        if (sub.isNotBlank()) {
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = (9f * scaleFactor).coerceAtLeast(5.5f).sp,
                                    shadow = labelShadow
                                ),
                                color = Color.White.copy(alpha = 0.80f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            CameraFrameStyleId.ARRI_MONITOR_HUD,
            CameraFrameStyleId.CYBER_TELEMETRY_HUD -> {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = padH * 1.4f, vertical = if (isCompactPreviewCard) 9.dp else 72.dp)
                ) {
                    Text(
                        text = if (spec.id == CameraFrameStyleId.ARRI_MONITOR_HUD) "PRO RES · 24.00 FPS" else "TILT ${String.format("%+.1f°", horizonTiltDeg)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = monoSize,
                            fontWeight = FontWeight.Bold,
                            shadow = labelShadow
                        ),
                        color = accentColor
                    )
                    Text(
                        text = "BAT ${stampData.batteryPercent}%  ${clockText}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = monoSize,
                            fontWeight = FontWeight.Bold,
                            shadow = labelShadow
                        ),
                        color = Color.White
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(
                            horizontal = padH * 1.4f,
                            vertical = if (isCompactPreviewCard) 9.dp else 132.dp
                        )
                ) {
                    val telemetryFooter = listOfNotNull(
                        exifSummary.takeIf { customization.showExifStamp },
                        compassText.takeIf { it.isNotBlank() },
                        altitudeText.takeIf { it.isNotBlank() },
                        weatherText.takeIf { it.isNotBlank() }
                    ).ifEmpty { listOf(placeText) }.take(if (isCompactPreviewCard) 1 else 3).joinToString(" · ")
                    Text(
                        text = telemetryFooter,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = (9.5f * scaleFactor).coerceAtLeast(5.5f).sp,
                            shadow = labelShadow
                        ),
                        color = Color.White.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (customization.showLocationStamp && spec.id == CameraFrameStyleId.CYBER_TELEMETRY_HUD) {
                        Text(
                            text = placeText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = (9.5f * scaleFactor).coerceAtLeast(5.5f).sp,
                                shadow = labelShadow
                            ),
                            color = accentColor,
                            maxLines = 1
                        )
                    }
                }
            }

            else -> {
                // Unified editorial / film / postcard / Nothing / Polaroid / Clapper header & footer metadata!
                // Top margin metadata (for frames with top border)
                val showTopHeader = spec.id in setOf(
                    CameraFrameStyleId.NOTHING_DOT_MATRIX,
                    CameraFrameStyleId.POSTCARD_CITY,
                    CameraFrameStyleId.DAILY_DISPATCH,
                    CameraFrameStyleId.DIRECTOR_CLAPPER,
                    CameraFrameStyleId.SWISS_CLOCK_MINIMAL,
                    CameraFrameStyleId.KODAK_35MM_SPROCKET,
                    CameraFrameStyleId.FUJI_MEDIUM_120,
                    CameraFrameStyleId.GPS_FIELD_LOG,
                    CameraFrameStyleId.SUNDIAL_GOLDEN_HOUR,
                    CameraFrameStyleId.ROADTRIP_MILEPOST
                )
                if (showTopHeader) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .padding(
                                horizontal = padH * 1.1f,
                                vertical = if (isCompactPreviewCard) 5.dp else (if (spec.id == CameraFrameStyleId.DIRECTOR_CLAPPER) 26.dp else 14.dp)
                            )
                    ) {
                        Text(
                            text = when (spec.id) {
                                CameraFrameStyleId.NOTHING_DOT_MATRIX -> caption.ifBlank { "NOTHING (KIMO)" }.uppercase()
                                CameraFrameStyleId.DAILY_DISPATCH -> caption.ifBlank { "THE DAILY FRAME" }.uppercase()
                                CameraFrameStyleId.POSTCARD_CITY -> caption.ifBlank { "POSTCARD" }.uppercase()
                                CameraFrameStyleId.GPS_FIELD_LOG -> "GPS LOG · ${stampData.formattedDayOfWeek()}"
                                CameraFrameStyleId.SWISS_CLOCK_MINIMAL -> stampData.formattedDayOfWeek()
                                else -> caption.ifBlank { spec.name }.uppercase()
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = if (spec.id == CameraFrameStyleId.DAILY_DISPATCH) FontFamily.Serif else JetBrainsMonoFontFamily,
                                fontSize = (10f * scaleFactor).coerceAtLeast(5.5f).sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.2.sp
                            ),
                            color = if (spec.id == CameraFrameStyleId.KODAK_35MM_SPROCKET || spec.id == CameraFrameStyleId.FUJI_MEDIUM_120) {
                                accentColor
                            } else {
                                onBorderText
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (clockText.isNotBlank() && spec.id != CameraFrameStyleId.SWISS_CLOCK_MINIMAL) {
                            Text(
                                text = clockText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = (10f * scaleFactor).coerceAtLeast(5.5f).sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = mutedOnBorder,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Bottom footer area (Polaroid caption, Leica EXIF bar, Swiss Clock hero, GPS log, Nothing footer, etc.)
                val footerBottomPad = if (isCompactPreviewCard) 6.dp else 14.dp
                Column(
                    horizontalAlignment = when (spec.id) {
                        CameraFrameStyleId.MUSEUM_MATTE,
                        CameraFrameStyleId.POLAROID_CLASSIC,
                        CameraFrameStyleId.POLAROID_BLACK,
                        CameraFrameStyleId.PHOTOBOOTH_STRIP -> Alignment.CenterHorizontally
                        else -> Alignment.Start
                    },
                    verticalArrangement = Arrangement.spacedBy((2f * scaleFactor).dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(
                            start = if (spec.id == CameraFrameStyleId.LEICA_GALLERY_BAR) padH * 2.1f else padH * 1.15f,
                            end = padH * 1.15f,
                            bottom = footerBottomPad
                        )
                        .then(
                            if (!isCompactPreviewCard && spec.usesLocation && !stampData.locationPermissionGranted && onRequestLocationPermission != null) {
                                Modifier.clickable { onRequestLocationPermission() }
                            } else Modifier
                        )
                ) {
                    val primaryFooter = when (spec.id) {
                        CameraFrameStyleId.SWISS_CLOCK_MINIMAL,
                        CameraFrameStyleId.FLIP_CLOCK_MONO,
                        CameraFrameStyleId.NEON_DIGITAL_WATCH -> clockText.ifBlank { dateText }
                        CameraFrameStyleId.POSTCARD_CITY,
                        CameraFrameStyleId.PASSPORT_TRAVEL,
                        CameraFrameStyleId.ROADTRIP_MILEPOST -> placeText.ifBlank { caption }
                        CameraFrameStyleId.GPS_FIELD_LOG -> coordsText
                        CameraFrameStyleId.LEICA_GALLERY_BAR -> caption.ifBlank { "KIMO OPTICS" }
                        else -> caption.ifBlank { placeText.ifBlank { dateText } }
                    }
                    if (primaryFooter.isNotBlank()) {
                        Text(
                            text = primaryFooter,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = when (spec.id) {
                                    CameraFrameStyleId.POLAROID_CLASSIC,
                                    CameraFrameStyleId.POLAROID_BLACK,
                                    CameraFrameStyleId.SCRAPBOOK_TAPE -> FontFamily.Cursive
                                    CameraFrameStyleId.MUSEUM_MATTE,
                                    CameraFrameStyleId.DAILY_DISPATCH -> FontFamily.Serif
                                    else -> JetBrainsMonoFontFamily
                                },
                                fontStyle = if (spec.id == CameraFrameStyleId.POLAROID_CLASSIC) FontStyle.Italic else FontStyle.Normal,
                                fontSize = when (spec.id) {
                                    CameraFrameStyleId.SWISS_CLOCK_MINIMAL,
                                    CameraFrameStyleId.FLIP_CLOCK_MONO,
                                    CameraFrameStyleId.NEON_DIGITAL_WATCH -> heroSize
                                    else -> titleSize
                                },
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            ),
                            color = when (spec.id) {
                                CameraFrameStyleId.NEON_DIGITAL_WATCH,
                                CameraFrameStyleId.GPS_FIELD_LOG -> accentColor
                                else -> onBorderText
                            },
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val secondaryParts = buildList {
                        if (spec.usesLocation && customization.showLocationStamp && placeText.isNotBlank() && placeText != primaryFooter) {
                            add(placeText)
                        }
                        if (weatherText.isNotBlank()) {
                            add(weatherText)
                        }
                        if (compassText.isNotBlank() && (spec.usesLocation || spec.id == CameraFrameStyleId.GPS_FIELD_LOG || spec.id == CameraFrameStyleId.ROADTRIP_MILEPOST)) {
                            add(compassText)
                        }
                        if (altitudeText.isNotBlank() && (spec.usesLocation || spec.id == CameraFrameStyleId.GPS_FIELD_LOG || spec.id == CameraFrameStyleId.ROADTRIP_MILEPOST)) {
                            add(altitudeText)
                        }
                        if (customization.showDateStamp && dateText.isNotBlank() && dateText != primaryFooter) {
                            add(dateText)
                        }
                        if (customization.showClockStamp && clockText.isNotBlank() && clockText != primaryFooter) {
                            add(clockText)
                        }
                        if (spec.usesExif && customization.showExifStamp && exifSummary.isNotBlank()) {
                            add(exifSummary)
                        }
                    }
                    if (secondaryParts.isNotEmpty()) {
                        Text(
                            text = secondaryParts.take(if (isCompactPreviewCard) 2 else 4).joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = (9.5f * scaleFactor).coerceAtLeast(5.5f).sp,
                                letterSpacing = 0.5.sp
                            ),
                            color = mutedOnBorder,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
