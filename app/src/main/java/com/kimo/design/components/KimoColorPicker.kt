package com.kimo.design.components

import android.content.Context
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.platform.LocalContext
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

/**
 * 20-color Instagram Edits–style "Suggested" palette rendered in a clean 5-column rounded-square grid.
 */
val KIMO_EDITS_SUGGESTED_COLORS: List<Long> = listOf(
    0xFF0A0B0EL, // Pure Black
    0xFFFFFFFFL, // Pure White
    0xFF6B7280L, // Studio Slate
    0xFF1D4ED8L, // Cobalt
    0xFFEF4444L, // Crimson
    0xFF22C55EL, // Emerald
    0xFFFACC15L, // Sunburst Yellow
    0xFFF97316L, // Tangerine
    0xFFA855F7L, // Vivid Violet
    0xFFEC4899L, // Hot Pink
    0xFF38BDF8L, // Sky Cyan
    0xFF2DD4BFL, // Teal Mint
    0xFFD9F99DL, // Lime Tint
    0xFFFDE68AL, // Warm Cream
    0xFFFED7AAL, // Peach Pastel
    0xFFFBCFE8L, // Blush Rose
    0xFFDDD6FEL, // Soft Lavender
    0xFFE5E5E5L, // Off White
    0xFF78350FL, // Espresso Brown
    0xFF0F172AL  // Midnight Navy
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

/**
 * Shared persistent "My colors" store synchronized across every drawer and screen in the app.
 */
object KimoSavedColorsStore {
    private const val PREFS_NAME = "kimo_saved_colors_prefs"
    private const val KEY_COLORS = "my_colors_csv"
    private const val MAX_SAVED = 12

    private val _myColors = MutableStateFlow<List<Long>>(listOf(0xFF38BDF8L, 0xFFFF5C8AL))
    val myColors: StateFlow<List<Long>> = _myColors.asStateFlow()
    private var loadedFromPrefs = false

    fun ensureLoaded(context: Context) {
        if (loadedFromPrefs) return
        loadedFromPrefs = true
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_COLORS, null).orEmpty()
            if (raw.isNotBlank()) {
                val parsed = raw.split(",")
                    .mapNotNull { token -> token.trim().toLongOrNull() }
                    .distinct()
                    .take(MAX_SAVED)
                if (parsed.isNotEmpty()) {
                    _myColors.value = parsed
                }
            }
        }
    }

    fun addCustomColor(context: Context?, hex: Long) {
        val normalized = (hex and 0x00FFFFFFL) or 0xFF000000L
        val next = (listOf(normalized) + _myColors.value.filterNot { (it and 0x00FFFFFFL) == (normalized and 0x00FFFFFFL) })
            .take(MAX_SAVED)
        _myColors.value = next
        if (context != null) {
            runCatching {
                context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_COLORS, next.joinToString(","))
                    .apply()
            }
        }
    }
}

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
 * Edits-style rounded-square swatch tile: when selected, wraps the tile in a crisp outer border ring
 * with a clean 2dp inset gap (Ref 4 layout).
 */
@Composable
fun KimoEditsColorTile(
    colorHex: Long,
    selected: Boolean,
    darkChrome: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    tileShape: RoundedCornerShape = RoundedCornerShape(10.dp)
) {
    val ringColor = if (darkChrome) Color.White else MaterialTheme.colorScheme.primary
    val idleBorder = if (darkChrome) Color.White.copy(alpha = 0.18f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.30f)

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 42.dp, minHeight = 42.dp)
            .clip(tileShape)
            .then(
                if (selected) {
                    Modifier
                        .border(2.2.dp, ringColor, tileShape)
                        .padding(3.dp)
                } else {
                    Modifier.border(1.dp, idleBorder, tileShape)
                }
            )
            .clip(if (selected) RoundedCornerShape(7.dp) else tileShape)
            .background(Color(colorHex))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Select color ${formatArgbHex(colorHex)}" }
            .testTag(testTag)
    )
}

