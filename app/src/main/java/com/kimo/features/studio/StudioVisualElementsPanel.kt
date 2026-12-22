package com.kimo.features.studio

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kimo.core.storage.VisualElementPresetStore
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.core.visualelements.ElementLayer
import com.kimo.core.visualelements.VisualAnimationPreset
import com.kimo.core.visualelements.VisualElement
import com.kimo.core.visualelements.VisualElementAnimationEngine
import com.kimo.core.visualelements.VisualElementType
import com.kimo.core.visualelements.VisualFilter
import com.kimo.core.visualelements.VisualOutAnimationPreset
import com.kimo.core.visualelements.VisualStyleClipboard
import com.kimo.core.visualelements.VisualTemplate
import com.kimo.core.visualelements.VisualTemplateLibrary
import com.kimo.design.components.EditsUnderlineTabRow
import com.kimo.design.components.KimoColorPaletteRow
import com.kimo.design.components.StudioAlertDialog
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioSettingSwitchRow
import com.kimo.design.components.StudioSlider
import com.kimo.design.tokens.KimoHaptics
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private enum class VisualStudioTab(val label: String) {
    LIBRARY("Templates"),
    EDIT("Edit"),
    LAYERS("Layers")
}

private enum class VisualEditSubTab(val label: String) {
    CONTENT("Content"),
    LAYOUT("Layout"),
    COLOR("Color"),
    MOTION("Motion")
}

private val PROP_BG_SWATCHES = listOf(
    0xCC161B26L,
    0xF2FFFFFFL,
    0xFFDC2626L,
    0xFF10B981L,
    0xFF7C3AEDL,
    0xFF0284C7L,
    0xFFF59E0BL,
    0x00000000L
)

private val PROP_ACCENT_SWATCHES = listOf(
    0xFF38BDF8L,
    0xFFFDE047L,
    0xFFFB7185L,
    0xFF34D399L,
    0xFFA78BFAL,
    0xFFFF8A65L,
    0xFF00F5D4L,
    0xFFFFFFFFL
)

private val PROP_FG_SWATCHES = listOf(
    0xFFFFFFFFL,
    0xFF0F172AL,
    0xFFFDE047L,
    0xFF38BDF8L,
    0xFFFB7185L,
    0xFF34D399L,
    0xFFCBD5E1L,
    0xFFF59E0BL
)

/**
 * Dedicated Studio panel for the 30-template Professional B-Roll, Props & Motion Graphics Library.
 * Includes Smart Add (auto-picks template from keyword/price/stat/location/quote), live miniature
 * previews, favorites/recents/custom JSON presets, type-specific editing controls, and a Layers strip.
 */
