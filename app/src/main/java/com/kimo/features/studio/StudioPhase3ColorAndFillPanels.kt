package com.kimo.features.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kimo.core.model.CanvasBackgroundMode
import com.kimo.core.model.CanvasBackgroundSpec
import com.kimo.core.model.ClipAttributeCategory
import com.kimo.core.model.ClipAttributeClipboard
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.HslBandAdjustment
import com.kimo.core.model.HslColorBand
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.components.EditsSliderRow
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.tokens.KimoHaptics
import kotlin.math.roundToInt

private val CANVAS_FILL_SWATCHES = listOf(
    0xFF0A0D14L, // Obsidian
    0xFF1E293BL, // Slate Night
    0xFF1D4ED8L, // Cobalt
    0xFF0F766EL, // Deep Teal
    0xFF7C3AEDL, // Studio Violet
    0xFFBE123CL, // Crimson
    0xFFD97706L, // Warm Amber
    0xFFF1F5F9L  // Paper White
)

/**
 * 8-Channel Selective Secondary HSL Color Mixer panel (Red..Magenta) with tactile circular
 * swatches, active edit indicators, H/S/L sliders, and a direct On-Canvas Color Touch Picker toggle.
 */
@Composable
fun StudioHslSecondaryMixerSection(
    colorGrade: ColorGradeSpec,
    selectedBand: HslColorBand,
    isCanvasColorTouchActive: Boolean,
    hapticsEnabled: Boolean,
    onSelectBand: (HslColorBand) -> Unit,
    onToggleCanvasColorTouch: (Boolean) -> Unit,
    onBeginEdit: () -> Unit,
    onUpdateColorGrade: (ColorGradeSpec) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val currentAdj = colorGrade.hslBands[selectedBand] ?: HslBandAdjustment()
    val hasAnyHsl = colorGrade.hslBands.values.any { !it.isNeutral }

    fun updateBand(nextAdj: HslBandAdjustment) {
        val nextMap = colorGrade.hslBands.toMutableMap()
        if (nextAdj.isNeutral) nextMap.remove(selectedBand) else nextMap[selectedBand] = nextAdj
        onUpdateColorGrade(
            colorGrade.copy(
                enabled = true,
                hslBands = nextMap
            )
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_hsl_8band_mixer"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header actions: Direct On-Canvas Color Touch Picker + Reset Band / Reset All
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StudioBorderlessButton(
                text = if (isCanvasColorTouchActive) "Touch Video: ON" else "Touch Video Color",
                leadingIcon = AppIcons.Sparkle,
                selected = isCanvasColorTouchActive,
                onClick = { onToggleCanvasColorTouch(!isCanvasColorTouchActive) },
                hapticsEnabled = hapticsEnabled,
                testTag = "hsl_canvas_touch_picker_btn"
            )
            if (!currentAdj.isNeutral) {
                StudioBorderlessButton(
                    text = "Reset ${selectedBand.label}",
                    leadingIcon = AppIcons.Refresh,
                    onClick = {
                        onBeginEdit()
                        updateBand(HslBandAdjustment())
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "hsl_reset_band_btn"
                )
            }
            if (hasAnyHsl) {
                StudioBorderlessButton(
                    text = "Reset All HSL",
                    leadingIcon = AppIcons.Refresh,
                    onClick = {
                        onBeginEdit()
                        onUpdateColorGrade(colorGrade.copy(hslBands = emptyMap()))
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "hsl_reset_all_btn"
                )
            }
        }

        if (isCanvasColorTouchActive) {
            Text(
                text = "Touch any color on the video preview and drag ←→ for Hue, ↑↓ for Saturation.",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF38BDF8)
            )
        }

        // 8 Tactile Circular Band Swatches (Red, Orange, Yellow, Green, Aqua, Blue, Purple, Magenta)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HslColorBand.entries.forEach { band ->
                val isSelected = band == selectedBand
                val isEdited = colorGrade.hslBands[band]?.let { !it.isNeutral } == true
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onSelectBand(band)
                        }
                        .padding(horizontal = 3.dp, vertical = 2.dp)
                        .testTag("hsl_band_swatch_${band.name.lowercase()}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(if (isSelected) 32.dp else 26.dp)
                                .clip(CircleShape)
                                .background(Color(band.swatchHex))
                                .border(
                                    width = if (isSelected) 2.4.dp else 1.dp,
                                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.25f),
                                    shape = CircleShape
                                )
                        )
                        if (isEdited) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                            )
                        }
                    }
                    Text(
                        text = band.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Precision Hue / Saturation / Luminance Sliders for Selected Band
        EditsSliderRow(
            label = "${selectedBand.label} Hue",
            valueText = "${if (currentAdj.hueShiftDeg > 0f) "+" else ""}${currentAdj.hueShiftDeg.roundToInt()}°",
            value = currentAdj.hueShiftDeg.coerceIn(-60f, 60f),
            valueRange = -60f..60f,
            onValueChange = { updateBand(currentAdj.copy(hueShiftDeg = it)) },
            testTag = "hsl_band_hue_slider"
        )
        EditsSliderRow(
            label = "${selectedBand.label} Saturation",
            valueText = "${if (currentAdj.saturationDelta > 0f) "+" else ""}${(currentAdj.saturationDelta * 100f).roundToInt()}%",
            value = currentAdj.saturationDelta.coerceIn(-1f, 1f),
            valueRange = -1f..1f,
            onValueChange = { updateBand(currentAdj.copy(saturationDelta = it)) },
            testTag = "hsl_band_sat_slider"
        )
        EditsSliderRow(
            label = "${selectedBand.label} Luminance",
            valueText = "${if (currentAdj.luminanceDelta > 0f) "+" else ""}${(currentAdj.luminanceDelta * 100f).roundToInt()}%",
            value = currentAdj.luminanceDelta.coerceIn(-1f, 1f),
            valueRange = -1f..1f,
            onValueChange = { updateBand(currentAdj.copy(luminanceDelta = it)) },
            testTag = "hsl_band_lum_slider"
        )
    }
}

