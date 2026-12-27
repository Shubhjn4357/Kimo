package com.kimo.features.studio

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
import androidx.compose.foundation.shape.RoundedCornerShape
import com.kimo.design.components.LocalStudioBorderless
import com.kimo.design.components.StudioLoadingSpinner
import com.kimo.design.components.StudioProgressBar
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
import androidx.compose.ui.draw.clip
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
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/**
 * 100% Free, Zero-Key Stock B-Roll browser inside Studio Media Library.
 * Powered by Internet Archive Movies & Wikimedia Commons Video APIs.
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

    var selectedTopic by rememberSaveable { mutableStateOf(StockBrollTopic.FEATURED) }
    var items by remember { mutableStateOf<List<StockBrollItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var activeDownloadId by remember { mutableStateOf<String?>(null) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var reloadNonce by remember { mutableStateOf(0) }

    LaunchedEffect(searchQuery, selectedTopic, reloadNonce) {
        if (searchQuery.isNotBlank()) delay(260L)
        isLoading = true
        errorMessage = null
        val results = OpenSourceStockVideoClient.searchStockVideos(
            context = context,
            query = searchQuery,
            topic = selectedTopic
        )
        items = results
        isLoading = false
        if (results.isEmpty()) {
            errorMessage = "No free B-Roll clips matched right now. Check connection or try another keyword."
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_stock_broll_browser"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Topic filter chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StockBrollTopic.entries.forEach { topic ->
                val active = selectedTopic == topic
                Surface(
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        selectedTopic = topic
                    },
                    shape = RoundedCornerShape(50),
                    color = if (active) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    border = if (active) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                    } else if (!LocalStudioBorderless.current) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    } else {
                        null
                    },
                    modifier = Modifier.testTag("stock_broll_topic_${topic.name.lowercase()}")
                ) {
                    Text(
                        text = topic.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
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
                        text = errorMessage ?: "No B-Roll clips found.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StudioBorderlessButton(
                        text = "Retry",
                        leadingIcon = AppIcons.Refresh,
                        onClick = { reloadNonce++ },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "stock_broll_retry"
                    )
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
                    val isCached = remember(item.id) {
                        OpenSourceStockVideoClient.isCachedLocally(context, item) != null
                    }
                    StockBrollResultCard(
                        item = item,
                        isCached = isCached,
                        isDownloading = isDownloading,
                        progress = if (isDownloading) downloadProgress else 0f,
                        enabled = activeDownloadId == null,
                        hapticsEnabled = hapticsEnabled,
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
private fun StockBrollResultCard(
    item: StockBrollItem,
    isCached: Boolean,
    isDownloading: Boolean,
    progress: Float,
    enabled: Boolean,
    hapticsEnabled: Boolean,
    onDownloadAndAdd: (stackAsOverlay: Boolean) -> Unit
) {
    val view = LocalView.current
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

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = KimoDesign.colors.mediaStageBackground.copy(alpha = 0.78f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = if (item.sourceLabel.contains("Archive")) "Archive" else "Commons",
                        style = MaterialTheme.typography.labelSmall,
                        color = KimoDesign.colors.mediaStageOnSurface,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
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
                    text = "${item.width}×${item.height} • Free",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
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
