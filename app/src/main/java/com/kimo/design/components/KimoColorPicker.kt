package com.kimo.design.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.design.tokens.KimoSpacing
import java.util.Locale

val KIMO_DEFAULT_COLOR_SWATCHES: List<Long> = listOf(
    0xFFFFFFFFL,
    0xFF0E1116L,
    0xFFFFD54FL,
    0xFF38BDF8L,
    0xFFFF5C8AL,
    0xFF4ADE80L,
    0xFFFF8A4CL,
    0xFFA78BFAL,
    0xFF3B82F6L,
    0xFFEF4444L
)

private val KIMO_SPECTRUM_COLORS = listOf(
    Color(0xFFFF0000),
    Color(0xFFFFFF00),
    Color(0xFF00FF00),
    Color(0xFF00FFFF),
    Color(0xFF0000FF),
    Color(0xFFFF00FF),
    Color(0xFFFF0000)
)

fun argbLongToHsv(argb: Long): Triple<Float, Float, Float> {
    val r = ((argb shr 16) and 0xFFL).toInt()
    val g = ((argb shr 8) and 0xFFL).toInt()
    val b = (argb and 0xFFL).toInt()
    val hsv = FloatArray(3)
    android.graphics.Color.RGBToHSV(r, g, b, hsv)
    return Triple(hsv[0].coerceIn(0f, 360f), hsv[1].coerceIn(0f, 1f), hsv[2].coerceIn(0f, 1f))
}

fun hsvToArgbLong(hue: Float, saturation: Float, value: Float): Long {
    val packed = android.graphics.Color.HSVToColor(
        255,
        floatArrayOf(hue.coerceIn(0f, 360f), saturation.coerceIn(0f, 1f), value.coerceIn(0f, 1f))
    )
    return (packed.toLong() and 0xFFFFFFFFL) or 0xFF000000L
}

fun formatArgbHex(argb: Long): String {
    val rgb = (argb and 0x00FFFFFFL).toInt()
    return String.format(Locale.US, "#%06X", rgb)
}

fun parseHexColorOrNull(input: String): Long? {
    val cleaned = input.trim().removePrefix("#")
    if (cleaned.length != 6) return null
    val parsed = cleaned.toLongOrNull(16) ?: return null
    return 0xFF000000L or parsed
}

fun isLightArgbColor(argb: Long): Boolean {
    val r = ((argb shr 16) and 0xFFL).toFloat() / 255f
    val g = ((argb shr 8) and 0xFFL).toFloat() / 255f
    val b = (argb and 0xFFL).toFloat() / 255f
    val luma = 0.299f * r + 0.587f * g + 0.114f * b
    return luma > 0.62f
}

/**
 * Reusable single-row color swatch palette with an integrated spectrum custom-color picker button.
 * Used uniformly across Editor Text/Captions, Image/Assets, Brand Kit, Camera Openers, Green Screen,
 * Teleprompter, and Settings accent tint.
 */