@Composable
fun StudioVisualElementsPanel(
    visualElements: List<VisualElement>,
    selectedElementId: String?,
    playheadUs: Long,
    projectDurationUs: Long,
    hapticsEnabled: Boolean,
    onSelectElement: (String?) -> Unit,
    onUpdateVisualElements: (List<VisualElement>, String) -> Unit,
    modifier: Modifier = Modifier,
    presetStore: VisualElementPresetStore? = null
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val store = presetStore ?: remember(context.applicationContext) {
        VisualElementPresetStore(context.applicationContext)
    }
    val libraryState by store.state.collectAsStateWithLifecycle()

    var activeTab by rememberSaveable { mutableStateOf(VisualStudioTab.LIBRARY) }
    var activeEditSubTab by rememberSaveable { mutableStateOf(VisualEditSubTab.CONTENT) }
    var selectedFilter by rememberSaveable { mutableStateOf(VisualFilter.ALL) }
    var smartInput by rememberSaveable { mutableStateOf("") }
    var styleClipboard by remember { mutableStateOf<VisualStyleClipboard?>(null) }
    var showSavePresetDialog by rememberSaveable { mutableStateOf(false) }
    var presetNameDraft by rememberSaveable { mutableStateOf("") }

    val playheadMs = (playheadUs / 1_000L).coerceAtLeast(0L)
    val selectedElement = remember(visualElements, selectedElementId) {
        visualElements.firstOrNull { it.id == selectedElementId }
    }
    val favoriteIds = remember(libraryState.favoriteIds) { libraryState.favoriteIds.toSet() }
    val allTemplates = remember(libraryState.customTemplates) {
        VisualTemplateLibrary.builtInTemplates + libraryState.customTemplates
    }
    val filteredTemplates = remember(allTemplates, selectedFilter, favoriteIds, libraryState.recentIds, smartInput) {
        VisualTemplateLibrary.filterTemplates(
            allTemplates = allTemplates,
            filter = selectedFilter,
            favoriteIds = favoriteIds,
            recentIds = libraryState.recentIds,
            query = if (activeTab == VisualStudioTab.LIBRARY && smartInput.length <= 14) "" else smartInput
        )
    }

    // Zero-permission Android Photo Picker for product/mockup/photo frame elements
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val target = selectedElement
            if (target != null) {
                val updated = visualElements.map { if (it.id == target.id) it.copy(assetUri = uri.toString()) else it }
                onUpdateVisualElements(updated, "Updated prop image")
            } else {
                val created = VisualTemplateLibrary.smartCreateFromInput(
                    rawInput = smartInput.ifBlank { "Featured Product" },
                    startTimeMs = playheadMs,
                    existingElements = visualElements,
                    assetUri = uri.toString()
                )
                onUpdateVisualElements(visualElements + created, "Added floating product")
                onSelectElement(created.id)
                activeTab = VisualStudioTab.EDIT
            }
        }
    }

    fun updateSingle(next: VisualElement, label: String = "Updated prop") {
        onUpdateVisualElements(
            visualElements.map { if (it.id == next.id) next else it },
            label
        )
    }

    if (showSavePresetDialog && selectedElement != null) {
        StudioAlertDialog(
            title = "Save Component Preset",
            body = "Saves this prop style to your Custom tab for one-tap reuse.",
            confirmLabel = "Save",
            dismissLabel = "Cancel",
            onConfirm = {
                val name = presetNameDraft.trim().ifBlank { selectedElement.text.ifBlank { "Custom Prop" } }
                scope.launch { store.saveCustomPreset(name, selectedElement) }
                presetNameDraft = ""
                showSavePresetDialog = false
            },
            onDismiss = { showSavePresetDialog = false },
            hapticsEnabled = hapticsEnabled
        ) {
            OutlinedTextField(
                value = presetNameDraft,
                onValueChange = { presetNameDraft = it.take(24) },
                label = { Text("Preset name") },
                placeholder = { Text("e.g. Brand Glass Card") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("save_visual_preset_input")
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_visual_elements_panel"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Props & B-Roll (${visualElements.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                StudioBorderlessButton(
                    text = "Photo",
                    leadingIcon = MediaIcons.Gallery,
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "visual_props_pick_photo_btn"
                )
                if (selectedElement != null) {
                    StudioBorderlessButton(
                        text = "Save",
                        leadingIcon = EditorIcons.Layers,
                        onClick = { showSavePresetDialog = true },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "visual_props_save_preset_btn"
                    )
                }
            }
        }

        EditsUnderlineTabRow(
            items = VisualStudioTab.entries,
            selectedItem = activeTab,
            labelProvider = {
                when (it) {
                    VisualStudioTab.LAYERS -> "Layers (${visualElements.size})"
                    else -> it.label
                }
            },
            onSelect = { activeTab = it },
            hapticsEnabled = hapticsEnabled,
            testTagPrefix = "visual_studio_tab"
        )

        when (activeTab) {
            VisualStudioTab.LIBRARY -> {
                // Smart B-Roll Placement Input
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = smartInput,
                        onValueChange = { smartInput = it.take(48) },
                        label = { Text("Smart Add (e.g. +42%, $49, Tokyo, JP)") },
                        placeholder = { Text("Stat, price, location, quote, @handle…") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("visual_smart_add_input")
                    )
                    Surface(
                        onClick = {
                            KimoHaptics.performConfirm(view, hapticsEnabled)
                            val created = VisualTemplateLibrary.smartCreateFromInput(
                                rawInput = smartInput.ifBlank { "Key Point" },
                                startTimeMs = playheadMs,
                                existingElements = visualElements
                            )
                            onUpdateVisualElements(visualElements + created, "Smart added prop")
                            onSelectElement(created.id)
                            scope.launch { store.markRecent(created.templateId) }
                            smartInput = ""
                            activeTab = VisualStudioTab.EDIT
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 56.dp, minHeight = 52.dp)
                            .testTag("visual_smart_add_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                            Text(
                                text = "Add",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }

                // Category filter chips
                Text(
                    text = "${filteredTemplates.size} Templates",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VisualFilter.entries.forEach { filter ->
                        val selected = selectedFilter == filter
                        Surface(
                            onClick = {
                                KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                                selectedFilter = filter
                            },
                            shape = CircleShape,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                width = if (selected) 1.2.dp else 0.8.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("visual_filter_${filter.name.lowercase()}")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                Text(
                                    text = filter.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Live miniature template cards
                if (filteredTemplates.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = when (selectedFilter) {
                                VisualFilter.FAVORITES -> "Tap the heart on any prop card to pin it here."
                                VisualFilter.RECENT -> "Inserted props appear here for quick reuse."
                                VisualFilter.CUSTOM -> "Edit any prop and tap Save to store a custom preset."
                                else -> "No matching templates."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                            .testTag("visual_template_grid")
                    ) {
                        items(filteredTemplates, key = { it.id }) { tpl ->
                            VisualTemplateLibraryCard(
                                template = tpl,
                                isFavorite = tpl.id in favoriteIds,
                                onInsert = {
                                    KimoHaptics.performConfirm(view, hapticsEnabled)
                                    val el = VisualTemplateLibrary.instantiateTemplate(
                                        template = tpl,
                                        startTimeMs = playheadMs,
                                        textOverride = smartInput.takeIf { it.isNotBlank() },
                                        existingElements = visualElements
                                    )
                                    onUpdateVisualElements(visualElements + el, "Added ${tpl.name}")
                                    onSelectElement(el.id)
                                    scope.launch { store.markRecent(tpl.id) }
                                    activeTab = VisualStudioTab.EDIT
                                },
                                onToggleFavorite = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    scope.launch { store.toggleFavorite(tpl.id) }
                                },
                                onDeleteCustom = if (tpl.isCustom) {
                                    { scope.launch { store.deleteCustomPreset(tpl.id) } }
                                } else null,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            VisualStudioTab.EDIT -> {
                val el = selectedElement
                if (el == null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth().clickable { activeTab = VisualStudioTab.LIBRARY }.padding(14.dp)
                    ) {
                        Text(
                            text = "Select a prop on the canvas or insert one from the Library tab to edit it.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    // Quick timeline actions row: Split / Dup / Copy Style / Paste Style / Delete
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StudioBorderlessButton(
                            text = "Split",
                            leadingIcon = EditorIcons.Split,
                            onClick = {
                                val next = VisualElementAnimationEngine.splitAtTimeMs(visualElements, el.id, playheadMs)
                                if (next !== visualElements) onUpdateVisualElements(next, "Split prop")
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "visual_prop_split_btn"
                        )
                        StudioBorderlessButton(
                            text = "Duplicate",
                            leadingIcon = EditorIcons.Layers,
                            onClick = {
                                val (next, cloneId) = VisualElementAnimationEngine.duplicateElement(visualElements, el.id)
                                onUpdateVisualElements(next, "Duplicated prop")
                                if (cloneId != null) onSelectElement(cloneId)
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "visual_prop_duplicate_btn"
                        )
                        StudioBorderlessButton(
                            text = "Copy Style",
                            onClick = {
                                styleClipboard = VisualElementAnimationEngine.extractStyle(el)
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "visual_prop_copy_style_btn"
                        )
                        if (styleClipboard != null) {
                            StudioBorderlessButton(
                                text = "Paste Style",
                                selected = true,
                                onClick = {
                                    styleClipboard?.let { clip ->
                                        updateSingle(VisualElementAnimationEngine.pasteStyle(el, clip), "Pasted prop style")
                                    }
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "visual_prop_paste_style_btn"
                            )
                        }
                        StudioBorderlessButton(
                            text = "Delete",
                            leadingIcon = AppIcons.Delete,
                            onClick = {
                                onUpdateVisualElements(visualElements.filterNot { it.id == el.id }, "Deleted prop")
                                onSelectElement(null)
                                activeTab = VisualStudioTab.LIBRARY
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "visual_prop_delete_btn"
                        )
                    }

                    // Focused inner customization tabs so the Edit screen stays uncluttered
                    EditsUnderlineTabRow(
                        items = VisualEditSubTab.entries,
                        selectedItem = activeEditSubTab,
                        labelProvider = { it.label },
                        onSelect = { activeEditSubTab = it },
                        hapticsEnabled = hapticsEnabled,
                        testTagPrefix = "visual_edit_subtab"
                    )

                    when (activeEditSubTab) {
                        VisualEditSubTab.CONTENT -> {
                            OutlinedTextField(
                                value = el.text,
                                onValueChange = { updateSingle(el.copy(text = it.take(48))) },
                                label = { Text("Text / Title") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("visual_prop_text_input")
                            )

                            if (el.type == VisualElementType.CARD || el.type == VisualElementType.BADGE || el.type == VisualElementType.LABEL) {
                                OutlinedTextField(
                                    value = el.subtext,
                                    onValueChange = { updateSingle(el.copy(subtext = it.take(64))) },
                                    label = { Text("Subtitle / Coordinates") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            if (el.type == VisualElementType.COUNTER || el.type == VisualElementType.CHART) {
                                StudioSlider(
                                    label = if (el.templateId == "20_progress_ring") "Progress" else "Target Value",
                                    valueText = "${el.counterPrefix}${el.counterTarget.roundToInt()}${el.counterSuffix}",
                                    value = el.counterTarget.coerceIn(0f, if (el.templateId == "20_progress_ring") 100f else 1000f),
                                    onValueChange = { updateSingle(el.copy(counterTarget = it)) },
                                    valueRange = 0f..(if (el.templateId == "20_progress_ring") 100f else 1000f),
                                    compact = true,
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "visual_prop_counter_slider"
                                )
                            }

                            if (el.type == VisualElementType.ARROW) {
                                StudioSlider(
                                    label = "Arrow Angle",
                                    valueText = "${el.pointerAngleDeg.roundToInt()}°",
                                    value = el.pointerAngleDeg.coerceIn(0f, 360f),
                                    onValueChange = { updateSingle(el.copy(pointerAngleDeg = it)) },
                                    valueRange = 0f..360f,
                                    compact = true,
                                    hapticsEnabled = hapticsEnabled
                                )
                            }

                            if (el.type == VisualElementType.PARTICLE) {
                                StudioSlider(
                                    label = "Particle Density",
                                    valueText = "${(el.density * 100f).roundToInt()}%",
                                    value = el.density.coerceIn(0.1f, 1f),
                                    onValueChange = { updateSingle(el.copy(density = it)) },
                                    valueRange = 0.1f..1f,
                                    compact = true,
                                    hapticsEnabled = hapticsEnabled
                                )
                            }

                            if (el.type == VisualElementType.PRODUCT || el.type == VisualElementType.MOCKUP || el.type == VisualElementType.IMAGE) {
                                StudioBorderlessButton(
                                    text = if (el.assetUri.isNullOrBlank()) "Choose Image" else "Replace Image",
                                    leadingIcon = MediaIcons.Gallery,
                                    selected = true,
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "visual_prop_choose_image_btn"
                                )
                            }
                        }

                        VisualEditSubTab.LAYOUT -> {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ElementLayer.entries.forEach { layer ->
                                    StudioBorderlessButton(
                                        text = layer.label,
                                        selected = el.layer == layer,
                                        onClick = { updateSingle(el.copy(layer = layer), "Changed layer") },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "visual_layer_${layer.name.lowercase()}"
                                    )
                                }
                            }
                            StudioSlider(
                                label = "Width",
                                valueText = "${(el.width * 100f).roundToInt()}%",
                                value = el.width.coerceIn(0.12f, 1f),
                                onValueChange = { updateSingle(el.copy(width = it)) },
                                valueRange = 0.12f..1f,
                                compact = true,
                                hapticsEnabled = hapticsEnabled
                            )
                            StudioSlider(
                                label = "Height",
                                valueText = "${(el.height * 100f).roundToInt()}%",
                                value = el.height.coerceIn(0.05f, 1f),
                                onValueChange = { updateSingle(el.copy(height = it)) },
                                valueRange = 0.05f..1f,
                                compact = true,
                                hapticsEnabled = hapticsEnabled
                            )
                            StudioSlider(
                                label = "Scale",
                                valueText = "${(el.scale * 100f).roundToInt()}%",
                                value = el.scale.coerceIn(0.35f, 2.5f),
                                onValueChange = { updateSingle(el.copy(scale = it)) },
                                valueRange = 0.35f..2.5f,
                                compact = true,
                                hapticsEnabled = hapticsEnabled
                            )
                            StudioSlider(
                                label = "Opacity",
                                valueText = "${(el.opacity * 100f).roundToInt()}%",
                                value = el.opacity.coerceIn(0.1f, 1f),
                                onValueChange = { updateSingle(el.copy(opacity = it)) },
                                valueRange = 0.1f..1f,
                                compact = true,
                                hapticsEnabled = hapticsEnabled
                            )
                            StudioSlider(
                                label = "Corner Radius",
                                valueText = "${el.cornerRadius.roundToInt()}dp",
                                value = el.cornerRadius.coerceIn(0f, 48f),
                                onValueChange = { updateSingle(el.copy(cornerRadius = it)) },
                                valueRange = 0f..48f,
                                compact = true,
                                hapticsEnabled = hapticsEnabled
                            )
                            StudioSlider(
                                label = "Rotation",
                                valueText = "${el.rotation.roundToInt()}°",
                                value = el.rotation.coerceIn(-45f, 45f),
                                onValueChange = { updateSingle(el.copy(rotation = it)) },
                                valueRange = -45f..45f,
                                compact = true,
                                hapticsEnabled = hapticsEnabled
                            )
                        }

                        VisualEditSubTab.COLOR -> {
                            KimoColorPaletteRow(
                                selectedHex = el.backgroundColor,
                                onSelectHex = { updateSingle(el.copy(backgroundColor = it)) },
                                label = "Fill",
                                swatches = PROP_BG_SWATCHES,
                                hapticsEnabled = hapticsEnabled,
                                testTagPrefix = "visual_bg_color"
                            )
                            KimoColorPaletteRow(
                                selectedHex = el.accentColor,
                                onSelectHex = { updateSingle(el.copy(accentColor = it)) },
                                label = "Accent",
                                swatches = PROP_ACCENT_SWATCHES,
                                hapticsEnabled = hapticsEnabled,
                                testTagPrefix = "visual_accent_color"
                            )
                            KimoColorPaletteRow(
                                selectedHex = el.foregroundColor,
                                onSelectHex = { updateSingle(el.copy(foregroundColor = it)) },
                                label = "Text",
                                swatches = PROP_FG_SWATCHES,
                                hapticsEnabled = hapticsEnabled,
                                testTagPrefix = "visual_fg_color"
                            )
                        }

                        VisualEditSubTab.MOTION -> {
                            Text(
                                text = "Enter Animation",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                VisualAnimationPreset.entries.forEach { preset ->
                                    StudioBorderlessButton(
                                        text = preset.label,
                                        selected = el.animationIn == preset.id,
                                        onClick = { updateSingle(el.copy(animationIn = preset.id)) },
                                        hapticsEnabled = hapticsEnabled
                                    )
                                }
                            }
                            Text(
                                text = "Exit Animation",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                VisualOutAnimationPreset.entries.forEach { preset ->
                                    StudioBorderlessButton(
                                        text = preset.label,
                                        selected = el.animationOut == preset.id,
                                        onClick = { updateSingle(el.copy(animationOut = preset.id)) },
                                        hapticsEnabled = hapticsEnabled
                                    )
                                }
                            }
                            val maxSec = (projectDurationUs.coerceAtLeast(4_000_000L) / 1_000_000f).coerceIn(4f, 120f)
                            val startSec = (el.startTimeMs / 1000f).coerceIn(0f, maxSec)
                            val durSec = (el.durationMs / 1000f).coerceIn(0.3f, maxSec)
                            StudioSlider(
                                label = "Start Time",
                                valueText = String.format(Locale.US, "%.1fs", startSec),
                                value = startSec,
                                onValueChange = { updateSingle(el.copy(startTimeMs = (it * 1000f).toLong())) },
                                valueRange = 0f..maxSec,
                                compact = true,
                                hapticsEnabled = hapticsEnabled
                            )
                            StudioSlider(
                                label = "Duration",
                                valueText = String.format(Locale.US, "%.1fs", durSec),
                                value = durSec,
                                onValueChange = { updateSingle(el.copy(durationMs = (it * 1000f).toLong().coerceAtLeast(300L))) },
                                valueRange = 0.3f..maxSec,
                                compact = true,
                                hapticsEnabled = hapticsEnabled
                            )
                            StudioSettingSwitchRow(
                                title = "Pin to Tracked Subject",
                                checked = el.pinnedToSubject,
                                onCheckedChange = { updateSingle(el.copy(pinnedToSubject = it)) },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "visual_prop_pin_subject_switch"
                            )
                        }
                    }
                }
            }

            VisualStudioTab.LAYERS -> {
                if (visualElements.isEmpty()) {
                    Text(
                        text = "No props added yet. Open the Library tab to insert cards, tags, charts, or overlays.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val ordered = remember(visualElements) {
                        visualElements.sortedByDescending { it.zIndex }
                    }
                    ordered.forEach { el ->
                        val isSel = el.id == selectedElementId
                        val startSec = el.startTimeMs / 1000f
                        val endSec = (el.startTimeMs + el.durationMs) / 1000f
                        Surface(
                            onClick = {
                                onSelectElement(el.id)
                                activeTab = VisualStudioTab.EDIT
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSel) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                width = if (isSel) 1.4.dp else 0.8.dp,
                                color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("visual_layer_row_${el.id}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = el.text.ifBlank { el.type.label },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${el.layer.label} · ${String.format(Locale.US, "%.1fs–%.1fs", startSec, endSec)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        onUpdateVisualElements(
                                            VisualElementAnimationEngine.moveZOrder(visualElements, el.id, bringForward = true),
                                            "Moved prop forward"
                                        )
                                    }
                                ) {
                                    Icon(
                                        imageVector = AppIcons.ArrowUp,
                                        contentDescription = "Bring forward",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        updateSingle(el.copy(visible = !el.visible), "Toggled prop visibility")
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (el.visible) EditorIcons.Visible else EditorIcons.VisibleOutline,
                                        contentDescription = if (el.visible) "Hide prop" else "Show prop",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        onUpdateVisualElements(visualElements.filterNot { it.id == el.id }, "Deleted prop")
                                        if (selectedElementId == el.id) onSelectElement(null)
                                    }
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Delete,
                                        contentDescription = "Delete prop",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VisualTemplateLibraryCard(
    template: VisualTemplate,
    isFavorite: Boolean,
    onInsert: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDeleteCustom: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onInsert,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier.testTag("visual_template_card_${template.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .clip(RoundedCornerShape(topStart = 11.dp, topEnd = 11.dp))
            ) {
                VisualTemplateThumbnailPreview(
                    template = template,
                    modifier = Modifier.fillMaxSize()
                )
                if (template.badge.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.Black.copy(alpha = 0.58f),
                        modifier = Modifier.align(Alignment.TopStart).padding(5.dp)
                    ) {
                        Text(
                            text = template.badge,
                            color = Color.White,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.align(Alignment.TopEnd).testTag("visual_template_fav_${template.id}")
                ) {
                    Icon(
                        imageVector = if (isFavorite) AppIcons.HeartFilled else AppIcons.Heart,
                        contentDescription = if (isFavorite) "Remove favorite" else "Favorite prop",
                        tint = if (isFavorite) Color(0xFFFB7185) else Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 6.dp)
            ) {
                Text(
                    text = template.name,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (onDeleteCustom != null) {
                    IconButton(onClick = onDeleteCustom) {
                        Icon(
                            imageVector = AppIcons.Delete,
                            contentDescription = "Delete custom preset",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}