/**
 * Full Ref-4 Instagram Edits Color Picker & Selector panel:
 * - Optional target pill row (e.g. Primary / Secondary or Text / Accent / Backdrop)
 * - "My colors" persistent swatch strip + rounded-square `+` button launching full HSV sheet
 * - "Suggested" 5-column vertical grid of rounded-square swatches with outer selection frame
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KimoEditsColorPanel(
    selectedHex: Long?,
    onSelectHex: (Long) -> Unit,
    modifier: Modifier = Modifier,
    targets: List<String> = emptyList(),
    selectedTargetIndex: Int = 0,
    onSelectTarget: ((Int) -> Unit)? = null,
    suggestedSwatches: List<Long> = KIMO_EDITS_SUGGESTED_COLORS,
    allowNone: Boolean = false,
    onClearNone: (() -> Unit)? = null,
    darkChrome: Boolean = true,
    hapticsEnabled: Boolean = true,
    pickerTitle: String = "Custom Color",
    testTagPrefix: String = "edits_color"
) {
    val context = LocalContext.current
    val view = LocalView.current
    LaunchedEffect(context) {
        KimoSavedColorsStore.ensureLoaded(context)
    }
    val savedColors by KimoSavedColorsStore.myColors.collectAsState()
    var showPickerSheet by remember { mutableStateOf(false) }

    val fgColor = if (darkChrome) Color.White else MaterialTheme.colorScheme.onSurface
    val labelMuted = if (darkChrome) Color.White.copy(alpha = 0.72f) else MaterialTheme.colorScheme.onSurfaceVariant
    val pillIdleBg = if (darkChrome) Color.White.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainerLow
    val selectedRgb = selectedHex?.let { it and 0x00FFFFFFL }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_panel"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Optional Target Selector Pill Row (Primary | Secondary or Text | Accent | Backdrop)
        if (targets.isNotEmpty() && onSelectTarget != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                targets.forEachIndexed { idx, targetLabel ->
                    val isSelectedTarget = idx == selectedTargetIndex
                    Surface(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onSelectTarget(idx)
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = when {
                            isSelectedTarget && darkChrome -> Color.White
                            isSelectedTarget -> MaterialTheme.colorScheme.primary
                            else -> pillIdleBg
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 38.dp)
                            .testTag("${testTagPrefix}_target_$idx")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = targetLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelectedTarget) FontWeight.Bold else FontWeight.Medium,
                                color = when {
                                    isSelectedTarget && darkChrome -> Color(0xFF0A0B0E)
                                    isSelectedTarget -> MaterialTheme.colorScheme.onPrimary
                                    else -> fgColor
                                },
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // "My colors" section (+ rounded-square custom trigger + user saved colors)
        Text(
            text = "My colors",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = fgColor
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    showPickerSheet = true
                },
                shape = RoundedCornerShape(10.dp),
                color = pillIdleBg,
                border = if (!LocalStudioBorderless.current) BorderStroke(1.dp, if (darkChrome) Color.White.copy(alpha = 0.22f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)) else null,
                modifier = Modifier
                    .size(48.dp)
                    .semantics { contentDescription = "Add custom color" }
                    .testTag("${testTagPrefix}_custom_picker")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = AppIcons.Add,
                        contentDescription = null,
                        tint = fgColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            savedColors.forEachIndexed { idx, hex ->
                val isSelected = selectedRgb != null && selectedRgb == (hex and 0x00FFFFFFL)
                KimoEditsColorTile(
                    colorHex = hex,
                    selected = isSelected,
                    darkChrome = darkChrome,
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onSelectHex(hex)
                    },
                    testTag = "${testTagPrefix}_my_$idx",
                    modifier = Modifier.size(48.dp)
                )
            }
        }

        // "Suggested" 5-column non-lazy vertical rounded-square swatch grid
        Text(
            text = "Suggested",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = fgColor
        )
        val gridItems: List<Long?> = remember(allowNone, suggestedSwatches) {
            if (allowNone && onClearNone != null) listOf(null) + suggestedSwatches else suggestedSwatches
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            gridItems.chunked(5).forEachIndexed { rowIdx, rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rowItems.forEachIndexed { colIdx, itemHex ->
                        val flatIdx = rowIdx * 5 + colIdx
                        if (itemHex == null) {
                            val noneSelected = selectedHex == null
                            Surface(
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onClearNone?.invoke()
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = pillIdleBg,
                                border = if (noneSelected) {
                                    BorderStroke(2.2.dp, if (darkChrome) Color.White else MaterialTheme.colorScheme.primary)
                                } else if (!LocalStudioBorderless.current) {
                                    BorderStroke(1.dp, labelMuted.copy(alpha = 0.35f))
                                } else {
                                    null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1.12f)
                                    .defaultMinSize(minHeight = 46.dp)
                                    .testTag("${testTagPrefix}_none")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "Ø",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = fgColor
                                    )
                                }
                            }
                        } else {
                            val isSelected = selectedRgb != null && selectedRgb == (itemHex and 0x00FFFFFFL)
                            KimoEditsColorTile(
                                colorHex = itemHex,
                                selected = isSelected,
                                darkChrome = darkChrome,
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onSelectHex(itemHex)
                                },
                                testTag = "${testTagPrefix}_$flatIdx",
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1.12f)
                                    .defaultMinSize(minHeight = 46.dp)
                            )
                        }
                    }
                    repeat(5 - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }

    if (showPickerSheet) {
        KimoColorPickerSheet(
            title = pickerTitle,
            initialHex = selectedHex ?: suggestedSwatches.firstOrNull() ?: 0xFFFFFFFFL,
            presets = suggestedSwatches,
            darkChrome = darkChrome,
            hapticsEnabled = hapticsEnabled,
            onConfirm = { picked ->
                KimoSavedColorsStore.addCustomColor(context, picked)
                onSelectHex(picked)
                showPickerSheet = false
            },
            onDismiss = { showPickerSheet = false }
        )
    }
}

/**
 * Reusable compact color swatch palette row with integrated spectrum/add custom-color trigger.
 * Styled to match the unified Edits rounded-square swatch system with persistent My Colors sync.
 */
