package com.kimo.features.studio

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import coil.compose.AsyncImage
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.design.components.StudioAlertDialog
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSecondaryButton
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
import com.kimo.features.MediaLibraryState
import com.kimo.features.PreviewSelectionState
import com.kimo.features.SelectedMediaState
import java.io.File
import kotlinx.coroutines.delay

import com.kimo.core.media.LocalStickerGraphicPack
import com.kimo.design.components.StudioExpressiveButtonGroup

private enum class MediaSortMode(val label: String) {
    RECENT("Recent"),
    NAME("Name"),
    TYPE("Type")
}

@Composable
fun StudioMediaLibraryDrawer(
    project: EditorProject,
    mediaLibraryState: MediaLibraryState,
    selectedMediaState: SelectedMediaState,
    previewSelectionState: PreviewSelectionState,
    selectedTimelineClip: EditorClip?,
    thumbnailsByAssetId: Map<String, List<String>>,
    hapticsEnabled: Boolean,
    onImportUrisToLibrary: (List<Uri>) -> Unit,
    onToggleSelectAsset: (String) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onPreviewAsset: (String?) -> Unit,
    onAddSelectedToTimeline: (stackAsNewLayer: Boolean) -> Unit,
    onReplaceSelectedClip: (assetId: String) -> Unit,
    onRemoveAssets: (assetIds: Set<String>, alsoRemoveClips: Boolean) -> Unit,
    onAddStickerGraphic: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val view = LocalView.current
    val selectedIds = selectedMediaState.selectedAssetIds
    val timelineUsedAssetIds = remember(project.tracks) {
        project.tracks.flatMap { it.clips }.map { it.assetId }.toSet()
    }
    var pendingLinkedDeleteIds by remember { mutableStateOf<Set<String>?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf(MediaSortMode.RECENT) }
    var isGridView by remember { mutableStateOf(true) }

    val filteredAssets = remember(mediaLibraryState.assets, searchQuery, sortMode) {
        val q = searchQuery.trim().lowercase()
        val matched = if (q.isEmpty()) {
            mediaLibraryState.assets
        } else {
            mediaLibraryState.assets.filter {
                it.displayName.lowercase().contains(q) || it.mediaType.name.lowercase().contains(q)
            }
        }
        when (sortMode) {
            MediaSortMode.RECENT -> matched.reversed()
            MediaSortMode.NAME -> matched.sortedBy { it.displayName.lowercase() }
            MediaSortMode.TYPE -> matched.sortedBy { it.mediaType.ordinal }
        }
    }

    val visualPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onImportUrisToLibrary(uris)
        }
    }

    val filesPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onImportUrisToLibrary(uris)
        }
    }

    StudioBottomDrawer(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Project Media (${mediaLibraryState.assets.size})",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (selectedIds.isEmpty()) {
                            "Tap media to select, preview, or place onto your timeline."
                        } else {
                            "${selectedIds.size} selected • Choose Preview, Add, or Replace"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (mediaLibraryState.isImporting) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(22.dp),
                        strokeWidth = 2.dp
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("media_library_close")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close media library",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(KimoSpacing.sm))

            // Top action bar: Import to Library + Select All + Clear
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioPrimaryPillButton(
                    text = "Import Media",
                    leadingIcon = Icons.Default.AddPhotoAlternate,
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        runCatching {
                            visualPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        }.onFailure {
                            runCatching {
                                filesPickerLauncher.launch(arrayOf("video/*", "image/*", "audio/*"))
                            }
                        }
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "media_library_import_button"
                )
                StudioBorderlessButton(
                    text = "Files",
                    leadingIcon = Icons.Default.AudioFile,
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        runCatching {
                            filesPickerLauncher.launch(arrayOf("video/*", "image/*", "audio/*"))
                        }
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "media_library_import_files_button"
                )
                Spacer(modifier = Modifier.weight(1f))
                if (mediaLibraryState.assets.isNotEmpty()) {
                    if (selectedIds.size < mediaLibraryState.assets.size) {
                        StudioBorderlessButton(
                            text = "All",
                            leadingIcon = Icons.Default.SelectAll,
                            onClick = onSelectAll,
                            hapticsEnabled = hapticsEnabled,
                            testTag = "media_library_select_all"
                        )
                    }
                    if (selectedIds.isNotEmpty()) {
                        StudioBorderlessButton(
                            text = "Clear",
                            onClick = onClearSelection,
                            hapticsEnabled = hapticsEnabled,
                            testTag = "media_library_clear_selection"
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(KimoSpacing.sm))

            // Search + Sort + Grid/List Controls
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search videos, images, audio…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("media_library_search_input")
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioExpressiveButtonGroup(
                    items = MediaSortMode.entries,
                    selectedItem = sortMode,
                    labelFor = { it.label },
                    onSelect = { sortMode = it },
                    hapticsEnabled = hapticsEnabled,
                    testTagPrefix = "media_library_sort",
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        isGridView = !isGridView
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("media_library_view_toggle")
                ) {
                    Icon(
                        imageVector = if (isGridView) Icons.Default.ViewAgenda else Icons.Default.GridView,
                        contentDescription = if (isGridView) "Switch to list view" else "Switch to grid view",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Quick Offline Graphics / Stickers Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LocalStickerGraphicPack.builtInGraphics.forEach { gfx ->
                    StudioBorderlessButton(
                        text = "+ ${gfx.title}",
                        onClick = {
                            onAddStickerGraphic(gfx.id)
                            onDismiss()
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "media_library_graphic_${gfx.id}"
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            if (filteredAssets.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = KimoSpacing.md)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Videocam,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = if (mediaLibraryState.assets.isEmpty()) {
                                "No media in project library yet"
                            } else {
                                "No matching media for \"$searchQuery\""
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Imported videos, photos, and audio stay organized here so you decide when and where to place them.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else if (isGridView) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 144.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(min = 160.dp, max = 310.dp)
                        .testTag("media_library_grid")
                ) {
                    items(
                        items = filteredAssets,
                        key = { it.id }
                    ) { asset ->
                        val isSelected = asset.id in selectedIds
                        val inTimeline = asset.id in timelineUsedAssetIds
                        MediaLibraryAssetCard(
                            asset = asset,
                            thumbnailPath = thumbnailsByAssetId[asset.id]?.firstOrNull(),
                            isSelected = isSelected,
                            inTimeline = inTimeline,
                            hapticsEnabled = hapticsEnabled,
                            onToggleSelect = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onToggleSelectAsset(asset.id)
                            },
                            onPreviewClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onPreviewAsset(asset.id)
                            }
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(min = 160.dp, max = 310.dp)
                        .testTag("media_library_list")
                ) {
                    items(
                        items = filteredAssets,
                        key = { it.id }
                    ) { asset ->
                        val isSelected = asset.id in selectedIds
                        val inTimeline = asset.id in timelineUsedAssetIds
                        MediaLibraryAssetCard(
                            asset = asset,
                            thumbnailPath = thumbnailsByAssetId[asset.id]?.firstOrNull(),
                            isSelected = isSelected,
                            inTimeline = inTimeline,
                            hapticsEnabled = hapticsEnabled,
                            onToggleSelect = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onToggleSelectAsset(asset.id)
                            },
                            onPreviewClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onPreviewAsset(asset.id)
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(KimoSpacing.sm))

            // Explicit Selection Action Bar
            val hasSelection = selectedIds.isNotEmpty()
            val singleSelectedAsset = if (selectedIds.size == 1) {
                mediaLibraryState.assets.firstOrNull { it.id == selectedIds.first() }
            } else null

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioPrimaryPillButton(
                    text = if (selectedIds.size > 1) "Add ${selectedIds.size} to Timeline" else "Add to Timeline",
                    leadingIcon = Icons.Default.Add,
                    enabled = hasSelection,
                    onClick = {
                        onAddSelectedToTimeline(false)
                        onDismiss()
                    },
                    hapticsEnabled = hapticsEnabled,
                    modifier = Modifier.weight(1f),
                    testTag = "media_library_add_timeline_button"
                )
                StudioSecondaryButton(
                    text = "Stack",
                    leadingIcon = Icons.Default.Layers,
                    enabled = selectedIds.isNotEmpty() && mediaLibraryState.assets.any {
                        it.id in selectedIds && it.mediaType != MediaType.AUDIO
                    },
                    onClick = {
                        onAddSelectedToTimeline(true)
                        onDismiss()
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "media_library_stack_button"
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioBorderlessButton(
                    text = "Preview",
                    leadingIcon = Icons.Default.PlayCircleOutline,
                    enabled = singleSelectedAsset != null,
                    onClick = { singleSelectedAsset?.let { onPreviewAsset(it.id) } },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "media_library_preview_selected_button"
                )
                StudioBorderlessButton(
                    text = if (selectedTimelineClip != null) "Replace Selected Clip" else "Replace Clip",
                    leadingIcon = Icons.Default.FindReplace,
                    enabled = singleSelectedAsset != null && selectedTimelineClip != null,
                    onClick = {
                        singleSelectedAsset?.let {
                            onReplaceSelectedClip(it.id)
                            onDismiss()
                        }
                    },
                    hapticsEnabled = hapticsEnabled,
                    modifier = Modifier.weight(1f),
                    testTag = "media_library_replace_clip_button"
                )
                StudioBorderlessButton(
                    text = "Remove",
                    leadingIcon = Icons.Default.DeleteOutline,
                    tint = KimoDesign.colors.destructive,
                    enabled = hasSelection,
                    onClick = {
                        val anyInTimeline = selectedIds.any { it in timelineUsedAssetIds }
                        if (anyInTimeline) {
                            pendingLinkedDeleteIds = selectedIds
                        } else {
                            onRemoveAssets(selectedIds, false)
                        }
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "media_library_remove_button"
                )
            }
            Spacer(modifier = Modifier.height(KimoSpacing.sm))
        }
    }

    // Confirmation when removing media referenced on timeline
    pendingLinkedDeleteIds?.let { idsToDelete ->
        StudioAlertDialog(
            title = "Remove Media From Project?",
            body = "Some selected media files are used on your timeline. Removing them will also delete their clips from unlocked timeline tracks.",
            confirmLabel = "Remove Everywhere",
            dismissLabel = "Cancel",
            onConfirm = {
                onRemoveAssets(idsToDelete, true)
                pendingLinkedDeleteIds = null
            },
            onDismiss = { pendingLinkedDeleteIds = null },
            hapticsEnabled = hapticsEnabled
        ) {}
    }

    // Isolated Library Media Preview Modal (does NOT add to timeline!)
    val previewAsset = remember(previewSelectionState, mediaLibraryState.assets) {
        previewSelectionState.assetId?.let { id ->
            mediaLibraryState.assets.firstOrNull { it.id == id }
        }
    }
    if (previewSelectionState.isPreviewingLibraryMedia && previewAsset != null) {
        IsolatedLibraryMediaPreviewDialog(
            asset = previewAsset,
            thumbnailPath = thumbnailsByAssetId[previewAsset.id]?.firstOrNull(),
            hapticsEnabled = hapticsEnabled,
            onAddToTimeline = {
                onAddSelectedToTimeline(false)
                onPreviewAsset(null)
                onDismiss()
            },
            onDismiss = { onPreviewAsset(null) }
        )
    }
}

@Composable
private fun MediaLibraryAssetCard(
    asset: MediaAsset,
    thumbnailPath: String?,
    isSelected: Boolean,
    inTimeline: Boolean,
    hapticsEnabled: Boolean,
    onToggleSelect: () -> Unit,
    onPreviewClick: () -> Unit
) {
    val model: Any? = remember(asset.id, asset.localPath, thumbnailPath, asset.uri) {
        when (asset.mediaType) {
            MediaType.AUDIO -> null
            MediaType.IMAGE -> asset.localPath?.let { File(it) }?.takeIf { it.exists() }
                ?: thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
                ?: Uri.parse(asset.uri)
            MediaType.VIDEO -> thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
        }
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleSelect)
            .testTag("media_library_item_${asset.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
                    .background(KimoDesign.colors.mediaStageBackground),
                contentAlignment = Alignment.Center
            ) {
                if (model != null) {
                    AsyncImage(
                        model = model,
                        contentDescription = asset.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = when (asset.mediaType) {
                            MediaType.AUDIO -> Icons.Default.AudioFile
                            MediaType.IMAGE -> Icons.Default.Image
                            MediaType.VIDEO -> Icons.Default.Videocam
                        },
                        contentDescription = asset.displayName,
                        tint = KimoDesign.colors.mediaStageOnSurface,
                        modifier = Modifier.size(28.dp)
                    )
                }

                // Selection indicator top-start
                Surface(
                    shape = CircleShape,
                    color = KimoDesign.colors.mediaStageBackground.copy(alpha = 0.72f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .size(24.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                            contentDescription = if (isSelected) "Selected" else "Not selected",
                            tint = if (isSelected) MaterialTheme.colorScheme.primary else KimoDesign.colors.mediaStageOnSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Standalone Preview button top-end (48dp touch area)
                IconButton(
                    onClick = onPreviewClick,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .minimumInteractiveComponentSize()
                        .testTag("media_library_preview_${asset.id}")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = KimoDesign.colors.mediaStageBackground.copy(alpha = 0.75f),
                        modifier = Modifier.size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "Preview ${asset.displayName}",
                                tint = KimoDesign.colors.mediaStageOnSurface,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // Duration / Status Pill bottom-end
                val durLabel = asset.durationUs?.let { us ->
                    val s = (us / 1_000_000L).coerceAtLeast(0L)
                    String.format("%d:%02d", s / 60L, s % 60L)
                } ?: if (asset.mediaType == MediaType.IMAGE) "IMG" else ""
                if (durLabel.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = KimoDesign.colors.mediaStageBackground.copy(alpha = 0.78f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = durLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = KimoDesign.colors.mediaStageOnSurface,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Text(
                    text = asset.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (inTimeline) "In timeline" else "Library only",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (inTimeline) KimoDesign.colors.success else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (asset.width != null && asset.height != null) {
                        Text(
                            text = "${asset.width}×${asset.height}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun IsolatedLibraryMediaPreviewDialog(
    asset: MediaAsset,
    thumbnailPath: String?,
    hapticsEnabled: Boolean,
    onAddToTimeline: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val mediaUri = remember(asset.id, asset.localPath, asset.uri) {
        val localFile = asset.localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        localFile?.let { Uri.fromFile(it) } ?: Uri.parse(asset.uri)
    }

    val previewPlayer = remember(asset.id, asset.mediaType) {
        if (asset.mediaType == MediaType.VIDEO || asset.mediaType == MediaType.AUDIO) {
            runCatching {
                ExoPlayer.Builder(context).build().apply {
                    setMediaItem(MediaItem.fromUri(mediaUri))
                    prepare()
                    playWhenReady = true
                }
            }.getOrNull()
        } else {
            null
        }
    }
    var isPlaying by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf((asset.durationUs ?: 0L) / 1000L) }

    DisposableEffect(previewPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        previewPlayer?.addListener(listener)
        onDispose {
            previewPlayer?.removeListener(listener)
            previewPlayer?.release()
        }
    }

    LaunchedEffect(previewPlayer, isPlaying) {
        while (previewPlayer != null) {
            positionMs = previewPlayer.currentPosition.coerceAtLeast(0L)
            val d = previewPlayer.duration
            if (d > 0L) durationMs = d
            delay(100L)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .testTag("isolated_media_preview_dialog")
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = asset.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Preview Only • Not added to timeline",
                            style = MaterialTheme.typography.labelSmall,
                            color = KimoDesign.colors.info
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close preview",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 10f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(KimoDesign.colors.mediaStageBackground),
                    contentAlignment = Alignment.Center
                ) {
                    when (asset.mediaType) {
                        MediaType.VIDEO -> {
                            if (previewPlayer != null) {
                                PlayerSurface(
                                    player = previewPlayer,
                                    surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        MediaType.IMAGE -> {
                            val imgModel: Any? = asset.localPath?.let { File(it) }?.takeIf { it.exists() }
                                ?: thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
                                ?: mediaUri
                            AsyncImage(
                                model = imgModel,
                                contentDescription = asset.displayName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        MediaType.AUDIO -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AudioFile,
                                    contentDescription = asset.displayName,
                                    tint = KimoDesign.colors.trackAudio,
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = "${positionMs / 1000L}s / ${(durationMs / 1000L).coerceAtLeast(1L)}s",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = KimoDesign.colors.mediaStageOnSurface
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (previewPlayer != null) {
                        StudioSecondaryButton(
                            text = if (isPlaying) "Pause" else "Play",
                            leadingIcon = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            onClick = {
                                if (previewPlayer.isPlaying) {
                                    previewPlayer.pause()
                                } else {
                                    if (previewPlayer.playbackState == Player.STATE_ENDED) {
                                        previewPlayer.seekTo(0L)
                                    }
                                    previewPlayer.play()
                                }
                            },
                            hapticsEnabled = hapticsEnabled
                        )
                    }
                    StudioPrimaryPillButton(
                        text = "Add to Timeline",
                        leadingIcon = Icons.Default.Add,
                        onClick = onAddToTimeline,
                        hapticsEnabled = hapticsEnabled,
                        modifier = Modifier.weight(1f),
                        testTag = "preview_dialog_add_to_timeline"
                    )
                }
            }
        }
    }
}
