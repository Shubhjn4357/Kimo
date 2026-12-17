package com.kimo.features.studio
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.kimo.core.color.ColorGradeCategory
import com.kimo.core.color.ColorGradingEngine
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.CustomColorPreset
import com.kimo.core.model.HslColorBand
import com.kimo.design.components.KimoColorWheelsBoard
import com.kimo.design.components.KimoLiveFilterTile
import com.kimo.features.studio.color.KimoToneCurveEditor
import com.kimo.design.components.EditsCustomActionPill
import com.kimo.design.components.EditsCustomChip
import com.kimo.design.components.EditsCustomSectionContainer
import com.kimo.design.components.EditsFullWidthResetButton
import com.kimo.design.components.EditsSliderRow
import com.kimo.design.components.EditsUnderlineTabRow
import com.kimo.design.tokens.KimoDesign
import java.util.Locale
import kotlin.math.roundToInt

private enum class ColorStudioTab(val label: String) {
    ESSENTIALS("Essentials"),
    PRO_GRADE("Pro Grade")
}

private enum class ProGradeSubTab(val label: String) {
    FINE_ADJUST("Fine Adjust"),
    HSL_MIXER("HSL"),
    CURVES("Curves"),
    WHEELS_LUT("Wheels & LUT")
}

private enum class VideoScopeMode(val label: String) {
    WAVEFORM("Waveform"),
    RGB_PARADE("RGB Parade"),
    VECTORSCOPE("Vectorscope")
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
    onApplyCopycatGrade: ((ColorGradeSpec, String) -> Unit)? = null,
    showFloatingScopes: Boolean = false,
    onToggleFloatingScopes: ((Boolean) -> Unit)? = null,
    selectedHslBand: HslColorBand = HslColorBand.RED,
    onSelectHslBand: ((HslColorBand) -> Unit)? = null,
    isCanvasColorTouchActive: Boolean = false,
    onToggleCanvasColorTouch: ((Boolean) -> Unit)? = null,
    hasCopiedAttributes: Boolean = false,
    onCopyClipAttributes: (() -> Unit)? = null,
    onOpenPasteAttributes: (() -> Unit)? = null,
    simpleStudioMode: Boolean = false,
    savedCameraLooks: List<CustomColorPreset> = emptyList(),
    modifier: Modifier = Modifier,
    previewModel: Any? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeTab by rememberSaveable { mutableStateOf(ColorStudioTab.ESSENTIALS) }
    var proGradeUnlocked by rememberSaveable(simpleStudioMode) { mutableStateOf(!simpleStudioMode) }
    var showMoreBasicSliders by rememberSaveable { mutableStateOf(false) }
    var activeProSubTab by rememberSaveable { mutableStateOf(ProGradeSubTab.FINE_ADJUST) }
    var selectedCategory by rememberSaveable { mutableStateOf(ColorGradeCategory.ALL) }
    var showCategoryChips by rememberSaveable { mutableStateOf(false) }
    var selectedAdjustId by rememberSaveable { mutableStateOf("contrast") }
    var presetIntensity by rememberSaveable(colorGrade.presetId) { mutableFloatStateOf(colorGrade.intensity) }
    var copycatBaseGrade by remember { mutableStateOf<ColorGradeSpec?>(null) }
    var isAnalyzingCopycat by remember { mutableStateOf(false) }
    LaunchedEffect(colorGrade.presetId) {
        if (colorGrade.presetId == "copycat" && copycatBaseGrade == null) {
            copycatBaseGrade = colorGrade
        } else if (colorGrade.presetId != "copycat") {
            copycatBaseGrade = null
        }
    }
    val effectiveTab = if (simpleStudioMode && !proGradeUnlocked) ColorStudioTab.ESSENTIALS else activeTab
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetNameInput by rememberSaveable { mutableStateOf("") }
    var showScopes by rememberSaveable { mutableStateOf(false) }
    var scopeMode by rememberSaveable { mutableStateOf(VideoScopeMode.WAVEFORM) }
    var localSelectedHslBand by rememberSaveable { mutableStateOf(selectedHslBand) }
    val activeHslBand = if (onSelectHslBand != null) selectedHslBand else localSelectedHslBand