@Composable
fun KimoColorPaletteRow(
    selectedHex: Long?,
    onSelectHex: (Long) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    swatches: List<Long> = KIMO_DEFAULT_COLOR_SWATCHES,
    allowNone: Boolean = false,
    onClearNone: (() -> Unit)? = null,
    swatchSize: Dp = 28.dp,
    darkChrome: Boolean = false,
    hapticsEnabled: Boolean = true,
    pickerTitle: String = label?.let { "$it Color" } ?: "Pick Color",
    testTagPrefix: String = "kimo_color"
) {
    val view = LocalView.current
    var showPickerSheet by remember { mutableStateOf(false) }

    val selectedRgb = selectedHex?.let { it and 0x00FFFFFFL }
    val isCustomSelected = selectedRgb != null && swatches.none { (it and 0x00FFFFFFL) == selectedRgb }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (darkChrome) Color.White.copy(alpha = 0.74f) else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.width(62.dp)
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (allowNone && onClearNone != null) {
                val noneSelected = selectedHex == null
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(swatchSize)
                        .clip(CircleShape)
                        .background(
                            if (darkChrome) Color.White.copy(alpha = 0.10f)
                            else MaterialTheme.colorScheme.surfaceContainerLow
                        )
                        .border(
                            width = if (noneSelected) 2.2.dp else 1.dp,
                            color = when {
                                noneSelected -> if (darkChrome) Color.White else MaterialTheme.colorScheme.primary
                                darkChrome -> Color.White.copy(alpha = 0.28f)
                                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            },
                            shape = CircleShape
                        )
                        .clickable(role = Role.Button) {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onClearNone()
                        }
                        .semantics { contentDescription = "No color" }
                        .testTag("${testTagPrefix}_none")
                ) {
                    Text(
                        text = "Ø",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (darkChrome) Color.White else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Custom spectrum color wheel trigger
            KimoCustomColorTriggerDot(
                size = swatchSize,
                customHex = if (isCustomSelected) selectedHex else null,
                darkChrome = darkChrome,
                testTag = "${testTagPrefix}_custom_picker",
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    showPickerSheet = true
                }
            )

            swatches.forEachIndexed { idx, hex ->
                val isSelected = selectedRgb != null && selectedRgb == (hex and 0x00FFFFFFL)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(swatchSize)
                        .clip(CircleShape)
                        .background(Color(hex))
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = when {
                                isSelected -> if (darkChrome) Color.White else MaterialTheme.colorScheme.primary
                                darkChrome -> Color.White.copy(alpha = 0.28f)
                                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.42f)
                            },
                            shape = CircleShape
                        )
                        .clickable(role = Role.Button) {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onSelectHex(hex)
                        }
                        .semantics { contentDescription = "Select color ${formatArgbHex(hex)}" }
                        .testTag("${testTagPrefix}_$idx")
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = AppIcons.Check,
                            contentDescription = "Selected",
                            tint = if (isLightArgbColor(hex)) Color.Black else Color.White,
                            modifier = Modifier.size(swatchSize * 0.50f)
                        )
                    }
                }
            }
        }
    }

    if (showPickerSheet) {
        KimoColorPickerSheet(
            title = pickerTitle,
            initialHex = selectedHex ?: swatches.firstOrNull() ?: 0xFFFFFFFFL,
            presets = swatches,
            darkChrome = darkChrome,
            hapticsEnabled = hapticsEnabled,
            onConfirm = { picked ->
                onSelectHex(picked)
                showPickerSheet = false
            },
            onDismiss = { showPickerSheet = false }
        )
    }
}

/**
 * Compact rainbow-ring dot that opens [KimoColorPickerSheet]. Also reusable inline (e.g. Settings).
 */
@Composable
fun KimoCustomColorTriggerDot(
    size: Dp,
    customHex: Long?,
    darkChrome: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Open full color picker" }
            .testTag(testTag)
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val stroke = 2.6.dp.toPx()
            val radius = (this.size.minDimension - stroke) / 2f
            drawCircle(
                brush = Brush.sweepGradient(KIMO_SPECTRUM_COLORS),
                radius = radius,
                style = Stroke(width = stroke)
            )
            val fill = customHex?.let { Color(it) }
                ?: if (darkChrome) Color(0xFF1F242C) else Color(0xFF232730)
            drawCircle(
                color = fill,
                radius = (radius - stroke * 0.72f).coerceAtLeast(2f)
            )
        }
        Icon(
            imageVector = EditorIcons.ColorPalette,
            contentDescription = null,
            tint = if (customHex != null && isLightArgbColor(customHex)) Color.Black else Color.White,
            modifier = Modifier.size(size * 0.48f)
        )
    }
}

/**
 * Full HSV + Spectrum + Hex Color Picker inside the shared [StudioBottomDrawer].
 */
