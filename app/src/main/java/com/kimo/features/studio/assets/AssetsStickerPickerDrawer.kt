package com.kimo.features.studio.assets

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import coil.compose.AsyncImage
import com.kimo.core.assets.AssetCategory
import com.kimo.core.assets.AssetLibraryRepository
import com.kimo.core.assets.AssetSourceFilter
import com.kimo.core.assets.AssetStyleCustomization
import com.kimo.core.assets.BuiltInAssetsCatalog
import com.kimo.core.assets.OpenSourceAnimatedStickerClient
import com.kimo.core.assets.StudioAssetItem
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.components.EditsPreviewTileCard
import com.kimo.design.components.EditsSearchPill
import com.kimo.design.components.EditsSheetHeader
import com.kimo.design.components.EditsSliderRow
import com.kimo.design.components.EditsUnderlineTabRow
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val STICKER_TINT_SWATCHES = listOf<Long?>(
    null,
    0xFFFFFFFFL,
    0xFFFFB703L,
    0xFF38BDF8L,
    0xFFFB7185L,
    0xFF34D399L,
    0xFFA78BFAL,
    0xFF111827L
)

/**
 * Clean Edits-style Stickers & Visual Assets Picker Drawer.
 * Reuses EditsSheetHeader, EditsSearchPill, EditsUnderlineTabRow, and EditsPreviewTileCard
 * with a clean 4-column visual preview grid and collapsible style customizer.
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
    var showFavoritesOnly by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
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
    var items by remember { mutableStateOf<List<StudioAssetItem>>(BuiltInAssetsCatalog.items) }
    var isLoadingInitial by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var hasMoreRemote by remember { mutableStateOf(false) }
    var nextRemoteOffset by remember { mutableIntStateOf(0) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    val sourceFilter = if (showFavoritesOnly) AssetSourceFilter.FAVORITES else AssetSourceFilter.ALL

    LaunchedEffect(selectedCategory, sourceFilter, searchQuery, reloadNonce) {
        val q = searchQuery.trim().lowercase()
        val seedPool = if (selectedCategory == AssetCategory.ANIMATED) {
            OpenSourceAnimatedStickerClient.curatedSeedAnimatedItems()
        } else {
            BuiltInAssetsCatalog.items
        }
        val immediateBuiltIns = seedPool.filter { item ->
            val catOk = selectedCategory == AssetCategory.ALL || item.category == selectedCategory
            val favOk = !showFavoritesOnly || item.id in prefs.favoriteIds
            val queryOk = q.isEmpty() ||
                item.title.lowercase().contains(q) ||
                item.subtitle.lowercase().contains(q) ||
                item.category.label.lowercase().contains(q)
            catOk && favOk && queryOk
        }
        if (immediateBuiltIns.isNotEmpty() || showFavoritesOnly) {
            items = immediateBuiltIns
        }
        isLoadingInitial = immediateBuiltIns.isEmpty()
        val result = AssetLibraryRepository.loadAssets(
            context = context,
            category = selectedCategory,
            sourceFilter = sourceFilter,
            query = searchQuery,
            remoteOffset = 0
        )
        items = result.items
        hasMoreRemote = result.hasMoreRemote
        nextRemoteOffset = result.nextRemoteOffset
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
                sourceFilter = sourceFilter,
                query = searchQuery,
                remoteOffset = nextRemoteOffset
            )
            items = (items + more.items).distinctBy { it.id }
            hasMoreRemote = more.hasMoreRemote
            nextRemoteOffset = more.nextRemoteOffset
            isLoadingMore = false
        }
    }

    val shouldLoadMore by remember {
        derivedStateOf {
            val total = gridState.layoutInfo.totalItemsCount
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            total > 0 && lastVisible >= total - 6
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
                .heightIn(max = 620.dp)
                .padding(bottom = KimoSpacing.md)
                .testTag("assets_sticker_picker_drawer"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EditsSheetHeader(
                title = "Assets & Stickers",
                trailingContent = {
                    StudioBorderlessButton(
                        text = "Saved",
                        leadingIcon = if (showFavoritesOnly) AppIcons.HeartFilled else AppIcons.Heart,
                        selected = showFavoritesOnly,
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            showFavoritesOnly = !showFavoritesOnly
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "assets_favorites_toggle"
                    )
                    StudioBorderlessButton(
                        text = "Style",
                        leadingIcon = EditorIcons.ColorPalette,
                        selected = showStyleCustomizer || selectedTintHex != null || assetOpacity < 0.99f,
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            showStyleCustomizer = !showStyleCustomizer
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "assets_style_toggle"
                    )
                },
                confirmIcon = AppIcons.Close,
                confirmContentDescription = "Close stickers drawer",
                onConfirmOrDismiss = onDismiss,
                hapticsEnabled = hapticsEnabled,
                confirmTestTag = "assets_picker_close"
            )

            EditsSearchPill(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = "Search stickers, icons & frames…",
                testTag = "assets_search_input"
            )

            EditsUnderlineTabRow(
                items = AssetCategory.entries,
                selectedItem = selectedCategory,
                labelProvider = { it.label },
                onSelect = {
                    showFavoritesOnly = false
                    selectedCategory = it
                },
                hapticsEnabled = hapticsEnabled,
                testTagPrefix = "assets_category_tab"
            )

            AnimatedVisibility(visible = showStyleCustomizer) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            STICKER_TINT_SWATCHES.forEach { hex ->
                                val isSelected = selectedTintHex == hex
                                Surface(
                                    onClick = {
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        selectedTintHex = hex
                                    },
                                    shape = CircleShape,
                                    color = hex?.let { Color(it) } ?: MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                    ),
                                    modifier = Modifier.minimumInteractiveComponentSize().size(28.dp)
                                ) {
                                    if (hex == null) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = AppIcons.Reset,
                                                contentDescription = "Original color",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        StudioBorderlessButton(
                            text = "Reset",
                            onClick = {
                                selectedTintHex = null
                                assetOpacity = 1.0f
                                strokeWidthPx = 14f
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "assets_style_reset"
                        )
                    }
                    EditsSliderRow(
                        label = "Opacity",
                        valueText = "${(assetOpacity * 100f).roundToInt()}%",
                        value = assetOpacity,
                        onValueChange = { assetOpacity = it },
                        valueRange = 0.2f..1f,
                        onReset = { assetOpacity = 1f },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "assets_opacity_slider"
                    )
                    EditsSliderRow(
                        label = "Stroke",
                        valueText = "${strokeWidthPx.roundToInt()}px",
                        value = strokeWidthPx,
                        onValueChange = { strokeWidthPx = it },
                        valueRange = 6f..28f,
                        onReset = { strokeWidthPx = 14f },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "assets_stroke_slider"
                    )
                }
            }

            if (isLoadingInitial && items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp),
                    contentAlignment = Alignment.Center
                ) {
                    com.kimo.design.components.StudioLoadingSpinner(size = 26.dp, strokeWidth = 2.5.dp)
                }
            } else if (items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (showFavoritesOnly) "No saved stickers yet" else "No stickers found",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!showFavoritesOnly) {
                            StudioBorderlessButton(
                                text = "Refresh",
                                leadingIcon = AppIcons.Refresh,
                                onClick = { reloadNonce++ },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "assets_empty_refresh"
                            )
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    state = gridState,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .testTag("assets_grid")
                ) {
                    items(items, key = { it.id }) { item ->
                        val isFav = item.id in prefs.favoriteIds
                        StickerPreviewGridTile(
                            item = item,
                            customization = customization,
                            isFavorite = isFav,
                            hapticsEnabled = hapticsEnabled,
                            onToggleFavorite = {
                                prefs = AssetLibraryRepository.toggleFavorite(context, item)
                            },
                            onSelect = {
                                prefs = AssetLibraryRepository.recordRecent(context, item)
                                onInsertAsset(item, customization)
                                onDismiss()
                            }
                        )
                    }
                    if (isLoadingMore) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                com.kimo.design.components.StudioLoadingSpinner(size = 20.dp, strokeWidth = 2.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StickerPreviewGridTile(
    item: StudioAssetItem,
    customization: AssetStyleCustomization,
    isFavorite: Boolean,
    hapticsEnabled: Boolean,
    onToggleFavorite: () -> Unit,
    onSelect: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val previewBitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = item.id,
        key2 = customization
    ) {
        value = if (item.isAnimated) null else AssetLibraryRepository.loadPreviewBitmap(context, item, customization)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isFavorite) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
        } else {
            Color.Transparent
        },
        border = if (isFavorite) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
        } else null,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onSelect()
                },
                onLongClick = {
                    KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                    onToggleFavorite()
                }
            )
            .testTag("assets_item_${item.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            val remoteAnimUrl = if (item.isAnimated) item.remotePreviewUrl ?: item.remoteMediaUrl else null
            if (remoteAnimUrl != null) {
                AsyncImage(
                    model = remoteAnimUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                previewBitmap?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = item.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } ?: run {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (isFavorite) {
                Icon(
                    imageVector = AppIcons.HeartFilled,
                    contentDescription = "Saved ${item.title}",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(12.dp)
                )
            }
        }
    }
}