    val lutLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportCubeLut(uri)
        }
    }

    val copycatImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isAnalyzingCopycat = true
            scope.launch {
                val extracted = ColorGradingEngine.extractColorGradeFromImageUri(context, uri)
                isAnalyzingCopycat = false
                if (extracted != null) {
                    val (grade, sourceLabel) = extracted
                    copycatBaseGrade = grade
                    presetIntensity = 1.0f
                    if (onApplyCopycatGrade != null) {
                        onApplyCopycatGrade(grade, "Copycat · $sourceLabel")
                    } else {
                        onBeginEdit()
                        onUpdateColorGrade(grade)
                    }
                }
            }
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
                EditsCustomActionPill(
                    text = "Save",
                    selected = true,
                    onClick = {
                        val trimmed = presetNameInput.trim()
                        if (trimmed.isNotEmpty()) {
                            onSaveCustomPreset(trimmed, colorGrade)
                            presetNameInput = ""
                            showSaveDialog = false
                        }
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "color_save_preset_confirm"
                )
            },
            dismissButton = {
                EditsCustomActionPill(
                    text = "Cancel",
                    onClick = { showSaveDialog = false },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "color_save_preset_cancel"
                )
            }
        )
    }

    val activePresetName = remember(colorGrade, customPresets, savedCameraLooks) {
        if (!colorGrade.enabled) "Original"
        else ColorGradingEngine.builtInPresets.firstOrNull { it.id == colorGrade.presetId }?.name
            ?: customPresets.firstOrNull { it.id == colorGrade.presetId }?.name
            ?: savedCameraLooks.firstOrNull { it.id == colorGrade.presetId }?.name
            ?: when (colorGrade.presetId) {
                "log_rec709" -> "Log→709"
                "copycat" -> "Copycat Layer"
                else -> "Custom"
            }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Clean Header: Active Look + Copycat Image Grade + Single Compare Before/After Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Color",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = activePresetName,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (colorGrade.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EditsCustomActionPill(
                    text = if (isAnalyzingCopycat) "Matching…" else "Copycat",
                    leadingIcon = MediaIcons.Image,
                    selected = colorGrade.enabled && colorGrade.presetId == "copycat",
                    onClick = {
                        if (!isAnalyzingCopycat) {
                            copycatImageLauncher.launch(
                                androidx.activity.result.PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        }
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "color_copycat_button"
                )
                EditsCustomActionPill(
                    text = if (compareBefore) "Original" else "Compare",
                    leadingIcon = EditorIcons.Compare,
                    selected = compareBefore,
                    onClick = { onCompareBeforeChange(!compareBefore) },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "color_before_after_button"
                )
            }
        }

        if (!simpleStudioMode || proGradeUnlocked) {
            EditsUnderlineTabRow(
                items = ColorStudioTab.entries,
                selectedItem = effectiveTab,
                labelProvider = { it.label },
                onSelect = { activeTab = it },
                hapticsEnabled = hapticsEnabled,
                testTagPrefix = "color_tab"
            )
        }

        when (effectiveTab) {
            ColorStudioTab.ESSENTIALS -> {
                // Visual Preset Strip + optional compact category filter
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Filters & Looks",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    EditsCustomChip(
                        label = if (selectedCategory == ColorGradeCategory.ALL) "Category" else selectedCategory.label,
                        selected = showCategoryChips || selectedCategory != ColorGradeCategory.ALL,
                        onClick = { showCategoryChips = !showCategoryChips },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "color_category_toggle_chip"
                    )
                }

                if (showCategoryChips) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ColorGradeCategory.entries.forEach { cat ->
                            EditsCustomChip(
                                label = cat.label,
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "color_cat_${cat.name.lowercase()}"
                            )
                        }
                    }
                }

                val filteredBuiltIn = remember(selectedCategory) {
                    if (selectedCategory == ColorGradeCategory.ALL) {
                        ColorGradingEngine.builtInPresets
                    } else if (selectedCategory == ColorGradeCategory.CUSTOM) {
                        emptyList()
                    } else {
                        ColorGradingEngine.builtInPresets.filter {
                            ColorGradingEngine.matchesCategory(it, selectedCategory)
                        }
                    }
                }

                val showCustom = selectedCategory == ColorGradeCategory.ALL || selectedCategory == ColorGradeCategory.CUSTOM
                val showSavedCameraLooks = selectedCategory == ColorGradeCategory.ALL ||
                    selectedCategory == ColorGradeCategory.CAMERA ||
                    selectedCategory == ColorGradeCategory.CUSTOM
                val proItems = remember(filteredBuiltIn, customPresets, savedCameraLooks, showCustom, showSavedCameraLooks) {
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
                        if (showSavedCameraLooks) {
                            savedCameraLooks.forEach { camLook ->
                                add(
                                    com.kimo.design.components.ProFilterItem(
                                        id = camLook.id,
                                        name = camLook.name,
                                        monogram = com.kimo.design.components.buildFilterMonogram(camLook.name),
                                        gradeSpec = camLook.grade.copy(presetId = camLook.id),
                                        tintColor = Color(0xFF2A7B88)
                                    )
                                )
                            }
                        }
                        if (showCustom) {
                            customPresets.forEach { custom ->
                                add(
                                    com.kimo.design.components.ProFilterItem(
                                        id = custom.id,
                                        name = custom.name,
                                        monogram = com.kimo.design.components.buildFilterMonogram(custom.name),
                                        gradeSpec = custom.grade.copy(presetId = custom.id),
                                        tintColor = Color(0xFF7B6C8D)
                                    )
                                )
                            }
                        }
                        filteredBuiltIn.forEach { preset ->
                            add(
                                com.kimo.design.components.ProFilterItem(
                                    id = preset.id,
                                    name = preset.name,
                                    monogram = com.kimo.design.components.buildFilterMonogram(preset.name),
                                    gradeSpec = preset.grade,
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
                val isCopycatActive = colorGrade.enabled && colorGrade.presetId == "copycat"
                if (activeItem != null || isCopycatActive) {
                    val sliderLabel = activeItem?.name ?: "Copycat"
                    val sliderTint = activeItem?.tintColor ?: MaterialTheme.colorScheme.primary
                    com.kimo.design.components.KimoPrecisionRulerSlider(
                        label = sliderLabel,
                        valueText = "${(presetIntensity * 100f).roundToInt()}",
                        value = presetIntensity,
                        valueRange = 0f..1f,
                        bipolar = false,
                        accentFillColor = sliderTint,
                        hapticsEnabled = hapticsEnabled,
                        onBeginEdit = onBeginEdit,
                        onValueChange = { next ->
                            presetIntensity = next
                            val activePreset = if (isCopycatActive) {
                                copycatBaseGrade ?: colorGrade
                            } else {
                                ColorGradingEngine.builtInPresets
                                    .firstOrNull { it.id == colorGrade.presetId }?.grade
                                    ?: customPresets.firstOrNull { it.id == colorGrade.presetId }?.grade
                                    ?: savedCameraLooks.firstOrNull { it.id == colorGrade.presetId }?.grade
                            }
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

                // 3 Core Daily Sliders upfront: Brightness, Contrast, Saturation
                EditsCustomSectionContainer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("color_essentials_sliders_card")
                ) {
                    val brightInt = (colorGrade.brightness * 100f).roundToInt()
                    ColorSliderRow(
                        label = "Brightness",
                        valueText = if (brightInt > 0) "+$brightInt" else "$brightInt",
                        value = colorGrade.brightness,
                        valueRange = -0.5f..0.5f,
                        onValueChange = {
                            onBeginEdit()
                            onUpdateColorGrade(colorGrade.copy(enabled = true, brightness = it))
                        },
                        testTag = "color_brightness_slider"
                    )
                    val contrastInt = (colorGrade.contrast * 100f).roundToInt()
                    ColorSliderRow(
                        label = "Contrast",
                        valueText = if (contrastInt > 0) "+$contrastInt" else "$contrastInt",
                        value = colorGrade.contrast,
                        valueRange = -0.5f..0.8f,
                        onValueChange = {
                            onBeginEdit()
                            onUpdateColorGrade(colorGrade.copy(enabled = true, contrast = it))
                        },
                        testTag = "color_contrast_slider"
                    )
                    val satInt = (colorGrade.saturation * 100f).roundToInt()
                    ColorSliderRow(
                        label = "Saturation",
                        valueText = if (satInt > 0) "+$satInt" else "$satInt",
                        value = colorGrade.saturation,
                        valueRange = -1f..1f,
                        onValueChange = {
                            onBeginEdit()
                            onUpdateColorGrade(colorGrade.copy(enabled = true, saturation = it))
                        },
                        testTag = "color_saturation_slider"
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EditsCustomActionPill(
                            text = if (showMoreBasicSliders) "Hide fine tone" else "Advanced tone",
                            leadingIcon = if (showMoreBasicSliders) AppIcons.ExpandLess else AppIcons.ExpandMore,
                            selected = showMoreBasicSliders,
                            onClick = { showMoreBasicSliders = !showMoreBasicSliders },
                            hapticsEnabled = hapticsEnabled,
                            modifier = Modifier.weight(1f),
                            testTag = "color_essentials_advanced_toggle"
                        )
                        if (simpleStudioMode && !proGradeUnlocked) {
                            EditsCustomActionPill(
                                text = "Pro Grade",
                                leadingIcon = EditorIcons.Tune,
                                selected = false,
                                onClick = {
                                    proGradeUnlocked = true
                                    activeTab = ColorStudioTab.PRO_GRADE
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "color_unlock_pro_grade_button"
                            )
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(visible = showMoreBasicSliders) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val expInt = (colorGrade.exposure * 50f).roundToInt()
                            ColorSliderRow(
                                label = "Exposure",
                                valueText = if (expInt > 0) "+$expInt" else "$expInt",
                                value = colorGrade.exposure,
                                valueRange = -2f..2f,
                                onValueChange = {
                                    onBeginEdit()
                                    onUpdateColorGrade(colorGrade.copy(enabled = true, exposure = it))
                                },
                                testTag = "color_basic_exposure_slider"
                            )
                            val tempInt = (colorGrade.temperature * 100f).roundToInt()
                            ColorSliderRow(
                                label = "Warmth",
                                valueText = if (tempInt > 0) "+$tempInt" else "$tempInt",
                                value = colorGrade.temperature,
                                valueRange = -1f..1f,
                                onValueChange = {
                                    onBeginEdit()
                                    onUpdateColorGrade(colorGrade.copy(enabled = true, temperature = it))
                                },
                                testTag = "color_basic_warmth_slider"
                            )
                            val sharpInt = (colorGrade.sharpness * 100f).roundToInt()
                            ColorSliderRow(
                                label = "Sharpen",
                                valueText = "$sharpInt%",
                                value = colorGrade.sharpness,
                                valueRange = 0f..1f,
                                onValueChange = {
                                    onBeginEdit()
                                    onUpdateColorGrade(colorGrade.copy(enabled = true, sharpness = it))
                                },
                                testTag = "color_basic_sharpen_slider"
                            )
                        }
                    }
                }
            }

            ColorStudioTab.PRO_GRADE -> {
                // Pro Action Row: Log→Rec.709 + Apply All + Scopes + Copy/Paste FX + Save Preset
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isLogRec709 = colorGrade.enabled && colorGrade.presetId == "log_rec709"
                    EditsCustomActionPill(
                        text = "Log→709",
                        leadingIcon = AppIcons.Sparkle,
                        selected = isLogRec709,
                        onClick = {
                            onBeginEdit()
                            if (isLogRec709) {
                                onResetColorGrade()
                            } else {
                                onUpdateColorGrade(
                                    colorGrade.copy(
                                        enabled = true,
                                        presetId = "log_rec709",
                                        contrast = 0.28f,
                                        saturation = 0.26f,
                                        vibrance = 0.16f,
                                        shadows = -0.14f,
                                        highlights = 0.10f,
                                        intensity = 1f
                                    )
                                )
                            }
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "color_log_to_rec709_button"
                    )
                    if (onApplyToAllClips != null) {
                        EditsCustomActionPill(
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
                    val scopesActive = if (onToggleFloatingScopes != null) showFloatingScopes else showScopes
                    EditsCustomActionPill(
                        text = if (scopesActive) "Scopes: ON" else "Scopes",
                        selected = scopesActive,
                        onClick = {
                            if (onToggleFloatingScopes != null) {
                                onToggleFloatingScopes(!showFloatingScopes)
                            } else {
                                showScopes = !showScopes
                            }
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "color_toggle_scopes_button"
                    )
                    if (onCopyClipAttributes != null) {
                        EditsCustomActionPill(
                            text = "Copy FX",
                            leadingIcon = AppIcons.Copy,
                            onClick = onCopyClipAttributes,
                            hapticsEnabled = hapticsEnabled,
                            testTag = "color_copy_fx_button"
                        )
                    }
                    if (onOpenPasteAttributes != null && hasCopiedAttributes) {
                        EditsCustomActionPill(
                            text = "Paste FX",
                            leadingIcon = AppIcons.Sparkle,
                            selected = true,
                            onClick = onOpenPasteAttributes,
                            hapticsEnabled = hapticsEnabled,
                            testTag = "color_paste_fx_button"
                        )
                    }
                    EditsCustomActionPill(
                        text = "Save",
                        leadingIcon = AppIcons.Save,
                        onClick = { showSaveDialog = true },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "color_save_preset_button"
                    )
                }

                EditsUnderlineTabRow(
                    items = ProGradeSubTab.entries,
                    selectedItem = activeProSubTab,
                    labelProvider = { it.label },
                    onSelect = { activeProSubTab = it },
                    darkChrome = false,
                    hapticsEnabled = hapticsEnabled,
                    testTagPrefix = "color_pro_subtab"
                )

                // Inline Scopes Card fallback when floating PiP overlay is not attached
                if (onToggleFloatingScopes == null && showScopes) {
                    LiveColorScopesCard(
                        colorGrade = if (compareBefore) ColorGradeSpec(enabled = false) else colorGrade,
                        scopeMode = scopeMode,
                        hapticsEnabled = hapticsEnabled,
                        onSelectScopeMode = { scopeMode = it }
                    )
                }

                when (activeProSubTab) {
                    ProGradeSubTab.FINE_ADJUST -> {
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

                    ProGradeSubTab.HSL_MIXER -> {
                        StudioHslSecondaryMixerSection(
                            colorGrade = colorGrade,
                            selectedBand = activeHslBand,
                            isCanvasColorTouchActive = isCanvasColorTouchActive,
                            hapticsEnabled = hapticsEnabled,
                            onSelectBand = { band ->
                                localSelectedHslBand = band
                                onSelectHslBand?.invoke(band)
                            },
                            onToggleCanvasColorTouch = { active ->
                                onToggleCanvasColorTouch?.invoke(active)
                            },
                            onBeginEdit = onBeginEdit,
                            onUpdateColorGrade = onUpdateColorGrade
                        )
                    }

                    ProGradeSubTab.CURVES -> {
                        KimoToneCurveEditor(
                            colorGrade = colorGrade,
                            onBeginEdit = onBeginEdit,
                            onUpdateColorGrade = onUpdateColorGrade,
                            hapticsEnabled = hapticsEnabled
                        )

                        EditsCustomSectionContainer(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Global HSL",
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

                    ProGradeSubTab.WHEELS_LUT -> {
                        KimoColorWheelsBoard(
                            colorGrade = colorGrade,
                            onBeginEdit = onBeginEdit,
                            onUpdateColorGrade = onUpdateColorGrade,
                            hapticsEnabled = hapticsEnabled
                        )

                        EditsCustomSectionContainer(modifier = Modifier.fillMaxWidth()) {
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
                                EditsCustomActionPill(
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

/**
 * Live Video Scopes (Waveform / RGB Parade / Vectorscope) responding dynamically to the active ColorGradeSpec matrix.
 */
@Composable
private fun LiveColorScopesCard(
    colorGrade: ColorGradeSpec,
    scopeMode: VideoScopeMode,
    hapticsEnabled: Boolean,
    onSelectScopeMode: (VideoScopeMode) -> Unit
) {
    val matrix = remember(colorGrade) {
        if (colorGrade.enabled) ColorGradingEngine.computeColorMatrixArray(colorGrade)
        else floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    }

    EditsCustomSectionContainer(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("color_live_scopes_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VideoScopeMode.entries.forEach { mode ->
                EditsCustomChip(
                    label = mode.label,
                    selected = scopeMode == mode,
                    onClick = { onSelectScopeMode(mode) },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "scope_mode_${mode.name.lowercase()}"
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(86.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(KimoDesign.colors.mediaStageBackground)
                .padding(6.dp)
        ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Subtle IRE graticule lines (0%, 25%, 50%, 75%, 100%)
                    for (step in 1..3) {
                        val y = size.height * (step / 4f)
                        drawLine(
                            color = Color.White.copy(alpha = 0.10f),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1f
                        )
                    }

                    fun transformRgb(r: Float, g: Float, b: Float): Triple<Float, Float, Float> {
                        val ro = (matrix[0] * r + matrix[1] * g + matrix[2] * b + matrix[4] / 255f).coerceIn(0f, 1f)
                        val go = (matrix[5] * r + matrix[6] * g + matrix[7] * b + matrix[9] / 255f).coerceIn(0f, 1f)
                        val bo = (matrix[10] * r + matrix[11] * g + matrix[12] * b + matrix[14] / 255f).coerceIn(0f, 1f)
                        return Triple(ro, go, bo)
                    }

                    val samples = 48
                    when (scopeMode) {
                        VideoScopeMode.WAVEFORM -> {
                            val path = Path()
                            for (i in 0 until samples) {
                                val t = i.toFloat() / (samples - 1).toFloat()
                                val baseLuma = (0.14f + 0.72f * t + 0.08f * kotlin.math.sin(t * 9.4f)).coerceIn(0f, 1f)
                                val (ro, go, bo) = transformRgb(baseLuma, baseLuma * 0.98f, baseLuma * 0.96f)
                                val luma = (0.2126f * ro + 0.7152f * go + 0.0722f * bo).coerceIn(0f, 1f)
                                val x = t * size.width
                                val y = size.height * (1f - luma)
                                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(path, color = Color(0xFF80DEEA), style = Stroke(width = 2.2f))
                        }
                        VideoScopeMode.RGB_PARADE -> {
                            val thirdW = size.width / 3f
                            val chColors = listOf(Color(0xFFFF5252), Color(0xFF69F0AE), Color(0xFF448AFF))
                            for (ch in 0..2) {
                                val path = Path()
                                val startX = ch * thirdW
                                for (i in 0 until 24) {
                                    val t = i.toFloat() / 23f
                                    val ramp = (0.12f + 0.76f * t + 0.07f * kotlin.math.cos(t * 7.5f + ch)).coerceIn(0f, 1f)
                                    val (ro, go, bo) = transformRgb(ramp, ramp, ramp)
                                    val v = when (ch) {
                                        0 -> ro
                                        1 -> go
                                        else -> bo
                                    }
                                    val x = startX + t * (thirdW - 4f) + 2f
                                    val y = size.height * (1f - v)
                                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                }
                                drawPath(path, color = chColors[ch], style = Stroke(width = 2f))
                            }
                        }
                        VideoScopeMode.VECTORSCOPE -> {
                            val cx = size.width * 0.5f
                            val cy = size.height * 0.5f
                            val radius = (minOf(size.width, size.height) * 0.44f).coerceAtLeast(14f)
                            drawCircle(Color.White.copy(alpha = 0.22f), radius, Offset(cx, cy), style = Stroke(1.2f))
                            drawCircle(Color.White.copy(alpha = 0.12f), radius * 0.5f, Offset(cx, cy), style = Stroke(1f))
                            // Skin-tone I-line (~123 deg)
                            drawLine(
                                color = Color(0xFFFFCC80).copy(alpha = 0.45f),
                                start = Offset(cx, cy),
                                end = Offset(cx - radius * 0.55f, cy - radius * 0.82f),
                                strokeWidth = 1.2f
                            )
                            val swatches = listOf(
                                Triple(0.85f, 0.22f, 0.22f) to Color(0xFFFF5252),
                                Triple(0.85f, 0.78f, 0.20f) to Color(0xFFFFD54F),
                                Triple(0.24f, 0.80f, 0.30f) to Color(0xFF69F0AE),
                                Triple(0.20f, 0.78f, 0.82f) to Color(0xFF40C4FF),
                                Triple(0.28f, 0.38f, 0.88f) to Color(0xFF536DFE),
                                Triple(0.82f, 0.26f, 0.78f) to Color(0xFFFF4081)
                            )
                            swatches.forEach { (rgb, col) ->
                                val (ro, go, bo) = transformRgb(rgb.first, rgb.second, rgb.third)
                                val luma = 0.2126f * ro + 0.7152f * go + 0.0722f * bo
                                val cb = (bo - luma) * 0.9f
                                val cr = (ro - luma) * 0.9f
                                val px = (cx + cb * radius * 1.45f).coerceIn(cx - radius, cx + radius)
                                val py = (cy - cr * radius * 1.45f).coerceIn(cy - radius, cy + radius)
                                drawCircle(col.copy(alpha = 0.85f), radius = 3.6f, center = Offset(px, py))
                            }
                        }
                    }
                }
            }
        }
    }

