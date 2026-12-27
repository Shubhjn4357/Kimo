package com.kimo.features.studio

import androidx.compose.foundation.BorderStroke
import com.kimo.design.components.LocalStudioBorderless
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
import com.kimo.core.depth.DepthTextFilter
import com.kimo.core.depth.DepthTextTemplate
import com.kimo.core.depth.DepthTextTemplateEngine
import com.kimo.core.model.DepthPlacement
import com.kimo.core.model.DepthRevealAnimation
import com.kimo.core.model.DepthTypographySpec
import com.kimo.core.model.MaskMode
import com.kimo.core.storage.DepthTextTemplateStore
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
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

private enum class DepthEditorMode(val label: String) {
    TEMPLATES("Templates"),
    LAYERS("Layers"),
    TEXT("Text"),
    MASK_3D("Mask & 3D"),
    STYLE("Style"),
    MOTION("Motion")
}

private val DEPTH_PRIMARY_SWATCHES = listOf(
    0xFFFFFFFFL,
    0xFFFDE047L,
    0xFF38BDF8L,
    0xFFFB7185L,
    0xFF34D399L,
    0xFFA78BFAL,
    0xFFFF8A65L,
    0xFF111827L
)

private val DEPTH_ACCENT_SWATCHES = listOf(
    0xFF60A5FAL,
    0xFFEC4899L,
    0xFFF59E0BL,
    0xFF22D3EEL,
    0xFFA855F7L,
    0xFF4ADE80L,
    0xFFFF5252L,
    0xFFFFFFFFL
)

private val DEPTH_EXTRUSION_SWATCHES = listOf(
    0xFF1F2937L,
    0xFF431407L,
    0xFF0C4A6EL,
    0xFF312E81L,
    0xFF4C0519L,
    0xFF451A03L,
    0xFF000000L,
    0xFF334155L
)

/**
 * Dedicated 25-style Professional Depth Typography Studio.
 * All templates render genuine miniature previews via the shared Compose rendering modules.
 * Favorites, recents, and user-saved custom templates persist locally as JSON.
 */
