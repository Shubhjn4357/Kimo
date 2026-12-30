package com.kimo.features.studio

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kimo.core.media.OpenSourceStockVideoClient
import com.kimo.core.media.StockBrollItem
import com.kimo.core.media.StockBrollTopic
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.LocalStudioBorderless
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioLoadingSpinner
import com.kimo.design.components.StudioProgressBar
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.math.abs

enum class StockBrollDurationFilter(val label: String) {
    ALL("All"),
    SHORT("<10s"),
    MEDIUM("10–30s"),
    LONG("30s+")
}

@Serializable
data class StockBrollPrefs(
    val favoriteIds: Set<String> = emptySet(),
    val favoriteItems: List<StockBrollItemSnapshot> = emptyList(),
    val recentSearches: List<String> = emptyList()
)

@Serializable
data class StockBrollItemSnapshot(
    val id: String,
    val title: String,
    val sourceLabel: String,
    val licenseLabel: String,
    val videoUrl: String,
    val thumbnailUrl: String? = null,
    val width: Int = 1280,
    val height: Int = 720,
    val durationSec: Int = 10,
    val fileSizeBytes: Long = 0L
) {
    fun toItem(): StockBrollItem = StockBrollItem(
        id = id,
        title = title,
        sourceLabel = sourceLabel,
        licenseLabel = licenseLabel,
        videoUrl = videoUrl,
        thumbnailUrl = thumbnailUrl,
        width = width,
        height = height,
        durationSec = durationSec,
        fileSizeBytes = fileSizeBytes
    )

    companion object {
        fun fromItem(item: StockBrollItem): StockBrollItemSnapshot = StockBrollItemSnapshot(
            id = item.id,
            title = item.title,
            sourceLabel = item.sourceLabel,
            licenseLabel = item.licenseLabel,
            videoUrl = item.videoUrl,
            thumbnailUrl = item.thumbnailUrl,
            width = item.width,
            height = item.height,
            durationSec = item.durationSec,
            fileSizeBytes = item.fileSizeBytes
        )
    }
}

object StockBrollPrefsStore {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun prefsFile(context: Context): File = File(context.filesDir, "stock_broll_prefs.json")

    fun load(context: Context): StockBrollPrefs {
        val file = prefsFile(context)
        if (!file.exists()) return StockBrollPrefs()
        return runCatching {
            json.decodeFromString<StockBrollPrefs>(file.readText())
        }.getOrDefault(StockBrollPrefs())
    }

    fun save(context: Context, prefs: StockBrollPrefs) {
        runCatching {
            prefsFile(context).writeText(json.encodeToString(prefs))
        }
    }

    fun toggleFavorite(current: StockBrollPrefs, item: StockBrollItem): StockBrollPrefs {
        return if (item.id in current.favoriteIds) {
            current.copy(
                favoriteIds = current.favoriteIds - item.id,
                favoriteItems = current.favoriteItems.filterNot { it.id == item.id }
            )
        } else {
            current.copy(
                favoriteIds = current.favoriteIds + item.id,
                favoriteItems = (listOf(StockBrollItemSnapshot.fromItem(item)) + current.favoriteItems)
                    .distinctBy { it.id }
                    .take(60)
            )
        }
    }

    fun recordRecentSearch(current: StockBrollPrefs, query: String): StockBrollPrefs {
        val cleaned = query.trim()
        if (cleaned.length < 2) return current
        val next = (listOf(cleaned) + current.recentSearches.filterNot { it.equals(cleaned, ignoreCase = true) })
            .take(6)
        return current.copy(recentSearches = next)
    }
}

internal fun aspectRatioBadgeLabel(width: Int, height: Int): String {
    if (width <= 0 || height <= 0) return "HD"
    val ratio = width.toFloat() / height.toFloat()
    return when {
        ratio <= 0.68f -> "9:16"
        ratio in 0.69f..0.88f -> "3:4"
        ratio in 0.89f..1.14f -> "1:1"
        ratio in 1.15f..1.52f -> "4:3"
        ratio >= 2.05f -> "21:9"
        else -> "16:9"
    }
}