@Composable
fun KimoColorPickerSheet(
    title: String,
    initialHex: Long,
    presets: List<Long> = KIMO_DEFAULT_COLOR_SWATCHES,
    darkChrome: Boolean = false,
    hapticsEnabled: Boolean = true,
    onConfirm: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val view = LocalView.current
    val initialHsv = remember(initialHex) { argbLongToHsv(initialHex) }
    var hue by remember(initialHex) { mutableFloatStateOf(initialHsv.first) }
    var saturation by remember(initialHex) { mutableFloatStateOf(initialHsv.second) }
    var value by remember(initialHex) { mutableFloatStateOf(initialHsv.third) }

    val currentHex = hsvToArgbLong(hue, saturation, value)
    var hexDraft by remember(currentHex) { mutableStateOf(formatArgbHex(currentHex)) }

    val sheetBg = if (darkChrome) KimoPalette.CameraTrayBackground else MaterialTheme.colorScheme.surface
    val sheetFg = if (darkChrome) Color.White else MaterialTheme.colorScheme.onSurface
    val subFg = if (darkChrome) Color.White.copy(alpha = 0.68f) else MaterialTheme.colorScheme.onSurfaceVariant

    StudioBottomDrawer(
        onDismiss = onDismiss,
        containerColor = sheetBg,
        contentColor = sheetFg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = KimoSpacing.lg)
                .testTag("kimo_color_picker_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(currentHex))
                            .border(
                                1.5.dp,
                                if (darkChrome) Color.White.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                CircleShape
                            )
                            .testTag("kimo_color_picker_preview_dot")
                    )
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = sheetFg
                        )
                        Text(
                            text = formatArgbHex(currentHex),
                            style = MaterialTheme.typography.labelSmall,
                            color = subFg
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("kimo_color_picker_close")
                ) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = "Close color picker",
                        tint = sheetFg
                    )
                }
            }

            // 2D Saturation / Value Canvas
            val latestHue by rememberUpdatedState(hue)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(172.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .pointerInput(Unit) {
                        detectTapGestures { pos ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            saturation = (pos.x / w).coerceIn(0f, 1f)
                            value = (1f - pos.y / h).coerceIn(0f, 1f)
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            saturation = (change.position.x / w).coerceIn(0f, 1f)
                            value = (1f - change.position.y / h).coerceIn(0f, 1f)
                        }
                    }
                    .testTag("kimo_color_picker_sv_canvas")
            ) {
                Canvas(modifier = Modifier.fillMaxWidth().height(172.dp)) {
                    val pureHue = Color(hsvToArgbLong(latestHue, 1f, 1f))
                    // Base horizontal saturation gradient (White -> Hue)
                    drawRect(
                        brush = Brush.horizontalGradient(listOf(Color.White, pureHue))
                    )
                    // Vertical darkness gradient (Transparent -> Black)
                    drawRect(
                        brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black))
                    )

                    val px = saturation.coerceIn(0f, 1f) * size.width
                    val py = (1f - value.coerceIn(0f, 1f)) * size.height
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.45f),
                        radius = 11.dp.toPx(),
                        center = Offset(px, py)
                    )
                    drawCircle(
                        color = Color(currentHex),
                        radius = 8.5.dp.toPx(),
                        center = Offset(px, py)
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 9.5.dp.toPx(),
                        center = Offset(px, py),
                        style = Stroke(width = 2.4.dp.toPx())
                    )
                }
            }

            // Hue Spectrum Pill Slider
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .clip(CircleShape)
                    .pointerInput(Unit) {
                        detectTapGestures { pos ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            hue = ((pos.x / w).coerceIn(0f, 1f) * 360f).coerceIn(0f, 359.9f)
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            hue = ((change.position.x / w).coerceIn(0f, 1f) * 360f).coerceIn(0f, 359.9f)
                        }
                    }
                    .testTag("kimo_color_picker_hue_bar")
            ) {
                Canvas(modifier = Modifier.fillMaxWidth().height(28.dp)) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(KIMO_SPECTRUM_COLORS),
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                    )
                    val thumbX = ((hue / 360f).coerceIn(0f, 1f) * size.width)
                        .coerceIn(12.dp.toPx(), (size.width - 12.dp.toPx()).coerceAtLeast(12.dp.toPx()))
                    val cy = size.height / 2f
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.35f),
                        radius = 12.dp.toPx(),
                        center = Offset(thumbX, cy)
                    )
                    drawCircle(
                        color = Color(hsvToArgbLong(hue, 1f, 1f)),
                        radius = 9.5.dp.toPx(),
                        center = Offset(thumbX, cy)
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 10.5.dp.toPx(),
                        center = Offset(thumbX, cy),
                        style = Stroke(width = 2.5.dp.toPx())
                    )
                }
            }

            // Quick Preset Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                presets.forEachIndexed { idx, presetHex ->
                    val isSelected = (presetHex and 0x00FFFFFFL) == (currentHex and 0x00FFFFFFL)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(presetHex))
                            .border(
                                width = if (isSelected) 2.2.dp else 1.dp,
                                color = if (isSelected) sheetFg else sheetFg.copy(alpha = 0.25f),
                                shape = CircleShape
                            )
                            .clickable {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                val (h, s, v) = argbLongToHsv(presetHex)
                                hue = h
                                saturation = s
                                value = v
                            }
                            .testTag("kimo_color_picker_preset_$idx")
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = AppIcons.Check,
                                contentDescription = null,
                                tint = if (isLightArgbColor(presetHex)) Color.Black else Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            // Hex Input + Apply Button Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = hexDraft,
                    onValueChange = { raw ->
                        val cleaned = raw.uppercase(Locale.US).take(7)
                        hexDraft = cleaned
                        parseHexColorOrNull(cleaned)?.let { parsed ->
                            val (h, s, v) = argbLongToHsv(parsed)
                            hue = h
                            saturation = s
                            value = v
                        }
                    },
                    label = { Text("Hex") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("kimo_color_picker_hex_input")
                )
                StudioPrimaryPillButton(
                    text = "Apply",
                    leadingIcon = AppIcons.Check,
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onConfirm(currentHex)
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "kimo_color_picker_apply"
                )
            }
        }
    }
}