/**
 * Canvas Background Fill selector inside the FORMAT panel for mixed aspect ratio clips:
 * Black, Blur Low/Mid/High, Solid Color, Dual-Stop Gradient, plus 1-tap Match Frame Color.
 */
@Composable
fun StudioCanvasBackgroundFillSection(
    background: CanvasBackgroundSpec,
    hapticsEnabled: Boolean,
    onUpdateBackground: (CanvasBackgroundSpec) -> Unit,
    onMatchDominantFrameColor: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_canvas_background_fill_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Canvas Backdrop Fill",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            StudioBorderlessButton(
                text = "Match Frame",
                leadingIcon = AppIcons.Sparkle,
                onClick = onMatchDominantFrameColor,
                hapticsEnabled = hapticsEnabled,
                testTag = "canvas_bg_match_dominant_btn"
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CanvasBackgroundMode.entries.forEach { mode ->
                StudioSelectableChip(
                    label = mode.label,
                    selected = background.mode == mode,
                    onClick = { onUpdateBackground(background.copy(mode = mode)) },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "canvas_bg_mode_${mode.name.lowercase()}"
                )
            }
        }

        if (background.mode == CanvasBackgroundMode.SOLID || background.mode == CanvasBackgroundMode.GRADIENT) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (background.mode == CanvasBackgroundMode.GRADIENT) "Stop 1" else "Color",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                CANVAS_FILL_SWATCHES.forEachIndexed { idx, hex ->
                    val sel = background.primaryColorHex == hex
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(hex))
                            .border(
                                width = if (sel) 2.2.dp else 1.dp,
                                color = if (sel) Color.White else Color.White.copy(alpha = 0.25f),
                                shape = CircleShape
                            )
                            .clickable {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onUpdateBackground(background.copy(primaryColorHex = hex))
                            }
                            .testTag("canvas_bg_primary_$idx")
                    )
                }
            }
        }

        if (background.mode == CanvasBackgroundMode.GRADIENT) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Stop 2",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                CANVAS_FILL_SWATCHES.forEachIndexed { idx, hex ->
                    val sel = background.secondaryColorHex == hex
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(hex))
                            .border(
                                width = if (sel) 2.2.dp else 1.dp,
                                color = if (sel) Color.White else Color.White.copy(alpha = 0.25f),
                                shape = CircleShape
                            )
                            .clickable {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onUpdateBackground(background.copy(secondaryColorHex = hex))
                            }
                            .testTag("canvas_bg_secondary_$idx")
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(0f to "0°", 45f to "45°", 90f to "90°", 135f to "135°").forEach { (deg, label) ->
                    StudioSelectableChip(
                        label = label,
                        selected = kotlin.math.abs(background.gradientAngleDeg - deg) < 5f,
                        onClick = { onUpdateBackground(background.copy(gradientAngleDeg = deg)) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "canvas_bg_angle_${deg.toInt()}"
                    )
                }
            }
        }
    }
}