internal fun filterAndSortStockBroll(
    items: List<StockBrollItem>,
    durationFilter: StockBrollDurationFilter,
    verticalFirst: Boolean,
    savedOnly: Boolean,
    cachedOnly: Boolean,
    favoriteIds: Set<String>,
    cachedIds: Set<String>
): List<StockBrollItem> {
    val filtered = items.filter { item ->
        val durationMatch = when (durationFilter) {
            StockBrollDurationFilter.ALL -> true
            StockBrollDurationFilter.SHORT -> item.durationSec < 10
            StockBrollDurationFilter.MEDIUM -> item.durationSec in 10..30
            StockBrollDurationFilter.LONG -> item.durationSec > 30
        }
        val favMatch = !savedOnly || item.id in favoriteIds
        val cacheMatch = !cachedOnly || item.id in cachedIds
        durationMatch && favMatch && cacheMatch
    }
    return if (verticalFirst) {
        filtered.sortedByDescending { item ->
            val t = item.title.lowercase()
            val isPortrait = item.height > item.width
            val verticalKeyword = t.contains("vertical") || t.contains("portrait") || t.contains("reel") || t.contains("mobile")
            val shortReelDuration = item.durationSec in 4..25
            val score = (if (isPortrait) 4 else 0) +
                (if (verticalKeyword) 2 else 0) +
                (if (shortReelDuration) 1 else 0) +
                (if (item.id in favoriteIds) 1 else 0)
            score
        }
    } else {
        filtered
    }
}

private fun formatFileSizeLabel(bytes: Long): String {
    if (bytes <= 0L) return "Free"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) String.format("%.1f MB", mb) else "${abs(bytes / 1024)} KB"
}

/**
 * 100% Free, Zero-Key Stock B-Roll browser inside Studio Media Library.
 * Powered by Internet Archive Movies & Wikimedia Commons Video APIs, with saved
 * favorites, duration filters, offline cache filter, and recent searches.
 */
