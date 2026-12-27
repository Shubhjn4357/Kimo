package com.kimo.features.studio

import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kimo.application.KimoApplication
import com.kimo.core.fonts.FontCatalogCategory
import com.kimo.core.fonts.FontCatalogEntry
import com.kimo.core.fonts.FontCatalogRepository
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.components.EditsSheetHeader
import com.kimo.design.components.LocalStudioBorderless
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
import kotlinx.coroutines.launch

@Composable
fun rememberFontCatalogRepository(): FontCatalogRepository {
    val appContext = LocalContext.current.applicationContext
    return remember(appContext) {
        (appContext as? KimoApplication)?.container?.fontCatalogRepository
            ?: FontCatalogRepository(appContext)
    }
}

/**
 * Compact selector pill that previews the active typeface in its own FontFamily and opens
 * [StudioFontPickerDrawer] with all 220+ categorized Google Fonts, favorites, and `.ttf`/`.otf` import.
 */
@Composable
fun FontSelectorButtonRow(
    selectedFontKey: String,
    hapticsEnabled: Boolean,
    onSelectFontKey: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Font",
    sampleText: String = "Aa",
    testTagPrefix: String = "font_selector"
) {
    val context = LocalContext.current
    val repo = rememberFontCatalogRepository()
    val customFonts by repo.customFonts.collectAsStateWithLifecycle()
    var showDrawer by rememberSaveable { mutableStateOf(false) }

    val entry = remember(selectedFontKey, customFonts) {
        FontCatalogRepository.findEntry(selectedFontKey, customFonts)
    }
    val fontFamily = remember(selectedFontKey, context) {
        FontCatalogRepository.resolveComposeFontFamily(context, selectedFontKey)
    }
    val displayTitle = entry?.displayName ?: selectedFontKey
    val view = LocalView.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                showDrawer = true
            },
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = if (!LocalStudioBorderless.current) BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)) else null,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag("${testTagPrefix}_open_button")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = sampleText.take(2).ifBlank { "Aa" },
                            fontFamily = fontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayTitle,
                            fontFamily = fontFamily,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$label • ${entry?.category?.label ?: "Custom"} • ${FontCatalogRepository.builtInEntries.size}+ styles",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Browse",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = AppIcons.ChevronRight,
                        contentDescription = "Open font catalog",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }

    if (showDrawer) {
        StudioFontPickerDrawer(
            selectedFontKey = selectedFontKey,
            hapticsEnabled = hapticsEnabled,
            sampleText = sampleText.ifBlank { "Creator Studio 2027" },
            onSelectFontKey = onSelectFontKey,
            onDismiss = { showDrawer = false }
        )
    }
}

private enum class FontPickerSourceFilter(val label: String) {
    ALL("All Sources"),
    BUNDLED("Bundled Offline"),
    CACHED("Cached Offline"),
    IMPORTED("Imported TTF/OTF"),
    VARIABLE("Variable Fonts Only"),
    FAVORITES("Favorites Only")
}