/**
 * Selective Copy / Paste Clip Attributes dialog letting creators toggle which attributes
 * (Color, 8-Band HSL, Audio, Motion, Mask, Blend, Chroma) to paste onto the selected clip
 * or batch-apply across all clips in the timeline.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioPasteAttributesDialog(
    clipboard: ClipAttributeClipboard,
    targetClipLabel: String?,
    hapticsEnabled: Boolean,
    onPasteToSelected: (Set<ClipAttributeCategory>) -> Unit,
    onPasteToAllClips: (Set<ClipAttributeCategory>) -> Unit,
    onDismiss: () -> Unit
) {
    val view = LocalView.current
    var selectedCategories by remember(clipboard.sourceClipId) {
        mutableStateOf(
            setOf(
                ClipAttributeCategory.COLOR,
                ClipAttributeCategory.HSL,
                ClipAttributeCategory.BLEND,
                ClipAttributeCategory.MASK
            )
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF141821),
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Paste Attributes",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Copied from \"${clipboard.sourceClipLabel}\"",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.65f)
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ClipAttributeCategory.entries.forEach { cat ->
                        val active = cat in selectedCategories
                        Surface(
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                selectedCategories = if (active) selectedCategories - cat else selectedCategories + cat
                            },
                            shape = CircleShape,
                            color = if (active) Color(0xFF38BDF8).copy(alpha = 0.22f) else Color(0xFF1E2330),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (active) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.16f)
                            ),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 32.dp)
                                .testTag("paste_attr_chip_${cat.name.lowercase()}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                if (active) {
                                    Icon(
                                        imageVector = AppIcons.Check,
                                        contentDescription = null,
                                        tint = Color(0xFF38BDF8),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Text(
                                    text = cat.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (active) Color.White else Color.White.copy(alpha = 0.72f)
                                )
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = { selectedCategories = ClipAttributeCategory.entries.toSet() },
                        modifier = Modifier.testTag("paste_attr_select_all")
                    ) {
                        Text("Select All", color = Color(0xFF38BDF8))
                    }
                    TextButton(
                        onClick = { selectedCategories = emptySet() },
                        modifier = Modifier.testTag("paste_attr_clear_all")
                    ) {
                        Text("Clear", color = Color.White.copy(alpha = 0.65f))
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    enabled = selectedCategories.isNotEmpty(),
                    onClick = {
                        KimoHaptics.performConfirm(view, hapticsEnabled)
                        onPasteToAllClips(selectedCategories)
                    },
                    modifier = Modifier.testTag("paste_attr_apply_all_btn")
                ) {
                    Text("Apply All", color = Color(0xFFF5C451), fontWeight = FontWeight.SemiBold)
                }
                TextButton(
                    enabled = selectedCategories.isNotEmpty() && targetClipLabel != null,
                    onClick = {
                        KimoHaptics.performConfirm(view, hapticsEnabled)
                        onPasteToSelected(selectedCategories)
                    },
                    modifier = Modifier.testTag("paste_attr_paste_clip_btn")
                ) {
                    Text("Paste Clip", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