@Composable
fun StudioStockBrollBrowser(
    searchQuery: String,
    hapticsEnabled: Boolean,
    onInsertDownloadedBroll: (file: File, displayName: String, stackAsOverlay: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    var prefs by remember { mutableStateOf(StockBrollPrefsStore.load(context)) }
    var selectedTopic by rememberSaveable { mutableStateOf(StockBrollTopic.FEATURED) }
    var durationFilter by rememberSaveable { mutableStateOf(StockBrollDurationFilter.ALL) }
    var verticalFirst by rememberSaveable { mutableStateOf(true) }
    var savedOnly by rememberSaveable { mutableStateOf(false) }
    var cachedOnly by rememberSaveable { mutableStateOf(false) }
    var activeRecentOverride by rememberSaveable { mutableStateOf("") }
    var rawItems by remember { mutableStateOf<List<StockBrollItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var activeDownloadId by remember { mutableStateOf<String?>(null) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var reloadNonce by remember { mutableStateOf(0) }
    var cacheRefreshNonce by remember { mutableStateOf(0) }

    val effectiveSearch = if (searchQuery.isNotBlank()) searchQuery else activeRecentOverride

    LaunchedEffect(effectiveSearch, selectedTopic, reloadNonce) {
        if (effectiveSearch.isNotBlank()) delay(260L)
        isLoading = true
        errorMessage = null
        val results = OpenSourceStockVideoClient.searchStockVideos(
            context = context,
            query = effectiveSearch,
            topic = selectedTopic
        )
        rawItems = results
        if (effectiveSearch.trim().length >= 2 && results.isNotEmpty()) {
            val nextPrefs = StockBrollPrefsStore.recordRecentSearch(prefs, effectiveSearch)
            if (nextPrefs != prefs) {
                prefs = nextPrefs
                StockBrollPrefsStore.save(context, nextPrefs)
            }
        }
        isLoading = false
        if (results.isEmpty() && !savedOnly) {
            errorMessage = "No free B-Roll clips matched right now. Check connection or try Saved / Cached."
        }
    }

    val candidateItems = remember(rawItems, prefs.favoriteItems, savedOnly) {
        if (savedOnly) {
            val savedPool = prefs.favoriteItems.map { it.toItem() }
            (savedPool + rawItems.filter { it.id in prefs.favoriteIds }).distinctBy { it.id }
        } else {
            rawItems
        }
    }

    val cachedIds = remember(candidateItems, cacheRefreshNonce) {
        candidateItems.mapNotNull { item ->
            if (OpenSourceStockVideoClient.isCachedLocally(context, item) != null) item.id else null
        }.toSet()
    }

    val items = remember(
        candidateItems,
        durationFilter,
        verticalFirst,
        savedOnly,
        cachedOnly,
        prefs.favoriteIds,
        cachedIds
    ) {
        filterAndSortStockBroll(
            items = candidateItems,
            durationFilter = durationFilter,
            verticalFirst = verticalFirst,
            savedOnly = savedOnly,
            cachedOnly = cachedOnly,
            favoriteIds = prefs.favoriteIds,
            cachedIds = cachedIds
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_stock_broll_browser"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Row 1: Vertical priority, Saved, Cached & Topic filter chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StockFilterChip(
                label = if (verticalFirst) "9:16 First" else "All Ratios",
                active = verticalFirst,
                useSecondaryTone = true,
                testTag = "stock_broll_vertical_toggle",
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    verticalFirst = !verticalFirst
                }
            )
            StockFilterChip(
                label = if (prefs.favoriteIds.isEmpty()) "Saved" else "Saved (${prefs.favoriteIds.size})",
                active = savedOnly,
                useSecondaryTone = true,
                testTag = "stock_broll_saved_toggle",
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    savedOnly = !savedOnly
                }
            )
            StockFilterChip(
                label = "Cached",
                active = cachedOnly,
                useSecondaryTone = true,
                testTag = "stock_broll_cached_toggle",
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    cachedOnly = !cachedOnly
                }
            )
            StockBrollTopic.entries.forEach { topic ->
                val active = !savedOnly && selectedTopic == topic
                StockFilterChip(
                    label = topic.label,
                    active = active,
                    testTag = "stock_broll_topic_${topic.name.lowercase()}",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        savedOnly = false
                        activeRecentOverride = ""
                        selectedTopic = topic
                    }
                )
            }
        }

        // Row 2: Duration filters & recent searches
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StockBrollDurationFilter.entries.forEach { filter ->
                StockFilterChip(
                    label = filter.label,
                    active = durationFilter == filter,
                    testTag = "stock_broll_duration_${filter.name.lowercase()}",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        durationFilter = filter
                    }
                )
            }
            if (prefs.recentSearches.isNotEmpty() && searchQuery.isBlank()) {
                prefs.recentSearches.forEachIndexed { idx, recent ->
                    StockFilterChip(
                        label = "↺ $recent",
                        active = activeRecentOverride.equals(recent, ignoreCase = true),
                        useSecondaryTone = true,
                        testTag = "stock_broll_recent_$idx",
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            activeRecentOverride = if (activeRecentOverride.equals(recent, ignoreCase = true)) "" else recent
                        }
                    )
                }
            }
        }

        if (isLoading && items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioLoadingSpinner(size = 28.dp, strokeWidth = 2.5.dp)
                    Text(
                        text = "Searching free Internet Archive & Commons clips…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = when {
                            savedOnly -> "No saved B-Roll clips yet. Tap the bookmark on any clip."
                            cachedOnly -> "No offline cached clips match these filters yet."
                            durationFilter != StockBrollDurationFilter.ALL -> "No clips match ${durationFilter.label}. Tap All to expand."
                            else -> errorMessage ?: "No B-Roll clips found."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (savedOnly || cachedOnly || durationFilter != StockBrollDurationFilter.ALL) {
                        StudioBorderlessButton(
                            text = "Reset Filters",
                            leadingIcon = AppIcons.Refresh,
                            onClick = {
                                savedOnly = false
                                cachedOnly = false
                                durationFilter = StockBrollDurationFilter.ALL
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "stock_broll_reset_filters"
                        )
                    } else {
                        StudioBorderlessButton(
                            text = "Retry",
                            leadingIcon = AppIcons.Refresh,
                            onClick = { reloadNonce++ },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "stock_broll_retry"
                        )
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 150.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 330.dp)
                    .testTag("stock_broll_grid")
            ) {
                items(items, key = { it.id }) { item ->
                    val isDownloading = activeDownloadId == item.id
                    val isCached = item.id in cachedIds
                    val isFavorite = item.id in prefs.favoriteIds
                    StockBrollResultCard(
                        item = item,
                        isCached = isCached,
                        isFavorite = isFavorite,
                        isDownloading = isDownloading,
                        progress = if (isDownloading) downloadProgress else 0f,
                        enabled = activeDownloadId == null,
                        hapticsEnabled = hapticsEnabled,
                        onToggleFavorite = {
                            val nextPrefs = StockBrollPrefsStore.toggleFavorite(prefs, item)
                            prefs = nextPrefs
                            StockBrollPrefsStore.save(context, nextPrefs)
                        },
                        onDownloadAndAdd = { stackAsOverlay ->
                            if (activeDownloadId != null) return@StockBrollResultCard
                            scope.launch {
                                activeDownloadId = item.id
                                downloadProgress = 0.05f
                                errorMessage = null
                                val localFile = OpenSourceStockVideoClient.downloadStockVideo(
                                    context = context,
                                    item = item,
                                    onProgress = { p -> downloadProgress = p }
                                )
                                activeDownloadId = null
                                if (localFile != null) {
                                    cacheRefreshNonce++
                                    onInsertDownloadedBroll(localFile, item.title, stackAsOverlay)
                                } else {
                                    errorMessage = "Could not download \"${item.title}\". Try another clip."
                                }
                            }
                        }
                    )
                }
            }
            if (errorMessage != null) {
                Text(
                    text = errorMessage.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = KimoDesign.colors.destructive
                )
            }
        }
    }
}