@Composable
fun StudioFontPickerDrawer(
    selectedFontKey: String,
    hapticsEnabled: Boolean,
    sampleText: String = "Creator Studio 2027",
    onSelectFontKey: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val repo = rememberFontCatalogRepository()

    val favoriteKeys by repo.favoriteFontKeys.collectAsStateWithLifecycle()
    val customFonts by repo.customFonts.collectAsStateWithLifecycle()
    val downloadedKeys by repo.downloadedFontKeys.collectAsStateWithLifecycle()

    var query by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf(FontCatalogCategory.ALL) }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var sourceFilter by rememberSaveable { mutableStateOf(FontPickerSourceFilter.ALL) }
    var showFilterMenu by remember { mutableStateOf(false) }
    var downloadingKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val fontImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val imported = repo.importCustomFont(uri)
                if (imported != null) {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    statusMessage = "Imported ${imported.displayName}"
                    selectedCategory = FontCatalogCategory.CUSTOM
                    onSelectFontKey(imported.key)
                } else {
                    statusMessage = "Selected file is not a valid .ttf or .otf font."
                }
            }
        }
    }

    val filteredFonts = remember(query, selectedCategory, favoriteKeys, favoritesOnly, sourceFilter, downloadedKeys, customFonts) {
        val base = FontCatalogRepository.searchEntries(
            query = query,
            category = selectedCategory,
            favoriteKeys = favoriteKeys,
            favoritesOnly = favoritesOnly || sourceFilter == FontPickerSourceFilter.FAVORITES,
            customEntries = customFonts
        )
        when (sourceFilter) {
            FontPickerSourceFilter.ALL, FontPickerSourceFilter.FAVORITES -> base
            FontPickerSourceFilter.BUNDLED -> base.filter { it.isBundled }
            FontPickerSourceFilter.CACHED -> base.filter { it.key in downloadedKeys || repo.cachedFileForKey(it.key) != null }
            FontPickerSourceFilter.IMPORTED -> base.filter { it.isCustomImported }
            FontPickerSourceFilter.VARIABLE -> base.filter { it.variableAxes.isNotEmpty() }
        }
    }

    StudioBottomDrawer(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = KimoSpacing.md)
                .testTag("studio_font_picker_drawer"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EditsSheetHeader(
                title = "Font Library (${FontCatalogRepository.builtInEntries.size + customFonts.size})",
                subtitle = "Instant preview • On-demand caching • TTF/OTF import",
                onConfirmOrDismiss = onDismiss,
                hapticsEnabled = hapticsEnabled,
                confirmTestTag = "font_picker_done_btn"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search 220+ fonts...") },
                    leadingIcon = {
                        Icon(
                            imageVector = AppIcons.Search,
                            contentDescription = "Search fonts",
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = { query = "" },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = AppIcons.Close,
                                    contentDescription = "Clear search",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("font_picker_search")
                )

                Surface(
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        favoritesOnly = !favoritesOnly
                        if (!favoritesOnly && sourceFilter == FontPickerSourceFilter.FAVORITES) {
                            sourceFilter = FontPickerSourceFilter.ALL
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = if (favoritesOnly) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    border = if (favoritesOnly) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                    } else if (!LocalStudioBorderless.current) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    } else {
                        null
                    },
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 52.dp)
                        .testTag("font_picker_favorites_toggle")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                        Icon(
                            imageVector = if (favoritesOnly) AppIcons.HeartFilled else AppIcons.Heart,
                            contentDescription = "Filter favorite fonts",
                            tint = if (favoritesOnly) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Box {
                    val hasActiveFilter = sourceFilter != FontPickerSourceFilter.ALL || favoritesOnly
                    Surface(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            showFilterMenu = true
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (hasActiveFilter) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        border = if (hasActiveFilter) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                        } else if (!LocalStudioBorderless.current) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        } else {
                            null
                        },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 52.dp)
                            .testTag("font_picker_filter_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Filter,
                                contentDescription = "Open font filter menu",
                                tint = if (hasActiveFilter) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Filter",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (hasActiveFilter) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showFilterMenu,
                        onDismissRequest = { showFilterMenu = false }
                    ) {
                        FontPickerSourceFilter.entries.forEach { option ->
                            val isSelectedOption = sourceFilter == option
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                trailingIcon = if (isSelectedOption) {
                                    {
                                        Icon(
                                            imageVector = AppIcons.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    sourceFilter = option
                                    if (option == FontPickerSourceFilter.FAVORITES) favoritesOnly = true
                                    showFilterMenu = false
                                },
                                modifier = Modifier.testTag("font_filter_option_${option.name.lowercase()}")
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Reset Filters") },
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                sourceFilter = FontPickerSourceFilter.ALL
                                favoritesOnly = false
                                selectedCategory = FontCatalogCategory.ALL
                                query = ""
                                showFilterMenu = false
                            },
                            modifier = Modifier.testTag("font_filter_option_reset")
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioBorderlessButton(
                    text = "+ Import TTF/OTF",
                    leadingIcon = EditorIcons.Text,
                    selected = false,
                    onClick = {
                        runCatching {
                            fontImportLauncher.launch(
                                arrayOf(
                                    "font/ttf",
                                    "font/otf",
                                    "application/x-font-ttf",
                                    "application/x-font-opentype",
                                    "application/octet-stream",
                                    "*/*"
                                )
                            )
                        }
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "font_picker_import_btn"
                )
                FontCatalogCategory.entries.forEach { cat ->
                    val active = selectedCategory == cat
                    val count = remember(cat, customFonts) {
                        when (cat) {
                            FontCatalogCategory.ALL -> FontCatalogRepository.builtInEntries.size + customFonts.size
                            FontCatalogCategory.CUSTOM -> customFonts.size
                            else -> FontCatalogRepository.builtInEntries.count { it.category == cat }
                        }
                    }
                    Surface(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            selectedCategory = cat
                        },
                        shape = CircleShape,
                        color = if (active) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .testTag("font_cat_${cat.name.lowercase()}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "${cat.label} ($count)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                Text(
                    text = statusMessage.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 220.dp, max = 560.dp)
                    .testTag("font_picker_list"),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (filteredFonts.isEmpty()) {
                    item(key = "empty_fonts", span = { GridItemSpan(2) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (selectedCategory == FontCatalogCategory.CUSTOM) {
                                    "No custom fonts imported yet. Tap + Import TTF/OTF above."
                                } else {
                                    "No matching fonts found."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(filteredFonts, key = { it.key }) { entry ->
                        val isSelected = entry.key == selectedFontKey
                        val isFav = entry.key in favoriteKeys
                        val isDownloading = entry.key in downloadingKeys
                        val isCachedOnDisk = entry.key in downloadedKeys || repo.cachedFileForKey(entry.key) != null
                        val statusTag = when {
                            entry.isCustomImported -> "Imported"
                            entry.isBundled -> "Bundled"
                            isCachedOnDisk -> "Cached"
                            else -> "Cloud"
                        }
                        val entryFontFamily = remember(entry.key, isCachedOnDisk, context) {
                            FontCatalogRepository.resolveComposeFontFamily(context, entry.key)
                        }

                        FontCatalogGridCard(
                            entry = entry,
                            fontFamily = entryFontFamily,
                            sampleText = sampleText,
                            statusTag = statusTag,
                            isSelected = isSelected,
                            isFavorite = isFav,
                            isDownloading = isDownloading,
                            onSelect = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onSelectFontKey(entry.key)
                                if (!entry.isBundled && !entry.isCustomImported && !isCachedOnDisk && !isDownloading) {
                                    downloadingKeys = downloadingKeys + entry.key
                                    scope.launch {
                                        val fetched = repo.ensureFontCached(entry.key)
                                        downloadingKeys = downloadingKeys - entry.key
                                        statusMessage = if (fetched != null) {
                                            "Cached ${entry.displayName} offline."
                                        } else {
                                            "Using ${entry.category.label} fallback offline for ${entry.displayName}."
                                        }
                                    }
                                }
                            },
                            onToggleFavorite = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                scope.launch { repo.toggleFavorite(entry.key) }
                            },
                            onDeleteCustom = if (entry.isCustomImported) {
                                {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    scope.launch { repo.deleteCustomFont(entry.key) }
                                }
                            } else null
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FontCatalogGridCard(
    entry: FontCatalogEntry,
    fontFamily: androidx.compose.ui.text.font.FontFamily,
    sampleText: String,
    statusTag: String,
    isSelected: Boolean,
    isFavorite: Boolean,
    isDownloading: Boolean,
    onSelect: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDeleteCustom: (() -> Unit)?
) {
    val specimen = remember(entry.key, entry.category, sampleText) {
        if (entry.category == FontCatalogCategory.DEVANAGARI) {
            entry.previewSample.ifBlank { "कखग" }
        } else {
            val clean = sampleText.trim()
            if (clean.length in 2..8) clean else "Aa Bb"
        }
    }
    Surface(
        onClick = onSelect,
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = if (isSelected) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else if (!LocalStudioBorderless.current) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.24f))
        } else {
            null
        },
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 112.dp)
            .testTag("font_item_${entry.key}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            // Top-end non-overlapping actions/status row
            Row(
                modifier = Modifier.align(Alignment.TopEnd),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (isDownloading) {
                    com.kimo.design.components.StudioLoadingSpinner(
                        modifier = Modifier.padding(end = 4.dp),
                        size = 14.dp,
                        strokeWidth = 2.dp
                    )
                }
                if (isSelected) {
                    Icon(
                        imageVector = AppIcons.CheckCircleFilled,
                        contentDescription = "Selected font",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("font_fav_${entry.key}")
                ) {
                    Icon(
                        imageVector = if (isFavorite) AppIcons.HeartFilled else AppIcons.Heart,
                        contentDescription = if (isFavorite) "Remove favorite" else "Favorite font",
                        tint = if (isFavorite) KimoDesign.colors.destructive else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (onDeleteCustom != null) {
                    IconButton(
                        onClick = onDeleteCustom,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("font_delete_${entry.key}")
                    ) {
                        Icon(
                            imageVector = AppIcons.Delete,
                            contentDescription = "Delete imported font",
                            tint = KimoDesign.colors.destructive,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = specimen,
                    fontFamily = fontFamily,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = entry.displayName,
                    fontFamily = fontFamily,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest
                    ) {
                        Text(
                            text = statusTag,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                    if (entry.variableAxes.isNotEmpty()) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "VF",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
