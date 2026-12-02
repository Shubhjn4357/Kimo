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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import com.kimo.design.components.KimoToneCurveEditor
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioSegmentedCapsule
import com.kimo.design.components.StudioSurfaceCard
import java.util.Locale
import kotlin.math.roundToInt

private enum class ColorStudioTab(val label: String) {
    PRESETS("Presets"),
    BASIC("Basic"),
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
    modifier: Modifier = Modifier,
    previewModel: Any? = null
) {
    var activeTab by rememberSaveable { mutableStateOf(ColorStudioTab.PRESETS) }
    var selectedCategory by rememberSaveable { mutableStateOf(ColorGradeCategory.ALL) }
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
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Quick Action Row: Compare, Save, Reset
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StudioBorderlessButton(
                text = if (compareBefore) "Original" else "Compare",
                leadingIcon = EditorIcons.Compare,
                selected = compareBefore,
                onClick = { onCompareBeforeChange(!compareBefore) },
                hapticsEnabled = hapticsEnabled,
                testTag = "color_before_after_button"
            )
            StudioBorderlessButton(
                text = "Save",
                leadingIcon = AppIcons.Save,
                onClick = { showSaveDialog = true },
                hapticsEnabled = hapticsEnabled,
                testTag = "color_save_preset_button"
            )
            StudioBorderlessButton(
                text = "Reset",
                leadingIcon = AppIcons.Reset,
                onClick = {
                    onBeginEdit()
                    onResetColorGrade()
                },
                hapticsEnabled = hapticsEnabled,
                testTag = "color_reset_button"
            )
        }

        StudioSegmentedCapsule(
            items = ColorStudioTab.entries,
            selectedItem = activeTab,
            labelFor = { it.label },
            onSelect = { activeTab = it },
            hapticsEnabled = hapticsEnabled,
            testTagFor = { "color_tab_${it.name.lowercase()}" }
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
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = {
                                Text(
                                    text = cat.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (showCustom) {
                        customPresets.forEach { custom ->
                            val selected = colorGrade.enabled && colorGrade.presetId == custom.id
                            val tileGrade = remember(custom.id, custom.grade, presetIntensity) {
                                ColorGradingEngine.interpolateWithIntensity(
                                    custom.grade.copy(presetId = custom.id),
                                    presetIntensity
                                )
                            }
                            KimoLiveFilterTile(
                                label = custom.name,
                                gradeSpec = tileGrade,
                                selected = selected,
                                previewModel = previewModel,
                                tileWidth = 86.dp,
                                previewHeight = 62.dp,
                                hapticsEnabled = hapticsEnabled,
                                onClick = {
                                    onBeginEdit()
                                    onUpdateColorGrade(tileGrade)
                                },
                                testTag = "editor_custom_preset_${custom.id}"
                            )
                        }
                    }

                    filteredBuiltIn.forEach { preset ->
                        val selected = colorGrade.enabled && colorGrade.presetId == preset.id
                        val tileGrade = remember(preset.id, presetIntensity) {
                            ColorGradingEngine.interpolateWithIntensity(preset.grade, presetIntensity)
                        }
                        val swatchColor = preset.swatchHexes.firstOrNull()?.let { Color(it) }
                        KimoLiveFilterTile(
                            label = preset.name,
                            gradeSpec = tileGrade,
                            selected = selected,
                            previewModel = previewModel,
                            accentHintColor = swatchColor,
                            tileWidth = 86.dp,
                            previewHeight = 62.dp,
                            hapticsEnabled = hapticsEnabled,
                            onClick = {
                                onBeginEdit()
                                onUpdateColorGrade(tileGrade)
                            },
                            testTag = "editor_preset_${preset.id}"
                        )
                    }
                }

                if (colorGrade.enabled && colorGrade.presetId != null) {
                    ColorSliderRow(
                        label = "Intensity",
                        valueText = "${(presetIntensity * 100f).roundToInt()}%",
                        value = presetIntensity,
                        valueRange = 0f..1f,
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
                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    ColorSliderRow(
                        label = "Exposure",
                        valueText = String.format(Locale.US, "%+.2f", colorGrade.exposure),
                        value = colorGrade.exposure,
                        valueRange = -2f..2f,
                        onValueChange = { onUpdateColorGrade(colorGrade.copy(enabled = true, exposure = it)) },
                        testTag = "color_exposure_slider"
                    )
                    ColorSliderRow(
                        label = "Brightness",
                        valueText = String.format(Locale.US, "%+.0f%%", colorGrade.brightness * 100f),
                        value = colorGrade.brightness,
                        valueRange = -0.5f..0.5f,
                        onValueChange = { onUpdateColorGrade(colorGrade.copy(enabled = true, brightness = it)) },
                        testTag = "color_brightness_slider"
                    )
                    ColorSliderRow(
                        label = "Contrast",
                        valueText = String.format(Locale.US, "%+.0f%%", colorGrade.contrast * 100f),
                        value = colorGrade.contrast,
                        valueRange = -0.5f..0.8f,
                        onValueChange = { onUpdateColorGrade(colorGrade.copy(enabled = true, contrast = it)) },
                        testTag = "color_contrast_slider"
                    )
                    ColorSliderRow(
                        label = "Saturation",
                        valueText = String.format(Locale.US, "%+.0f%%", colorGrade.saturation * 100f),
                        value = colorGrade.saturation,
                        valueRange = -1f..1f,
                        onValueChange = { onUpdateColorGrade(colorGrade.copy(enabled = true, saturation = it)) },
                        testTag = "color_saturation_slider"
                    )
                    ColorSliderRow(
                        label = "Temp",
                        valueText = String.format(Locale.US, "%+.0f", colorGrade.temperature * 100f),
                        value = colorGrade.temperature,
                        valueRange = -1f..1f,
                        onValueChange = { onUpdateColorGrade(colorGrade.copy(enabled = true, temperature = it)) },
                        testTag = "color_temperature_slider"
                    )
                    ColorSliderRow(
                        label = "Tint",
                        valueText = String.format(Locale.US, "%+.0f", colorGrade.tint * 100f),
                        value = colorGrade.tint,
                        valueRange = -1f..1f,
                        onValueChange = { onUpdateColorGrade(colorGrade.copy(enabled = true, tint = it)) },
                        testTag = "color_tint_slider"
                    )
                    ColorSliderRow(
                        label = "Highlights",
                        valueText = String.format(Locale.US, "%+.0f", colorGrade.highlights * 100f),
                        value = colorGrade.highlights,
                        valueRange = -1f..1f,
                        onValueChange = { onUpdateColorGrade(colorGrade.copy(enabled = true, highlights = it)) },
                        testTag = "color_highlights_slider"
                    )
                    ColorSliderRow(
                        label = "Shadows",
                        valueText = String.format(Locale.US, "%+.0f", colorGrade.shadows * 100f),
                        value = colorGrade.shadows,
                        valueRange = -1f..1f,
                        onValueChange = { onUpdateColorGrade(colorGrade.copy(enabled = true, shadows = it)) },
                        testTag = "color_shadows_slider"
                    )
                    ColorSliderRow(
                        label = "Whites",
                        valueText = String.format(Locale.US, "%+.0f", colorGrade.whites * 100f),
                        value = colorGrade.whites,
                        valueRange = -1f..1f,
                        onValueChange = { onUpdateColorGrade(colorGrade.copy(enabled = true, whites = it)) },
                        testTag = "color_whites_slider"
                    )
                    ColorSliderRow(
                        label = "Blacks",
                        valueText = String.format(Locale.US, "%+.0f", colorGrade.blacks * 100f),
                        value = colorGrade.blacks,
                        valueRange = -1f..1f,
                        onValueChange = { onUpdateColorGrade(colorGrade.copy(enabled = true, blacks = it)) },
                        testTag = "color_blacks_slider"
                    )
                    ColorSliderRow(
                        label = "Vibrance",
                        valueText = String.format(Locale.US, "%+.0f", colorGrade.vibrance * 100f),
                        value = colorGrade.vibrance,
                        valueRange = -1f..1f,
                        onValueChange = { onUpdateColorGrade(colorGrade.copy(enabled = true, vibrance = it)) },
                        testTag = "color_vibrance_slider"
                    )
                    ColorSliderRow(
                        label = "Sharpness",
                        valueText = "${(colorGrade.sharpness * 100f).roundToInt()}%",
                        value = colorGrade.sharpness,
                        valueRange = 0f..1f,
                        onValueChange = { onUpdateColorGrade(colorGrade.copy(enabled = true, sharpness = it)) },
                        testTag = "color_sharpness_slider"
                    )
                    ColorSliderRow(
                        label = "Vignette",
                        valueText = "${(colorGrade.vignette * 100f).roundToInt()}%",
                        value = colorGrade.vignette,
                        valueRange = 0f..1f,
                        onValueChange = { onUpdateColorGrade(colorGrade.copy(enabled = true, vignette = it)) },
                        testTag = "color_vignette_slider"
                    )
                    ColorSliderRow(
                        label = "Fade",
                        valueText = "${(colorGrade.fade * 100f).roundToInt()}%",
                        value = colorGrade.fade,
                        valueRange = 0f..1f,
                        onValueChange = { onUpdateColorGrade(colorGrade.copy(enabled = true, fade = it)) },
                        testTag = "color_fade_slider"
                    )
                }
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            softWrap = false
        )
    }
    Slider(
        value = value.coerceIn(valueRange.start, valueRange.endInclusive),
        onValueChange = onValueChange,
        valueRange = valueRange,
        modifier = Modifier.testTag(testTag)
    )
}
