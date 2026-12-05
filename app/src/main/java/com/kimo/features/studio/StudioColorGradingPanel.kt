package com.kimo.features.studio
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kimo.core.color.ColorGradeCategory
import com.kimo.core.color.ColorGradingEngine
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.CustomColorPreset
import com.kimo.design.components.KimoColorWheelsBoard
import com.kimo.design.components.KimoLiveFilterTile
import com.kimo.features.studio.color.KimoToneCurveEditor
import com.kimo.design.components.EditsFullWidthResetButton
import com.kimo.design.components.EditsSliderRow
import com.kimo.design.components.EditsUnderlineTabRow
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.components.StudioSurfaceCard
import java.util.Locale
import kotlin.math.roundToInt

private enum class ColorStudioTab(val label: String) {
    BASIC("Adjust"),
    PRESETS("Style"),
    RGB_HSL("Curves"),
    WHEELS_LUT("Wheels")
}

@Composable
fun StudioColorGradingPanel(
    colorGrade: ColorGradeSpec,
    customPresets: List<CustomColorPreset>,
    compareBefore: Boolean,
    hapticsEnabled: Boolean,
    onCompareBeforeChange: (Boolean) -> Unit,
    onBeginEdit: () -> Unit,
    onUpdateColorGrade: (ColorGradeSpec) -> Unit,
    onResetColorGrade: () -> Unit,
    onSaveCustomPreset: (String, ColorGradeSpec) -> Unit,
    onImportCubeLut: (Uri) -> Unit,
    onApplyToAllClips: ((ColorGradeSpec) -> Unit)? = null,
    modifier: Modifier = Modifier,
    previewModel: Any? = null
) {
    var activeTab by rememberSaveable { mutableStateOf(ColorStudioTab.BASIC) }
    var selectedCategory by rememberSaveable { mutableStateOf(ColorGradeCategory.ALL) }
    var selectedAdjustId by rememberSaveable { mutableStateOf("contrast") }
    var presetIntensity by rememberSaveable(colorGrade.presetId) { mutableFloatStateOf(colorGrade.intensity) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetNameInput by rememberSaveable { mutableStateOf("") }

    val lutLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportCubeLut(uri)
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save Preset") },
            text = {
                OutlinedTextField(
                    value = presetNameInput,
                    onValueChange = { presetNameInput = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = presetNameInput.trim()
                        if (trimmed.isNotEmpty()) {
                            onSaveCustomPreset(trimmed, colorGrade)
                            presetNameInput = ""
                            showSaveDialog = false
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Instagram Edits Top Action Row: Save adjustment + Apply All + Compare
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StudioBorderlessButton(
                text = "Save preset",
                leadingIcon = AppIcons.Save,
                onClick = { showSaveDialog = true },
                hapticsEnabled = hapticsEnabled,
                testTag = "color_save_preset_button"
            )
            if (onApplyToAllClips != null) {
                StudioBorderlessButton(
                    text = "Apply All",
                    leadingIcon = AppIcons.Check,
                    selected = colorGrade.enabled,
                    onClick = {
                        onBeginEdit()
                        onApplyToAllClips(colorGrade)
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "color_apply_all_clips_button"
                )
            }
            StudioBorderlessButton(
                text = if (compareBefore) "Original" else "Compare",
                leadingIcon = EditorIcons.Compare,
                selected = compareBefore,
                onClick = { onCompareBeforeChange(!compareBefore) },
                hapticsEnabled = hapticsEnabled,
                testTag = "color_before_after_button"
            )
        }

        EditsUnderlineTabRow(
            items = ColorStudioTab.entries,
            selectedItem = activeTab,
            labelProvider = { it.label },
            onSelect = { activeTab = it },
            hapticsEnabled = hapticsEnabled,
            testTagPrefix = "color_tab"
        )

        when (activeTab) {
            ColorStudioTab.PRESETS -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ColorGradeCategory.entries.forEach { cat ->
                        StudioSelectableChip(
                            label = cat.label,
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "color_cat_${cat.name.lowercase()}"
                        )
                    }
                }

                val filteredBuiltIn = remember(selectedCategory) {
                    if (selectedCategory == ColorGradeCategory.ALL) {
                        ColorGradingEngine.builtInPresets
                    } else if (selectedCategory == ColorGradeCategory.CUSTOM) {
                        emptyList()
                    } else {
                        ColorGradingEngine.builtInPresets.filter { it.category == selectedCategory }
                    }
                }

                val showCustom = selectedCategory == ColorGradeCategory.ALL || selectedCategory == ColorGradeCategory.CUSTOM
                val proItems = remember(filteredBuiltIn, customPresets, showCustom, presetIntensity, colorGrade.presetId) {
                    buildList {
                        add(
                            com.kimo.design.components.ProFilterItem(
                                id = "none",
                                name = "Original",
                                monogram = "NO",
                                gradeSpec = ColorGradeSpec(enabled = false),
                                tintColor = Color(0xFF3A3D45),
                                isNone = true
                            )
                        )
                        if (showCustom) {
                            customPresets.forEach { custom ->
                                val tileGrade = ColorGradingEngine.interpolateWithIntensity(
                                    custom.grade.copy(presetId = custom.id),
                                    if (colorGrade.presetId == custom.id) presetIntensity else 1f
                                )
                                add(
                                    com.kimo.design.components.ProFilterItem(
                                        id = custom.id,
                                        name = custom.name,
                                        monogram = com.kimo.design.components.buildFilterMonogram(custom.name),
                                        gradeSpec = tileGrade,
                                        tintColor = Color(0xFF7B6C8D)
                                    )
                                )
                            }
                        }
                        filteredBuiltIn.forEach { preset ->
                            val tileGrade = ColorGradingEngine.interpolateWithIntensity(
                                preset.grade,
                                if (colorGrade.presetId == preset.id) presetIntensity else 1f
                            )
                            add(
                                com.kimo.design.components.ProFilterItem(
                                    id = preset.id,
                                    name = preset.name,
                                    monogram = com.kimo.design.components.buildFilterMonogram(preset.name),
                                    gradeSpec = tileGrade,
                                    tintColor = preset.swatchHexes.firstOrNull()?.let { Color(it) } ?: Color(0xFF4A6B82)
                                )
                            )
                        }
                    }
                }

                val activeSelectedId = if (!colorGrade.enabled || colorGrade.presetId == null) "none" else colorGrade.presetId
                com.kimo.design.components.KimoProFilterStrip(
                    items = proItems,
                    selectedId = activeSelectedId,
                    previewModel = previewModel,
                    hapticsEnabled = hapticsEnabled,
                    onSelect = { item ->
                        onBeginEdit()
                        if (item.isNone) {
                            onResetColorGrade()
                        } else {
                            onUpdateColorGrade(item.gradeSpec)
                        }
                    },
                    testTagPrefix = "editor_preset"
                )

                val activeItem = proItems.firstOrNull { it.id == activeSelectedId && !it.isNone }
                if (activeItem != null) {
                    com.kimo.design.components.KimoPrecisionRulerSlider(
                        label = activeItem.name,
                        valueText = "${(presetIntensity * 100f).roundToInt()}",
                        value = presetIntensity,
                        valueRange = 0f..1f,
                        bipolar = false,
                        accentFillColor = activeItem.tintColor,
                        hapticsEnabled = hapticsEnabled,
                        onBeginEdit = onBeginEdit,
                        onValueChange = { next ->
                            presetIntensity = next
                            val activePreset = ColorGradingEngine.builtInPresets
                                .firstOrNull { it.id == colorGrade.presetId }?.grade
                                ?: customPresets.firstOrNull { it.id == colorGrade.presetId }?.grade
                            if (activePreset != null) {
                                onUpdateColorGrade(
                                    ColorGradingEngine.interpolateWithIntensity(
                                        activePreset.copy(presetId = colorGrade.presetId),
                                        next
                                    )
                                )
                            } else {
                                onUpdateColorGrade(colorGrade.copy(intensity = next))
                            }
                        },
                        testTag = "color_preset_intensity_slider"
                    )
                }
            }

            ColorStudioTab.BASIC -> {
                // Ref-3 Pro Adjustment Parameter Strip + Precision Crimson-Needle Ruler Slider
                val adjustParams = remember(colorGrade) {
                    listOf(
                        com.kimo.design.components.ProAdjustParam("contrast", "Contrast", EditorIcons.AdjustContrast, colorGrade.contrast, -0.5f..0.8f, (colorGrade.contrast * 100f).roundToInt(), true),
                        com.kimo.design.components.ProAdjustParam("exposure", "Exposure", EditorIcons.AdjustExposure, colorGrade.exposure, -2f..2f, (colorGrade.exposure * 50f).roundToInt(), true),
                        com.kimo.design.components.ProAdjustParam("temperature", "Temp", EditorIcons.AdjustTemperature, colorGrade.temperature, -1f..1f, (colorGrade.temperature * 100f).roundToInt(), true),
                        com.kimo.design.components.ProAdjustParam("saturation", "Saturation", EditorIcons.AdjustSaturation, colorGrade.saturation, -1f..1f, (colorGrade.saturation * 100f).roundToInt(), true),
                        com.kimo.design.components.ProAdjustParam("sharpness", "Sharpen", EditorIcons.AdjustSharpen, colorGrade.sharpness, 0f..1f, (colorGrade.sharpness * 100f).roundToInt(), false),
                        com.kimo.design.components.ProAdjustParam("fade", "Grain & Fade", EditorIcons.AdjustGrain, colorGrade.fade, 0f..1f, (colorGrade.fade * 100f).roundToInt(), false),
                        com.kimo.design.components.ProAdjustParam("vignette", "Vignette", EditorIcons.AdjustVignette, colorGrade.vignette, 0f..1f, (colorGrade.vignette * 100f).roundToInt(), false),
                        com.kimo.design.components.ProAdjustParam("brightness", "Brightness", EditorIcons.AdjustExposure, colorGrade.brightness, -0.5f..0.5f, (colorGrade.brightness * 100f).roundToInt(), true),
                        com.kimo.design.components.ProAdjustParam("vibrance", "Vibrance", EditorIcons.AdjustSaturation, colorGrade.vibrance, -1f..1f, (colorGrade.vibrance * 100f).roundToInt(), true),
                        com.kimo.design.components.ProAdjustParam("highlights", "Highlights", EditorIcons.AdjustContrast, colorGrade.highlights, -1f..1f, (colorGrade.highlights * 100f).roundToInt(), true),
                        com.kimo.design.components.ProAdjustParam("shadows", "Shadows", EditorIcons.AdjustContrast, colorGrade.shadows, -1f..1f, (colorGrade.shadows * 100f).roundToInt(), true),
                        com.kimo.design.components.ProAdjustParam("whites", "Whites", EditorIcons.AdjustExposure, colorGrade.whites, -1f..1f, (colorGrade.whites * 100f).roundToInt(), true),
                        com.kimo.design.components.ProAdjustParam("blacks", "Blacks", EditorIcons.AdjustExposure, colorGrade.blacks, -1f..1f, (colorGrade.blacks * 100f).roundToInt(), true),
                        com.kimo.design.components.ProAdjustParam("tint", "Tint", EditorIcons.AdjustTemperature, colorGrade.tint, -1f..1f, (colorGrade.tint * 100f).roundToInt(), true)
                    )
                }
                val activeParam = adjustParams.firstOrNull { it.id == selectedAdjustId } ?: adjustParams.first()

                com.kimo.design.components.KimoProAdjustStrip(
                    params = adjustParams,
                    selectedParamId = activeParam.id,
                    onSelectParam = { selectedAdjustId = it.id },
                    onResetAll = {
                        onBeginEdit()
                        onResetColorGrade()
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTagPrefix = "color_adjust"
                )

                com.kimo.design.components.KimoPrecisionRulerSlider(
                    label = activeParam.label,
                    valueText = if (activeParam.displayInt > 0 && activeParam.bipolar) "+${activeParam.displayInt}" else "${activeParam.displayInt}",
                    value = activeParam.value,
                    valueRange = activeParam.range,
                    bipolar = activeParam.bipolar,
                    hapticsEnabled = hapticsEnabled,
                    onBeginEdit = onBeginEdit,
                    onValueChange = { v ->
                        val next = when (activeParam.id) {
                            "contrast" -> colorGrade.copy(enabled = true, contrast = v)
                            "exposure" -> colorGrade.copy(enabled = true, exposure = v)
                            "temperature" -> colorGrade.copy(enabled = true, temperature = v)
                            "saturation" -> colorGrade.copy(enabled = true, saturation = v)
                            "sharpness" -> colorGrade.copy(enabled = true, sharpness = v)
                            "fade" -> colorGrade.copy(enabled = true, fade = v)
                            "vignette" -> colorGrade.copy(enabled = true, vignette = v)
                            "brightness" -> colorGrade.copy(enabled = true, brightness = v)
                            "vibrance" -> colorGrade.copy(enabled = true, vibrance = v)
                            "highlights" -> colorGrade.copy(enabled = true, highlights = v)
                            "shadows" -> colorGrade.copy(enabled = true, shadows = v)
                            "whites" -> colorGrade.copy(enabled = true, whites = v)
                            "blacks" -> colorGrade.copy(enabled = true, blacks = v)
                            "tint" -> colorGrade.copy(enabled = true, tint = v)
                            else -> colorGrade
                        }
                        onUpdateColorGrade(next)
                    },
                    testTag = "color_${activeParam.id}_slider"
                )
            }

            ColorStudioTab.RGB_HSL -> {
                // Interactive Tone Curve Editor (RGB + R/G/B channels with drag points)
                KimoToneCurveEditor(
                    colorGrade = colorGrade,
                    onBeginEdit = onBeginEdit,
                    onUpdateColorGrade = onUpdateColorGrade,
                    hapticsEnabled = hapticsEnabled
                )

                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "HSL",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false
                    )
                    ColorSliderRow(
                        label = "Hue",
                        valueText = "${colorGrade.hslHueShift.roundToInt()}°",
                        value = colorGrade.hslHueShift,
                        valueRange = -180f..180f,
                        onValueChange = { onUpdateColorGrade(colorGrade.copy(enabled = true, hslHueShift = it)) },
                        testTag = "color_hsl_hue_slider"
                    )
                    ColorSliderRow(
                        label = "Sat",
                        valueText = String.format(Locale.US, "%+.0f%%", colorGrade.hslSaturation * 100f),
                        value = colorGrade.hslSaturation,
                        valueRange = -1f..1f,
                        onValueChange = { onUpdateColorGrade(colorGrade.copy(enabled = true, hslSaturation = it)) },
                        testTag = "color_hsl_sat_slider"
                    )
                    ColorSliderRow(
                        label = "Luma",
                        valueText = String.format(Locale.US, "%+.0f%%", colorGrade.hslLuminance * 100f),
                        value = colorGrade.hslLuminance,
                        valueRange = -0.5f..0.5f,
                        onValueChange = { onUpdateColorGrade(colorGrade.copy(enabled = true, hslLuminance = it)) },
                        testTag = "color_hsl_lum_slider"
                    )
                }
            }

            ColorStudioTab.WHEELS_LUT -> {
                // Da Vinci Resolve-style 2D Color Wheels (Shadows / Midtones / Highlights + Luma trims)
                KimoColorWheelsBoard(
                    colorGrade = colorGrade,
                    onBeginEdit = onBeginEdit,
                    onUpdateColorGrade = onUpdateColorGrade,
                    hapticsEnabled = hapticsEnabled
                )

                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "3D LUT",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = colorGrade.lutName ?: "None",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        StudioBorderlessButton(
                            text = if (colorGrade.lutPath == null) "Import" else "Replace",
                            leadingIcon = MediaIcons.Upload,
                            onClick = { lutLauncher.launch(arrayOf("*/*")) },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "color_import_lut_button"
                        )
                    }

                    if (colorGrade.lutPath != null) {
                        ColorSliderRow(
                            label = "LUT Mix",
                            valueText = "${(colorGrade.lutIntensity * 100f).roundToInt()}%",
                            value = colorGrade.lutIntensity,
                            valueRange = 0f..1f,
                            onValueChange = { onUpdateColorGrade(colorGrade.copy(enabled = true, lutIntensity = it)) },
                            testTag = "color_lut_intensity_slider"
                        )
                    }
                }
            }
        }

        EditsFullWidthResetButton(
            text = "Reset",
            onClick = {
                onBeginEdit()
                onResetColorGrade()
            },
            hapticsEnabled = hapticsEnabled,
            testTag = "color_reset_button"
        )
    }
}

@Composable
private fun ColorSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    EditsSliderRow(
        label = label,
        valueText = valueText,
        value = value.coerceIn(valueRange.start, valueRange.endInclusive),
        onValueChange = onValueChange,
        valueRange = valueRange,
        testTag = testTag
    )
}