@Composable
fun StudioDepthTypographyPanel(
    depthTypography: DepthTypographySpec,
    projectDurationUs: Long,
    hapticsEnabled: Boolean,
    onUpdateDepthTypography: (DepthTypographySpec) -> Unit,
    onAiStyleDepthTypography: () -> Unit,
    onSaveAsCustomTemplate: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    templateStore: DepthTextTemplateStore? = null,
    depthTypographyItems: List<DepthTypographySpec> = emptyList(),
    selectedDepthTextId: String? = null,
    playheadUs: Long = 0L,
    onSelectDepthText: ((String) -> Unit)? = null,
    onAddDepthTypography: ((DepthTypographySpec) -> Unit)? = null,
    onRemoveDepthTypography: ((String) -> Unit)? = null
) {
    val view = LocalView.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = templateStore ?: remember(context.applicationContext) {
        DepthTextTemplateStore(context.applicationContext)
    }
    val libraryState by store.state.collectAsStateWithLifecycle()

    var editorMode by rememberSaveable { mutableStateOf(DepthEditorMode.TEMPLATES) }
    var selectedFilter by rememberSaveable { mutableStateOf(DepthTextFilter.ALL) }
    var showSaveTemplateDialog by rememberSaveable { mutableStateOf(false) }
    var templateNameDraft by rememberSaveable { mutableStateOf("") }

    val favoriteIds = remember(libraryState.favoriteIds) { libraryState.favoriteIds.toSet() }
    val allTemplates = remember(libraryState.customTemplates) {
        DepthTextTemplateEngine.builtInTemplates + libraryState.customTemplates
    }
    val filteredTemplates = remember(allTemplates, selectedFilter, favoriteIds, libraryState.recentIds) {
        DepthTextTemplateEngine.filterTemplates(
            allTemplates = allTemplates,
            filter = selectedFilter,
            favoriteIds = favoriteIds,
            recentIds = libraryState.recentIds
        )
    }
    val activeTemplate = remember(depthTypography.templateId, allTemplates) {
        allTemplates.firstOrNull { it.id == depthTypography.templateId }
    }

    if (showSaveTemplateDialog) {
        StudioAlertDialog(
            title = "Save Depth Template",
            body = "Saves this style to your Custom tab in Depth Text" +
                if (onSaveAsCustomTemplate != null) " and your Templates deck." else ".",
            confirmLabel = "Save",
            dismissLabel = "Cancel",
            onConfirm = {
                val cleanName = templateNameDraft.trim().ifBlank {
                    depthTypography.headline.takeIf { it.isNotBlank() } ?: "My Depth Look"
                }
                scope.launch {
                    val saved = store.saveCustomTemplate(cleanName, depthTypography)
                    onUpdateDepthTypography(depthTypography.copy(templateId = saved.id))
                }
                onSaveAsCustomTemplate?.invoke(cleanName)
                templateNameDraft = ""
                showSaveTemplateDialog = false
            },
            onDismiss = { showSaveTemplateDialog = false },
            hapticsEnabled = hapticsEnabled
        ) {
            OutlinedTextField(
                value = templateNameDraft,
                onValueChange = { templateNameDraft = it.take(24) },
                label = { Text("Template name") },
                placeholder = { Text("e.g. Chrome Hero Title") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save_custom_template_name_input")
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_depth_typography_panel"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header: Enable switch + AI Style + Save
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StudioSettingSwitchRow(
                title = "Depth Text",
                leadingIcon = EditorIcons.Layers,
                checked = depthTypography.enabled,
                onCheckedChange = { enabled ->
                    onUpdateDepthTypography(
                        depthTypography.copy(
                            enabled = enabled,
                            headline = depthTypography.headline.ifBlank { "MAKE IT COUNT" }
                        )
                    )
                },
                hapticsEnabled = hapticsEnabled,
                modifier = Modifier.weight(1f),
                testTag = "depth_text_enable_switch"
            )
            Spacer(modifier = Modifier.width(6.dp))
            if (onAddDepthTypography != null) {
                StudioBorderlessButton(
                    text = "+ New",
                    leadingIcon = AppIcons.Add,
                    onClick = {
                        KimoHaptics.performConfirm(view, hapticsEnabled)
                        val startUs = playheadUs.coerceAtLeast(0L)
                        val maxEnd = projectDurationUs.coerceAtLeast(startUs + 3_000_000L)
                        val endUs = (startUs + 3_500_000L).coerceAtMost(maxEnd)
                        val starter = activeTemplate ?: DepthTextTemplateEngine.builtInTemplates.first()
                        val newSpec = DepthTextTemplateEngine.applyTemplate(
                            DepthTypographySpec(
                                id = "depth_${System.currentTimeMillis()}_${depthTypographyItems.size + 1}",
                                enabled = true,
                                headline = "TITLE ${depthTypographyItems.size + 1}",
                                startUs = startUs,
                                endUs = endUs
                            ),
                            starter
                        )
                        onAddDepthTypography(newSpec)
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_add_layer_button"
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            StudioBorderlessButton(
                text = "AI",
                leadingIcon = AppIcons.Sparkle,
                selected = true,
                onClick = {
                    KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                    onAiStyleDepthTypography()
                },
                hapticsEnabled = hapticsEnabled,
                testTag = "depth_text_ai_style_button"
            )
            Spacer(modifier = Modifier.width(4.dp))
            StudioBorderlessButton(
                text = "Save",
                leadingIcon = EditorIcons.Layers,
                onClick = {
                    KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                    showSaveTemplateDialog = true
                },
                hapticsEnabled = hapticsEnabled,
                testTag = "depth_text_save_template_button"
            )
        }

        if (!depthTypography.enabled) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = if (!LocalStudioBorderless.current) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)) else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        KimoHaptics.performConfirm(view, hapticsEnabled)
                        val starter = DepthTextTemplateEngine.builtInTemplates.first()
                        onUpdateDepthTypography(
                            DepthTextTemplateEngine.applyTemplate(
                                depthTypography.copy(headline = depthTypography.headline.ifBlank { "MAKE IT COUNT" }),
                                starter
                            )
                        )
                    }
                    .padding(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                    ) {
                        Icon(
                            imageVector = EditorIcons.Layers,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "25 Pro Depth Text Styles",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Tap to explore Subject Mask, 3D Extrusion, Neon, Perspective, Motion & Glitch titles.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            return
        }

        val layerCount = depthTypographyItems.ifEmpty {
            if (depthTypography.enabled) listOf(depthTypography) else emptyList()
        }.size
        val depthIconTabs = remember(layerCount) {
            listOf(
                EditsIconTabItem(DepthEditorMode.TEMPLATES, "Templates", "depth_editor_mode_0", icon = EditorIcons.Layers),
                EditsIconTabItem(DepthEditorMode.LAYERS, if (layerCount > 1) "Layers ($layerCount)" else "Layers", "depth_editor_mode_layers", icon = AppIcons.Copy),
                EditsIconTabItem(DepthEditorMode.TEXT, "Text", "depth_editor_mode_1", textGlyph = "Aa"),
                EditsIconTabItem(DepthEditorMode.MASK_3D, "3D", "depth_editor_mode_2", icon = EditorIcons.Tune),
                EditsIconTabItem(DepthEditorMode.STYLE, "Style", "depth_editor_mode_3", isColorWheel = true),
                EditsIconTabItem(DepthEditorMode.MOTION, "Motion", "depth_editor_mode_4", icon = EditorIcons.Motion)
            )
        }
        EditsIconTabBar(
            items = depthIconTabs,
            selectedItem = editorMode,
            onSelect = { editorMode = it },
            hapticsEnabled = hapticsEnabled
        )

        when (editorMode) {
            DepthEditorMode.LAYERS -> {
                val itemsList = depthTypographyItems.ifEmpty { listOf(depthTypography) }
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("depth_layers_tab")
                ) {
                    if (onAddDepthTypography != null) {
                        StudioBorderlessButton(
                            text = "Add Depth Text at Playhead",
                            leadingIcon = AppIcons.Add,
                            selected = true,
                            onClick = {
                                KimoHaptics.performConfirm(view, hapticsEnabled)
                                val startUs = playheadUs.coerceAtLeast(0L)
                                val maxEnd = projectDurationUs.coerceAtLeast(startUs + 3_000_000L)
                                val endUs = (startUs + 3_500_000L).coerceAtMost(maxEnd)
                                val starter = activeTemplate ?: DepthTextTemplateEngine.builtInTemplates.first()
                                onAddDepthTypography(
                                    DepthTextTemplateEngine.applyTemplate(
                                        DepthTypographySpec(
                                            id = "depth_${System.currentTimeMillis()}_${itemsList.size + 1}",
                                            enabled = true,
                                            headline = "TITLE ${itemsList.size + 1}",
                                            startUs = startUs,
                                            endUs = endUs
                                        ),
                                        starter
                                    )
                                )
                            },
                            hapticsEnabled = hapticsEnabled,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "depth_layers_add_btn"
                        )
                    }
                    itemsList.forEachIndexed { idx, item ->
                        val isCurrent = item.id == (selectedDepthTextId ?: depthTypography.id)
                        val startSec = item.startUs / 1_000_000f
                        val endSec = item.endUs / 1_000_000f
                        Surface(
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onSelectDepthText?.invoke(item.id)
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isCurrent) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("depth_layer_row_${item.id}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color(item.accentColorHex))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.headline.ifBlank { "Depth Title ${idx + 1}" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = String.format(Locale.US, "%.1fs – %.1fs", startSec, endSec),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (onAddDepthTypography != null) {
                                    IconButton(
                                        onClick = {
                                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                                            onAddDepthTypography(
                                                item.copy(
                                                    id = "depth_${System.currentTimeMillis()}_${itemsList.size + 1}",
                                                    startUs = (item.endUs + 100_000L).coerceAtMost((projectDurationUs - 1_000_000L).coerceAtLeast(0L)),
                                                    endUs = (item.endUs + 100_000L + (item.endUs - item.startUs).coerceAtLeast(1_500_000L))
                                                        .coerceAtMost(projectDurationUs.coerceAtLeast(item.endUs + 1_600_000L))
                                                )
                                            )
                                        },
                                        modifier = Modifier.testTag("depth_layer_duplicate_${item.id}")
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Copy,
                                            contentDescription = "Duplicate depth text layer",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                if (onRemoveDepthTypography != null) {
                                    IconButton(
                                        onClick = {
                                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                                            onRemoveDepthTypography(item.id)
                                        },
                                        modifier = Modifier.testTag("depth_layer_delete_${item.id}")
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Delete,
                                            contentDescription = "Delete depth text layer",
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

            DepthEditorMode.TEMPLATES -> {

                EditsUnderlineTabRow(
                    items = DepthTextFilter.entries,
                    selectedItem = selectedFilter,
                    labelProvider = { filter ->
                        val countSuffix = when (filter) {
                            DepthTextFilter.FAVORITES -> if (favoriteIds.isNotEmpty()) " (${favoriteIds.size})" else ""
                            DepthTextFilter.CUSTOM -> if (libraryState.customTemplates.isNotEmpty()) " (${libraryState.customTemplates.size})" else ""
                            else -> ""
                        }
                        "${filter.label}$countSuffix"
                    },
                    onSelect = { selectedFilter = it },
                    darkChrome = true,
                    hapticsEnabled = hapticsEnabled,
                    testTagPrefix = "depth_filter_tab"
                )

                if (filteredTemplates.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Text(
                            text = when (selectedFilter) {
                                DepthTextFilter.FAVORITES -> "Tap the heart on any style card to pin favorites here."
                                DepthTextFilter.RECENT -> "Templates you apply will show up here for quick access."
                                DepthTextFilter.CUSTOM -> "Tap Save above to store your own custom depth style."
                                else -> "No templates match this category."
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
                            .testTag("depth_template_grid")
                    ) {
                        items(filteredTemplates, key = { it.id }) { template ->
                            DepthTemplateCard(
                                template = template,
                                isSelected = depthTypography.templateId == template.id,
                                isFavorite = template.id in favoriteIds,
                                onApply = {
                                    KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                                    onUpdateDepthTypography(DepthTextTemplateEngine.applyTemplate(depthTypography, template))
                                    scope.launch { store.markRecent(template.id) }
                                },
                                onToggleFavorite = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    scope.launch { store.toggleFavorite(template.id) }
                                },
                                onDeleteCustom = if (template.isCustom) {
                                    { scope.launch { store.deleteCustomTemplate(template.id) } }
                                } else {
                                    null
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            DepthEditorMode.TEXT -> {
                OutlinedTextField(
                    value = depthTypography.headline,
                    onValueChange = { next ->
                        onUpdateDepthTypography(depthTypography.copy(headline = next.take(36)))
                    },
                    label = { Text("Headline") },
                    placeholder = { Text("MAKE IT COUNT") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("depth_text_headline_input")
                )
                OutlinedTextField(
                    value = depthTypography.kicker,
                    onValueChange = { next ->
                        onUpdateDepthTypography(depthTypography.copy(kicker = next.take(32)))
                    },
                    label = { Text("Kicker / Front Subhead") },
                    placeholder = { Text("CHAPTER 01") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("depth_text_kicker_input")
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlacementChoicePill(
                        label = "Behind Subject",
                        selected = depthTypography.placement == DepthPlacement.BEHIND_SUBJECT && depthTypography.cutoutOcclusionEnabled,
                        icon = EditorIcons.Cutout,
                        onClick = {
                            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                            onUpdateDepthTypography(
                                depthTypography.copy(
                                    placement = DepthPlacement.BEHIND_SUBJECT,
                                    cutoutOcclusionEnabled = true,
                                    maskMode = if (depthTypography.maskMode == MaskMode.NONE) MaskMode.SUBJECT else depthTypography.maskMode
                                )
                            )
                        },
                        testTag = "depth_place_behind_btn"
                    )
                    PlacementChoicePill(
                        label = "In Front",
                        selected = depthTypography.placement == DepthPlacement.IN_FRONT || !depthTypography.cutoutOcclusionEnabled,
                        icon = EditorIcons.Text,
                        onClick = {
                            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                            onUpdateDepthTypography(
                                depthTypography.copy(
                                    placement = DepthPlacement.IN_FRONT,
                                    cutoutOcclusionEnabled = false
                                )
                            )
                        },
                        testTag = "depth_place_front_btn"
                    )
                    PlacementChoicePill(
                        label = "Sandwich",
                        selected = depthTypography.placement == DepthPlacement.SPLIT_SANDWICH && depthTypography.cutoutOcclusionEnabled,
                        icon = EditorIcons.Layers,
                        onClick = {
                            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                            onUpdateDepthTypography(
                                depthTypography.copy(
                                    placement = DepthPlacement.SPLIT_SANDWICH,
                                    cutoutOcclusionEnabled = true,
                                    maskMode = MaskMode.SUBJECT,
                                    kicker = depthTypography.kicker.ifBlank { "CHAPTER 01" }
                                )
                            )
                        },
                        testTag = "depth_place_sandwich_btn"
                    )
                    PlacementChoicePill(
                        label = "Backdrop",
                        selected = depthTypography.placement == DepthPlacement.BACKGROUND && depthTypography.cutoutOcclusionEnabled,
                        icon = EditorIcons.AspectRatio,
                        onClick = {
                            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                            onUpdateDepthTypography(
                                depthTypography.copy(
                                    placement = DepthPlacement.BACKGROUND,
                                    cutoutOcclusionEnabled = true,
                                    maskMode = MaskMode.SUBJECT
                                )
                            )
                        },
                        testTag = "depth_place_backdrop_btn"
                    )
                }

                val fontChoices = remember {
                    listOf(
                        "anton" to "Anton",
                        "oswald" to "Oswald",
                        "syne" to "Syne",
                        "playfair_display" to "Playfair",
                        "bebas_neue" to "Bebas",
                        "instrument_serif" to "Serif",
                        "space_grotesk" to "Grotesk"
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StudioBorderlessButton(
                        text = "CAPS",
                        selected = depthTypography.uppercase,
                        onClick = { onUpdateDepthTypography(depthTypography.copy(uppercase = !depthTypography.uppercase)) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "depth_text_caps_toggle"
                    )
                    fontChoices.forEach { (id, label) ->
                        StudioBorderlessButton(
                            text = label,
                            selected = depthTypography.fontId.equals(id, ignoreCase = true),
                            onClick = { onUpdateDepthTypography(depthTypography.copy(fontId = id)) },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "depth_text_font_$id"
                        )
                    }
                }

                StudioSlider(
                    label = "Size",
                    valueText = "${(depthTypography.scaleFactor * 100f).roundToInt()}%",
                    value = depthTypography.scaleFactor.coerceIn(0.55f, 1.85f),
                    onValueChange = { onUpdateDepthTypography(depthTypography.copy(scaleFactor = it)) },
                    valueRange = 0.55f..1.85f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_scale_slider"
                )
                StudioSlider(
                    label = "Height",
                    valueText = "${(depthTypography.verticalBias * 100f).roundToInt()}%",
                    value = depthTypography.verticalBias.coerceIn(0.10f, 0.84f),
                    onValueChange = { onUpdateDepthTypography(depthTypography.copy(verticalBias = it)) },
                    valueRange = 0.10f..0.84f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_vertical_slider"
                )
                StudioSlider(
                    label = "Letter Spacing",
                    valueText = String.format(Locale.US, "%.2fem", depthTypography.letterSpacingEm),
                    value = depthTypography.letterSpacingEm.coerceIn(-0.02f, 0.25f),
                    onValueChange = { onUpdateDepthTypography(depthTypography.copy(letterSpacingEm = it)) },
                    valueRange = -0.02f..0.25f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_spacing_slider"
                )
            }

            DepthEditorMode.MASK_3D -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MaskMode.entries.forEach { mode ->
                        StudioBorderlessButton(
                            text = mode.label,
                            selected = depthTypography.maskMode == mode,
                            onClick = {
                                onUpdateDepthTypography(
                                    depthTypography.copy(
                                        maskMode = mode,
                                        cutoutOcclusionEnabled = mode != MaskMode.NONE
                                    )
                                )
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "depth_mask_mode_${mode.name.lowercase()}"
                        )
                    }
                    StudioBorderlessButton(
                        text = "Reset Pos",
                        leadingIcon = AppIcons.Reset,
                        onClick = {
                            onUpdateDepthTypography(
                                depthTypography.copy(
                                    horizontalBias = 0.5f,
                                    verticalBias = 0.28f,
                                    scaleFactor = 1.0f,
                                    rotationDegrees = 0f,
                                    perspectiveX = 0f,
                                    perspectiveY = 0f,
                                    perspectiveZ = 0f
                                )
                            )
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "depth_text_reset_pos"
                    )
                    StudioBorderlessButton(
                        text = "Reset Mask",
                        leadingIcon = AppIcons.Reset,
                        onClick = {
                            onUpdateDepthTypography(
                                depthTypography.copy(
                                    confidenceThreshold = 0.52f,
                                    edgeFeather = 0.18f
                                )
                            )
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "depth_mask_reset_button"
                    )
                }

                if (depthTypography.cutoutOcclusionEnabled) {
                    StudioSlider(
                        label = "Edge Softness",
                        valueText = "${(depthTypography.edgeFeather * 100f).roundToInt()}%",
                        value = depthTypography.edgeFeather.coerceIn(0.02f, 0.45f),
                        onValueChange = { onUpdateDepthTypography(depthTypography.copy(edgeFeather = it)) },
                        valueRange = 0.02f..0.45f,
                        compact = true,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "depth_mask_feather_slider"
                    )
                    StudioSlider(
                        label = "Mask Precision",
                        valueText = "${(depthTypography.confidenceThreshold * 100f).roundToInt()}%",
                        value = depthTypography.confidenceThreshold.coerceIn(0.20f, 0.85f),
                        onValueChange = { onUpdateDepthTypography(depthTypography.copy(confidenceThreshold = it)) },
                        valueRange = 0.20f..0.85f,
                        compact = true,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "depth_mask_threshold_slider"
                    )
                }
                StudioSlider(
                    label = "3D Extrusion",
                    valueText = "${(depthTypography.extrusionDepth * 100f).roundToInt()}%",
                    value = depthTypography.extrusionDepth.coerceIn(0f, 1f),
                    onValueChange = { onUpdateDepthTypography(depthTypography.copy(extrusionDepth = it)) },
                    valueRange = 0f..1f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_extrusion_slider"
                )
                StudioSlider(
                    label = "Bevel / Rim",
                    valueText = "${(depthTypography.bevelSize * 100f).roundToInt()}%",
                    value = depthTypography.bevelSize.coerceIn(0f, 1f),
                    onValueChange = { onUpdateDepthTypography(depthTypography.copy(bevelSize = it)) },
                    valueRange = 0f..1f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_bevel_slider"
                )
                StudioSlider(
                    label = "Perspective X",
                    valueText = "${depthTypography.perspectiveX.roundToInt()}°",
                    value = depthTypography.perspectiveX.coerceIn(-45f, 45f),
                    onValueChange = { onUpdateDepthTypography(depthTypography.copy(perspectiveX = it)) },
                    valueRange = -45f..45f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_persp_x_slider"
                )
                StudioSlider(
                    label = "Perspective Y",
                    valueText = "${depthTypography.perspectiveY.roundToInt()}°",
                    value = depthTypography.perspectiveY.coerceIn(-45f, 45f),
                    onValueChange = { onUpdateDepthTypography(depthTypography.copy(perspectiveY = it)) },
                    valueRange = -45f..45f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_persp_y_slider"
                )
                StudioSlider(
                    label = "Parallax",
                    valueText = "${(depthTypography.parallaxStrength * 100f).roundToInt()}%",
                    value = depthTypography.parallaxStrength.coerceIn(0f, 1f),
                    onValueChange = { onUpdateDepthTypography(depthTypography.copy(parallaxStrength = it)) },
                    valueRange = 0f..1f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_parallax_slider"
                )
                StudioSlider(
                    label = "Rotation",
                    valueText = "${depthTypography.rotationDegrees.roundToInt()}°",
                    value = depthTypography.rotationDegrees.coerceIn(-35f, 35f),
                    onValueChange = { onUpdateDepthTypography(depthTypography.copy(rotationDegrees = it)) },
                    valueRange = -35f..35f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_rotation_slider"
                )
            }

            DepthEditorMode.STYLE -> {
                val gradientChoices = remember {
                    listOf(
                        "editorial" to "Editorial",
                        "sunset" to "Sunset",
                        "cyber" to "Cyber",
                        "cyberpunk" to "Punk",
                        "chrome" to "Chrome",
                        "glass" to "Glass",
                        "gold" to "Gold",
                        "holographic" to "Holo",
                        "solid" to "Solid"
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    gradientChoices.forEach { (id, label) ->
                        StudioBorderlessButton(
                            text = label,
                            selected = depthTypography.gradientStyleId.equals(id, ignoreCase = true),
                            onClick = { onUpdateDepthTypography(depthTypography.copy(gradientStyleId = id)) },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "depth_text_gradient_$id"
                        )
                    }
                }
                KimoColorPaletteRow(
                    selectedHex = depthTypography.primaryColorHex,
                    onSelectHex = { hex -> onUpdateDepthTypography(depthTypography.copy(primaryColorHex = hex)) },
                    label = "Primary",
                    swatches = DEPTH_PRIMARY_SWATCHES,
                    hapticsEnabled = hapticsEnabled,
                    testTagPrefix = "depth_text_primary_color"
                )
                KimoColorPaletteRow(
                    selectedHex = depthTypography.accentColorHex,
                    onSelectHex = { hex -> onUpdateDepthTypography(depthTypography.copy(accentColorHex = hex)) },
                    label = "Accent",
                    swatches = DEPTH_ACCENT_SWATCHES,
                    hapticsEnabled = hapticsEnabled,
                    testTagPrefix = "depth_text_accent_color"
                )
                KimoColorPaletteRow(
                    selectedHex = depthTypography.extrusionColorHex,
                    onSelectHex = { hex -> onUpdateDepthTypography(depthTypography.copy(extrusionColorHex = hex)) },
                    label = "3D Side",
                    swatches = DEPTH_EXTRUSION_SWATCHES,
                    hapticsEnabled = hapticsEnabled,
                    testTagPrefix = "depth_text_extrusion_color"
                )
                StudioSettingSwitchRow(
                    title = "Luminous Glow",
                    checked = depthTypography.glowEnabled,
                    onCheckedChange = { onUpdateDepthTypography(depthTypography.copy(glowEnabled = it)) },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_glow_switch"
                )
                if (depthTypography.glowEnabled) {
                    StudioSlider(
                        label = "Glow Intensity",
                        valueText = "${(depthTypography.glowIntensity * 100f).roundToInt()}%",
                        value = depthTypography.glowIntensity.coerceIn(0.1f, 1f),
                        onValueChange = { onUpdateDepthTypography(depthTypography.copy(glowIntensity = it)) },
                        valueRange = 0.1f..1f,
                        compact = true,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "depth_text_glow_slider"
                    )
                }
                StudioSlider(
                    label = "Depth Blur",
                    valueText = "${(depthTypography.blurRadius * 100f).roundToInt()}%",
                    value = depthTypography.blurRadius.coerceIn(0f, 1f),
                    onValueChange = { onUpdateDepthTypography(depthTypography.copy(blurRadius = it)) },
                    valueRange = 0f..1f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_blur_slider"
                )
                StudioSlider(
                    label = "Shadow",
                    valueText = "${(depthTypography.shadowOpacity * 100f).roundToInt()}%",
                    value = depthTypography.shadowOpacity.coerceIn(0f, 1f),
                    onValueChange = { onUpdateDepthTypography(depthTypography.copy(shadowOpacity = it)) },
                    valueRange = 0f..1f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_shadow_slider"
                )
            }

            DepthEditorMode.MOTION -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DepthRevealAnimation.entries.forEach { anim ->
                        StudioBorderlessButton(
                            text = anim.label,
                            selected = depthTypography.revealAnimation == anim,
                            onClick = { onUpdateDepthTypography(depthTypography.copy(revealAnimation = anim)) },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "depth_text_anim_${anim.name.lowercase()}"
                        )
                    }
                }
                StudioSlider(
                    label = "Reveal Speed",
                    valueText = String.format(Locale.US, "%.1fx", depthTypography.revealSpeed),
                    value = depthTypography.revealSpeed.coerceIn(0.4f, 2.5f),
                    onValueChange = { onUpdateDepthTypography(depthTypography.copy(revealSpeed = it)) },
                    valueRange = 0.4f..2.5f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_speed_slider"
                )
                StudioSlider(
                    label = "Distortion",
                    valueText = "${(depthTypography.distortionAmount * 100f).roundToInt()}%",
                    value = depthTypography.distortionAmount.coerceIn(0f, 1f),
                    onValueChange = { onUpdateDepthTypography(depthTypography.copy(distortionAmount = it)) },
                    valueRange = 0f..1f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_distortion_slider"
                )
                StudioSlider(
                    label = "Motion Echo",
                    valueText = "${depthTypography.echoCount}x",
                    value = depthTypography.echoCount.toFloat(),
                    onValueChange = { onUpdateDepthTypography(depthTypography.copy(echoCount = it.roundToInt().coerceIn(0, 6))) },
                    valueRange = 0f..6f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_echo_slider"
                )
                val maxSec = (projectDurationUs.coerceAtLeast(3_000_000L) / 1_000_000f).coerceIn(3f, 120f)
                val startSec = (depthTypography.startUs / 1_000_000f).coerceIn(0f, (maxSec - 0.5f).coerceAtLeast(0f))
                val endSec = (depthTypography.endUs / 1_000_000f).coerceIn((startSec + 0.5f).coerceAtMost(maxSec), maxSec)

                StudioSlider(
                    label = "Start Time",
                    valueText = String.format(Locale.US, "%.1fs", startSec),
                    value = startSec,
                    onValueChange = { nextStart ->
                        val newStartUs = (nextStart * 1_000_000f).toLong().coerceAtLeast(0L)
                        val newEndUs = depthTypography.endUs.coerceAtLeast(newStartUs + 500_000L)
                        onUpdateDepthTypography(depthTypography.copy(startUs = newStartUs, endUs = newEndUs))
                    },
                    valueRange = 0f..(maxSec - 0.5f).coerceAtLeast(0.5f),
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_start_slider"
                )
                StudioSlider(
                    label = "End Time",
                    valueText = String.format(Locale.US, "%.1fs", endSec),
                    value = endSec,
                    onValueChange = { nextEnd ->
                        val newEndUs = (nextEnd * 1_000_000f).toLong()
                            .coerceAtLeast(depthTypography.startUs + 500_000L)
                        onUpdateDepthTypography(depthTypography.copy(endUs = newEndUs))
                    },
                    valueRange = (startSec + 0.5f).coerceAtMost(maxSec)..maxSec,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_end_slider"
                )
            }
        }
    }
}

@Composable
private fun DepthTemplateCard(
    template: DepthTextTemplate,
    isSelected: Boolean,
    isFavorite: Boolean,
    onApply: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDeleteCustom: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val previewSpec = remember(template) { DepthTextTemplateEngine.toPreviewSpec(template) }
    Surface(
        onClick = onApply,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (isSelected) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else if (!LocalStudioBorderless.current) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        } else {
            null
        },
        modifier = modifier.testTag("depth_template_card_${template.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .clip(RoundedCornerShape(topStart = 11.dp, topEnd = 11.dp))
            ) {
                DepthTypographyThumbnailPreview(
                    spec = previewSpec,
                    modifier = Modifier.fillMaxSize()
                )
                // Category/Effect micro badge
                if (template.badge.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.Black.copy(alpha = 0.56f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(5.dp)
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
                // 48dp accessible favorite hit target positioned cleanly
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .testTag("depth_template_fav_${template.id}")
                ) {
                    Icon(
                        imageVector = if (isFavorite) AppIcons.HeartFilled else AppIcons.Heart,
                        contentDescription = if (isFavorite) "Remove favorite" else "Favorite template",
                        tint = if (isFavorite) Color(0xFFFB7185) else Color.White.copy(alpha = 0.80f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 7.dp, vertical = 6.dp)
            ) {
                Text(
                    text = template.name,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (onDeleteCustom != null) {
                    IconButton(
                        onClick = onDeleteCustom,
                        modifier = Modifier.testTag("depth_template_delete_${template.id}")
                    ) {
                        Icon(
                            imageVector = AppIcons.Delete,
                            contentDescription = "Delete custom template",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DepthTextLivePreviewCard(
    spec: DepthTypographySpec,
    activeTemplateName: String,
    modifier: Modifier = Modifier
) {
    val badgeText = when {
        !spec.cutoutOcclusionEnabled || spec.placement == DepthPlacement.IN_FRONT -> "FRONT"
        spec.placement == DepthPlacement.SPLIT_SANDWICH -> "SANDWICH"
        spec.placement == DepthPlacement.BACKGROUND -> "BACKDROP"
        else -> "BEHIND"
    }
    Box(
        modifier = modifier
            .height(74.dp)
            .clip(RoundedCornerShape(14.dp))
    ) {
        DepthTypographyThumbnailPreview(
            spec = spec,
            modifier = Modifier.fillMaxSize()
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.55f)
            ) {
                Text(
                    text = activeTemplateName,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Surface(
                shape = CircleShape,
                color = if (spec.cutoutOcclusionEnabled) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                } else {
                    Color.White.copy(alpha = 0.16f)
                },
                border = if (!LocalStudioBorderless.current) {
                    BorderStroke(
                        width = 0.8.dp,
                        color = if (spec.cutoutOcclusionEnabled) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
                        } else {
                            Color.White.copy(alpha = 0.32f)
                        }
                    )
                } else {
                    null
                }
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (spec.cutoutOcclusionEnabled) MaterialTheme.colorScheme.primary else Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun PlacementChoicePill(
    label: String,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = if (selected) {
            BorderStroke(1.4.dp, MaterialTheme.colorScheme.primary)
        } else if (!LocalStudioBorderless.current) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        } else {
            null
        },
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