@Composable
fun KimoColorPaletteRow(
    selectedHex: Long?,
    onSelectHex: (Long) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    swatches: List<Long> = KIMO_EDITS_SUGGESTED_COLORS,
    allowNone: Boolean = false,
    onClearNone: (() -> Unit)? = null,
    swatchSize: Dp = 32.dp,
    darkChrome: Boolean = false,
    hapticsEnabled: Boolean = true,
    pickerTitle: String = label?.let { "$it Color" } ?: "Pick Color",
    testTagPrefix: String = "kimo_color"
) {
    val context = LocalContext.current
    val view = LocalView.current
    LaunchedEffect(context) {
        KimoSavedColorsStore.ensureLoaded(context)
    }
    val savedColors by KimoSavedColorsStore.myColors.collectAsState()
    var showPickerSheet by remember { mutableStateOf(false) }

    val mergedSwatches = remember(swatches, savedColors) {
        (savedColors + swatches).distinctBy { it and 0x00FFFFFFL }
    }
    val selectedRgb = selectedHex?.let { it and 0x00FFFFFFL }
    val tileShape = RoundedCornerShape(8.dp)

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
                        .clip(tileShape)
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
                            shape = tileShape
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

            // Custom + / Spectrum picker trigger in rounded-square container matching Ref-4
            Surface(
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    showPickerSheet = true
                },
                shape = tileShape,
                color = if (darkChrome) Color.White.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                border = if (!LocalStudioBorderless.current) {
                    BorderStroke(
                        width = 1.dp,
                        color = if (darkChrome) Color.White.copy(alpha = 0.25f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.40f)
                    )
                } else {
                    null
                },
                modifier = Modifier
                    .size(swatchSize)
                    .semantics { contentDescription = "Open full color picker" }
                    .testTag("${testTagPrefix}_custom_picker")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = AppIcons.Add,
                        contentDescription = null,
                        tint = if (darkChrome) Color.White else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size((swatchSize * 0.54f).coerceAtLeast(14.dp))
                    )
                }
            }

            mergedSwatches.forEachIndexed { idx, hex ->
                val isSelected = selectedRgb != null && selectedRgb == (hex and 0x00FFFFFFL)
                Box(
                    modifier = Modifier
                        .size(swatchSize)
                        .clip(tileShape)
                        .then(
                            if (isSelected) {
                                Modifier
                                    .border(
                                        2.dp,
                                        if (darkChrome) Color.White else MaterialTheme.colorScheme.primary,
                                        tileShape
                                    )
                                    .padding(2.dp)
                            } else {
                                Modifier.border(
                                    1.dp,
                                    if (darkChrome) Color.White.copy(alpha = 0.24f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                    tileShape
                                )
                            }
                        )
                        .clip(if (isSelected) RoundedCornerShape(6.dp) else tileShape)
                        .background(Color(hex))
                        .clickable(role = Role.Button) {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onSelectHex(hex)
                        }
                        .semantics { contentDescription = "Select color ${formatArgbHex(hex)}" }
                        .testTag("${testTagPrefix}_$idx")
                )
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
                KimoSavedColorsStore.addCustomColor(context, picked)
                onSelectHex(picked)
                showPickerSheet = false
            },
            onDismiss = { showPickerSheet = false }
        )
    }
}