@Composable
private fun StockFilterChip(
    label: String,
    active: Boolean,
    testTag: String,
    useSecondaryTone: Boolean = false,
    onClick: () -> Unit
) {
    val bgColor = when {
        active && useSecondaryTone -> MaterialTheme.colorScheme.secondaryContainer
        active -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val fgColor = when {
        active && useSecondaryTone -> MaterialTheme.colorScheme.onSecondaryContainer
        active -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = bgColor,
        border = null,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = fgColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun StockBrollResultCard(
    item: StockBrollItem,
    isCached: Boolean,
    isFavorite: Boolean,
    isDownloading: Boolean,
    progress: Float,
    enabled: Boolean,
    hapticsEnabled: Boolean,
    onToggleFavorite: () -> Unit,
    onDownloadAndAdd: (stackAsOverlay: Boolean) -> Unit
) {
    val view = LocalView.current
    val ratioBadge = remember(item.width, item.height) { aspectRatioBadgeLabel(item.width, item.height) }
    val sizeLabel = remember(item.fileSizeBytes) { formatFileSizeLabel(item.fileSizeBytes) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (LocalStudioBorderless.current) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stock_broll_card_${item.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(88.dp)
                    .background(KimoDesign.colors.mediaStageBackground),
                contentAlignment = Alignment.Center
            ) {
                if (!item.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = item.thumbnailUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = MediaIcons.VideoCamera,
                        contentDescription = item.title,
                        tint = KimoDesign.colors.mediaStageOnSurface,
                        modifier = Modifier.size(28.dp)
                    )
                }

                // Source + aspect badge
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = KimoDesign.colors.mediaStageBackground.copy(alpha = 0.78f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = "${if (item.sourceLabel.contains("Archive")) "Archive" else "Commons"} • $ratioBadge",
                        style = MaterialTheme.typography.labelSmall,
                        color = KimoDesign.colors.mediaStageOnSurface,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                // Save / Bookmark toggle (48dp touch target)
                Surface(
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onToggleFavorite()
                    },
                    shape = CircleShape,
                    color = KimoDesign.colors.mediaStageBackground.copy(alpha = 0.72f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .minimumInteractiveComponentSize()
                        .testTag("stock_broll_fav_${item.id}")
                ) {
                    Box(
                        modifier = Modifier.padding(6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isFavorite) AppIcons.StarFilled else AppIcons.Star,
                            contentDescription = if (isFavorite) "Remove saved B-Roll clip" else "Save B-Roll clip",
                            tint = if (isFavorite) MaterialTheme.colorScheme.primary else KimoDesign.colors.mediaStageOnSurface,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = KimoDesign.colors.mediaStageBackground.copy(alpha = 0.78f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                ) {
                    Text(
                        text = if (isCached) "Cached • ${item.durationSec}s" else "${item.durationSec}s",
                        style = MaterialTheme.typography.labelSmall,
                        color = KimoDesign.colors.mediaStageOnSurface,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                if (isDownloading) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(KimoDesign.colors.mediaStageBackground.copy(alpha = 0.72f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 14.dp)
                        ) {
                            StudioLoadingSpinner(size = 22.dp, strokeWidth = 2.2.dp)
                            StudioProgressBar(
                                progress = progress.coerceIn(0.05f, 1f),
                                height = 4.dp,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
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
                    text = "${item.width}×${item.height} • $sizeLabel • ${item.licenseLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onDownloadAndAdd(false)
                        },
                        enabled = enabled,
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("stock_broll_add_${item.id}")
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Add,
                                contentDescription = "Add B-Roll clip",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.size(3.dp))
                            Text(
                                text = "Clip",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                    Surface(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onDownloadAndAdd(true)
                        },
                        enabled = enabled,
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = if (!LocalStudioBorderless.current) BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)) else null,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("stock_broll_pip_${item.id}")
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = EditorIcons.Layers,
                                contentDescription = "Stack B-Roll overlay",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.size(3.dp))
                            Text(
                                text = "PiP",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}
