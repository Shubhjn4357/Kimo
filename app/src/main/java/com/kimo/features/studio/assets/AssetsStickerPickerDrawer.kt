package com.kimo.features.studio.assets

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.core.assets.AssetCategory
import com.kimo.core.assets.AssetLibraryRepository
import com.kimo.core.assets.AssetSourceFilter
import com.kimo.core.assets.AssetStyleCustomization
import com.kimo.core.assets.BuiltInAssetsCatalog
import com.kimo.core.assets.StudioAssetItem
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioIndeterminateProgressBar
import com.kimo.design.components.StudioNotificationBanner
import com.kimo.design.components.StudioNotificationType
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.components.StudioSlider
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Dedicated Categorized Assets & Sticker Picker Drawer:
 * - Expandable Category Directory drawer/menu + horizontal category chips (`All`, `Frames`, `Stickers`, `Shapes`, `Callouts`, `Social`, `Open Library`)
 * - Source filters (`All`, `Built-In`, `Open Source`, `Favorites`, `Recent`)
 * - Real-time search input + collapsible Color/Stroke/Opacity style customizer
 * - Open-source Iconify SVG library integration with dynamic infinite-scroll pagination + offline fallback
 */
@Composable
fun AssetsStickerPickerDrawer(
    hapticsEnabled: Boolean,
    onInsertAsset: (StudioAssetItem, AssetStyleCustomization) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()

    var selectedCategory by rememberSaveable { mutableStateOf(AssetCategory.ALL) }
    var selectedFilter by rememberSaveable { mutableStateOf(AssetSourceFilter.ALL) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showCategoryMenu by rememberSaveable { mutableStateOf(false) }
    var showStyleCustomizer by rememberSaveable { mutableStateOf(false) }

    var selectedTintHex by rememberSaveable { mutableStateOf<Long?>(null) }
    var strokeWidthPx by rememberSaveable { mutableFloatStateOf(14f) }
    var assetOpacity by rememberSaveable { mutableFloatStateOf(1.0f) }

    val customization = remember(selectedTintHex, strokeWidthPx, assetOpacity) {
        AssetStyleCustomization(
            tintColorHex = selectedTintHex,
            strokeWidthPx = strokeWidthPx,
            opacity = assetOpacity
        )
    }

    var prefs by remember { mutableStateOf(AssetLibraryRepository.loadPrefs(context)) }
    var items by remember {
        mutableStateOf<List<StudioAssetItem>>(BuiltInAssetsCatalog.items)
    }
    var isLoadingInitial by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var hasMoreRemote by remember { mutableStateOf(false) }
    var nextRemoteOffset by remember { mutableIntStateOf(0) }
    var usedOfflineFallback by remember { mutableStateOf(false) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    // Load initial / filtered assets whenever category, source filter, search query, or retry changes
    LaunchedEffect(selectedCategory, selectedFilter, searchQuery, reloadNonce) {
        isLoadingInitial = true
        val result = AssetLibraryRepository.loadAssets(
            context = context,
            category = selectedCategory,
            sourceFilter = selectedFilter,
            query = searchQuery,
            remoteOffset = 0
        )
        items = result.items
        hasMoreRemote = result.hasMoreRemote
        nextRemoteOffset = result.nextRemoteOffset
        usedOfflineFallback = result.usedOfflineFallback
        isLoadingInitial = false
        gridState.scrollToItem(0)
    }

    fun triggerLoadMore() {
        if (isLoadingMore || isLoadingInitial || !hasMoreRemote) return
        scope.launch {
            isLoadingMore = true
            val more = AssetLibraryRepository.loadAssets(
                context = context,
                category = selectedCategory,
                sourceFilter = selectedFilter,
                query = searchQuery,
                remoteOffset = nextRemoteOffset
            )
            items = (items + more.items).distinctBy { it.id }
            hasMoreRemote = more.hasMoreRemote
            nextRemoteOffset = more.nextRemoteOffset
            usedOfflineFallback = usedOfflineFallback || more.usedOfflineFallback
            isLoadingMore = false
        }
    }

    // Dynamic on-demand scroll load when approaching end of grid
    val shouldLoadMore by remember {
        derivedStateOf {
            val total = gridState.layoutInfo.totalItemsCount
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            total > 0 && lastVisible >= total - 4
        }
    }
    LaunchedEffect(shouldLoadMore, hasMoreRemote, isLoadingMore, isLoadingInitial) {
        if (shouldLoadMore && hasMoreRemote && !isLoadingMore && !isLoadingInitial) {
            triggerLoadMore()
        }
    }

    StudioBottomDrawer(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 650.dp)
                .padding(bottom = KimoSpacing.md)
                .testTag("assets_sticker_picker_drawer"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = MediaIcons.Sticker,
                        contentDescription = "Assets & Stickers",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Assets & Stickers",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Frames, shapes, callouts & open-source SVGs (${items.size})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StudioIconButton(
                        icon = AppIcons.Category,
                        contentDescription = if (showCategoryMenu) "Hide categories menu" else "Show categories menu",
                        containerColor = if (showCategoryMenu) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
                        },
                        tint = if (showCategoryMenu) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        onClick = { showCategoryMenu = !showCategoryMenu },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "assets_category_menu_button"
                    )
                    StudioIconButton(
                        icon = AppIcons.Close,
                        contentDescription = "Close assets picker",
                        onClick = onDismiss,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "assets_picker_close"
                    )
                }
            }

            // Expandable Category Directory Menu
            AnimatedVisibility(visible = showCategoryMenu) {
                StudioSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("assets_category_directory_menu")
                ) {
                    Text(
                        text = "Browse Asset Categories",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AssetCategory.entries.forEach { cat ->
                            val countLabel = when (cat) {
                                AssetCategory.ALL -> "${BuiltInAssetsCatalog.items.size}+"
                                AssetCategory.OPEN_LIBRARY -> "Live SVGs"
                                else -> "${BuiltInAssetsCatalog.items.count { it.category == cat }}"
                            }
                            val isSelected = selectedCategory == cat
                            Surface(
                                onClick = {
                                    KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                                    selectedCategory = cat
                                    showCategoryMenu = false
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("assets_menu_item_${cat.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cat.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = categoryDescription(cat),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = countLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Horizontal Category Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AssetCategory.entries.forEach { cat ->
                    StudioSelectableChip(
                        label = cat.label,
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "assets_cat_${cat.name.lowercase()}"
                    )
                }
            }

            // Search Input
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search stickers, frames, shapes, icons…") },
                leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.testTag("assets_search_clear")
                        ) {
                            Icon(AppIcons.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("assets_search_input")
            )

            // Source Filters + Style Customizer Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AssetSourceFilter.entries.forEach { filter ->
                    StudioSelectableChip(
                        label = filter.label,
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "assets_filter_${filter.name.lowercase()}"
                    )
                }
                StudioSelectableChip(
                    label = "Style",
                    leadingIcon = EditorIcons.ColorPalette,
                    selected = showStyleCustomizer,
                    onClick = { showStyleCustomizer = !showStyleCustomizer },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "assets_style_toggle_button"
                )
            }

            // Collapsible Style Customizer
            AnimatedVisibility(visible = showStyleCustomizer) {
                StudioSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("assets_style_customizer_panel")
                ) {
                    Text(
                        text = "Tint Color",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                width = if (selectedTintHex == null) 2.dp else 1.dp,
                                color = if (selectedTintHex == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .size(30.dp)
                                .minimumInteractiveComponentSize()
                                .clickable { selectedTintHex = null }
                                .testTag("assets_swatch_reset")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "Auto",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        BuiltInAssetsCatalog.swatchHexOptions.forEachIndexed { idx, hex ->
                            val isSel = selectedTintHex == hex
                            Surface(
                                shape = CircleShape,
                                color = Color(hex),
                                border = BorderStroke(
                                    width = if (isSel) 2.5.dp else 1.dp,
                                    color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .size(28.dp)
                                    .minimumInteractiveComponentSize()
                                    .clickable { selectedTintHex = hex }
                                    .testTag("assets_swatch_$idx")
                            ) {
                                if (isSel) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = AppIcons.Check,
                                            contentDescription = "Selected tint",
                                            tint = if (hex == 0xFFFFFFFFL || hex == 0xFFFFB703L) Color.Black else Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    StudioSlider(
                        label = "Stroke Weight",
                        valueText = "${strokeWidthPx.roundToInt()} px",
                        value = strokeWidthPx,
                        onValueChange = { strokeWidthPx = it },
                        valueRange = 4f..32f,
                        compact = true,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "assets_stroke_slider"
                    )
                    StudioSlider(
                        label = "Opacity",
                        valueText = "${(assetOpacity * 100f).roundToInt()}%",
                        value = assetOpacity,
                        onValueChange = { assetOpacity = it },
                        valueRange = 0.2f..1.0f,
                        compact = true,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "assets_opacity_slider"
                    )
                }
            }

            if (usedOfflineFallback) {
                StudioNotificationBanner(
                    visible = true,
                    message = "Showing cached offline open-source SVGs. Tap Retry when online for full Iconify library.",
                    type = StudioNotificationType.INFO,
                    actionLabel = "Retry",
                    onAction = { reloadNonce++ },
                    onDismiss = { usedOfflineFallback = false },
                    modifier = Modifier.testTag("assets_offline_fallback_banner")
                )
            }

            // Content Area
            if (isLoadingInitial && items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 32.dp)
                    ) {
                        StudioIndeterminateProgressBar(
                            modifier = Modifier.testTag("assets_initial_loading")
                        )
                        Text(
                            text = "Loading assets & open-source SVGs…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else if (items.isEmpty()) {
                StudioSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("assets_empty_state")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp)
                    ) {
                        Icon(
                            imageVector = MediaIcons.Sticker,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = "No matching assets",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Try a different keyword or reset your category & source filters.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        StudioBorderlessButton(
                            text = "Reset Filters",
                            leadingIcon = AppIcons.Reset,
                            selected = true,
                            onClick = {
                                selectedCategory = AssetCategory.ALL
                                selectedFilter = AssetSourceFilter.ALL
                                searchQuery = ""
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "assets_reset_filters_button"
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(min = 180.dp, max = 360.dp)
                        .testTag("assets_picker_grid")
                ) {
                    items(
                        items = items,
                        key = { it.id }
                    ) { item ->
                        val isFav = item.id in prefs.favoriteIds
                        AssetPickerGridTile(
                            item = item,
                            customization = customization,
                            isFavorite = isFav,
                            hapticsEnabled = hapticsEnabled,
                            onToggleFavorite = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                prefs = AssetLibraryRepository.toggleFavorite(context, item)
                            },
                            onSelect = {
                                KimoHaptics.performConfirm(view, hapticsEnabled)
                                prefs = AssetLibraryRepository.recordRecent(context, item)
                                onInsertAsset(item, customization)
                                onDismiss()
                            }
                        )
                    }

                    if (isLoadingMore || hasMoreRemote) {
                        item(span = { GridItemSpan(3) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isLoadingMore) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(horizontal = 24.dp)
                                    ) {
                                        StudioIndeterminateProgressBar(
                                            modifier = Modifier.testTag("assets_load_more_indicator")
                                        )
                                        Text(
                                            text = "Fetching more open-source stickers…",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                } else {
                                    StudioBorderlessButton(
                                        text = "Load More Open-Source Stickers",
                                        leadingIcon = AppIcons.Refresh,
                                        onClick = { triggerLoadMore() },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "assets_load_more_button"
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
private fun AssetPickerGridTile(
    item: StudioAssetItem,
    customization: AssetStyleCustomization,
    isFavorite: Boolean,
    hapticsEnabled: Boolean,
    onToggleFavorite: () -> Unit,
    onSelect: () -> Unit
) {
    val context = LocalContext.current
    val previewBitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = item.id,
        key2 = customization
    ) {
        value = AssetLibraryRepository.loadPreviewBitmap(context, item, customization)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .testTag("assets_item_${item.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .background(KimoDesign.colors.mediaStageBackground)
                    .padding(10.dp),
                contentAlignment = Alignment.Center
            ) {
                val bmp = previewBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = item.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = MediaIcons.Sticker,
                        contentDescription = item.title,
                        tint = Color(item.defaultAccentHex).copy(alpha = 0.7f),
                        modifier = Modifier.size(28.dp)
                    )
                }

                // Category/Open-Source badge bottom-start
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.56f),
                    modifier = Modifier.align(Alignment.BottomStart)
                ) {
                    Text(
                        text = if (item.isOpenSource) "SVG" else item.category.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }

                // Favorite button top-end (48dp touch area)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable { onToggleFavorite() }
                        .testTag("assets_fav_${item.id}")
                ) {
                    Icon(
                        imageVector = if (isFavorite) AppIcons.StarFilled else AppIcons.Star,
                        contentDescription = if (isFavorite) "Remove favorite ${item.title}" else "Favorite ${item.title}",
                        tint = if (isFavorite) Color(0xFFFFB703) else Color.White.copy(alpha = 0.75f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun categoryDescription(category: AssetCategory): String = when (category) {
    AssetCategory.ALL -> "Built-in packs + open-source SVG stickers"
    AssetCategory.FRAMES -> "Polaroid mats, cinema HUDs, filmstrips & glow borders"
    AssetCategory.STICKERS -> "Creator badges, sparkles, flames & verified seals"
    AssetCategory.SHAPES -> "Geometric rings, badges, speech bubbles & blobs"
    AssetCategory.CALLOUTS -> "Arrows, underline swooshes, follow CTAs & tap pings"
    AssetCategory.SOCIAL -> "Hearts, @mention tags, sound waves & reactions"
    AssetCategory.OPEN_LIBRARY -> "Dynamic open-source Iconify / OpenMoji / Lucide SVGs"
}