/**
 * Compact rainbow-ring trigger that opens [KimoColorPickerSheet]. Also reusable inline (e.g. Settings).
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
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Open full color picker" }
            .testTag(testTag)
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val stroke = 2.6.dp.toPx()
            drawRoundRect(
                brush = Brush.sweepGradient(KIMO_SPECTRUM_COLORS),
                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                style = Stroke(width = stroke)
            )
            val fill = customHex?.let { Color(it) }
                ?: if (darkChrome) Color(0xFF1F242C) else Color(0xFF232730)
            drawRoundRect(
                color = fill,
                topLeft = Offset(stroke, stroke),
                size = androidx.compose.ui.geometry.Size(
                    (this.size.width - stroke * 2f).coerceAtLeast(2f),
                    (this.size.height - stroke * 2f).coerceAtLeast(2f)
                ),
                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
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
    presets: List<Long> = KIMO_EDITS_SUGGESTED_COLORS,
    darkChrome: Boolean = false,
    hapticsEnabled: Boolean = true,
    onConfirm: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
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
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(currentHex))
                            .border(
                                1.5.dp,
                                if (darkChrome) Color.White.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                RoundedCornerShape(8.dp)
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
                    drawRect(brush = Brush.horizontalGradient(listOf(Color.White, pureHue)))
                    drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))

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

            // Quick Preset Row (Rounded Squares matching Ref 4)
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
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .then(
                                if (isSelected) {
                                    Modifier
                                        .border(2.dp, sheetFg, RoundedCornerShape(8.dp))
                                        .padding(2.dp)
                                } else {
                                    Modifier.border(1.dp, sheetFg.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                                }
                            )
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(presetHex))
                            .clickable {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                val (h, s, v) = argbLongToHsv(presetHex)
                                hue = h
                                saturation = s
                                value = v
                            }
                            .testTag("kimo_color_picker_preset_$idx")
                    )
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
                        KimoSavedColorsStore.addCustomColor(context, currentHex)
                        onConfirm(currentHex)
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "kimo_color_picker_apply"
                )
            }
        }
    }
}
