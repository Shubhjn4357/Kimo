package com.kimo.features.upload

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kimo.R
import com.kimo.core.media.GrantedStorageFolder
import com.kimo.core.media.StagedMediaItem
import com.kimo.core.model.MediaType
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSecondaryButton
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.design.tokens.KimoSpacing
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BulkMediaUploadSheet(
    stagedItems: List<StagedMediaItem>,
    grantedFolders: List<GrantedStorageFolder>,
    activeFolderTreeUri: String?,
    folderItems: List<StagedMediaItem>,
    isScanningFolder: Boolean,
    isImportingMedia: Boolean,
    hapticsEnabled: Boolean,
    onDismiss: () -> Unit,
    onPickMultipleMediaUris: (List<Uri>) -> Unit,
    onGrantFolderTreeUri: (Uri) -> Unit,
    onSelectGrantedFolder: (String) -> Unit,
    onStageFolderItems: (List<StagedMediaItem>) -> Unit,
    onRemoveStagedItem: (String) -> Unit,
    onMoveStagedItem: (String, Int) -> Unit,
    onReorderStagedItem: (Int, Int) -> Unit,
    onClearStaged: () -> Unit,
    onConfirmUpload: (autoEditMode: Boolean) -> Unit
) {
    val view = LocalView.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var folderFilter by rememberSaveable { mutableStateOf<MediaType?>(null) }
    var selectedFolderUris by remember { mutableStateOf<Set<String>>(emptySet()) }

    val galleryBulkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris ->
        if (uris.isNotEmpty()) {
            onPickMultipleMediaUris(uris)
        }
    }

    val multiFileSafLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onPickMultipleMediaUris(uris)
        }
    }

    val folderPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            selectedFolderUris = emptySet()
            onGrantFolderTreeUri(treeUri)
        }
    }

    val filteredFolderItems = remember(folderItems, folderFilter) {
        if (folderFilter == null) folderItems else folderItems.filter { it.mediaType == folderFilter }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = KimoSpacing.md)
                .heightIn(max = 680.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.upload_sheet_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.upload_sheet_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("upload_sheet_close")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_cancel)
                    )
                }
            }

            Spacer(modifier = Modifier.height(KimoSpacing.sm))

            // 3 Play-Compliant Bulk Pickers (Zero-permission Photo Picker + SAF Multi-File + On-Demand Storage Folder)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(KimoSpacing.xs)
            ) {
                UploadSourceButton(
                    icon = Icons.Default.PhotoLibrary,
                    label = stringResource(R.string.upload_gallery_bulk),
                    sublabel = "Photo & Video",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        galleryBulkLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    },
                    modifier = Modifier.weight(1f),
                    testTag = "upload_source_gallery"
                )
                UploadSourceButton(
                    icon = Icons.Default.InsertDriveFile,
                    label = stringResource(R.string.upload_files_multi),
                    sublabel = "Multi-Select",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        multiFileSafLauncher.launch(arrayOf("video/*", "image/*", "audio/*"))
                    },
                    modifier = Modifier.weight(1f),
                    testTag = "upload_source_files"
                )
                UploadSourceButton(
                    icon = Icons.Default.CreateNewFolder,
                    label = stringResource(R.string.upload_folder_ondemand),
                    sublabel = "On-Demand",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        folderPermissionLauncher.launch(null)
                    },
                    modifier = Modifier.weight(1f),
                    testTag = "upload_source_folder"
                )
            }

            Spacer(modifier = Modifier.height(KimoSpacing.sm))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(KimoSpacing.sm),
                contentPadding = PaddingValues(bottom = KimoSpacing.sm)
            ) {
                // Custom In-App Bulk Storage Folder Browser (On-Demand SAF Permission)
                item {
                    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(KimoSpacing.xs)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "On-Demand Storage Browser",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            StudioBorderlessButton(
                                text = if (grantedFolders.isEmpty()) "Grant Folder" else "+ Folder",
                                onClick = { folderPermissionLauncher.launch(null) },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "upload_grant_folder_button"
                            )
                        }

                        if (grantedFolders.isEmpty()) {
                            Text(
                                text = "Grant access to a folder on demand to bulk-browse and multi-select raw videos, photos, and audio clips locally without broad storage permissions.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(KimoSpacing.xs)) {
                                items(grantedFolders, key = { it.treeUri }) { folder ->
                                    StudioSelectableChip(
                                        label = folder.displayName,
                                        selected = folder.treeUri == activeFolderTreeUri,
                                        onClick = {
                                            selectedFolderUris = emptySet()
                                            onSelectGrantedFolder(folder.treeUri)
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "granted_folder_${folder.displayName}"
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(KimoSpacing.xs))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(KimoSpacing.xs)
                            ) {
                                StudioSelectableChip(
                                    label = "All (${folderItems.size})",
                                    selected = folderFilter == null,
                                    onClick = { folderFilter = null },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "folder_filter_all"
                                )
                                StudioSelectableChip(
                                    label = "Videos",
                                    selected = folderFilter == MediaType.VIDEO,
                                    onClick = { folderFilter = MediaType.VIDEO },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "folder_filter_video"
                                )
                                StudioSelectableChip(
                                    label = "Images",
                                    selected = folderFilter == MediaType.IMAGE,
                                    onClick = { folderFilter = MediaType.IMAGE },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "folder_filter_image"
                                )
                                StudioSelectableChip(
                                    label = "Audio",
                                    selected = folderFilter == MediaType.AUDIO,
                                    onClick = { folderFilter = MediaType.AUDIO },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "folder_filter_audio"
                                )
                            }

                            Spacer(modifier = Modifier.height(KimoSpacing.xs))

                            if (isScanningFolder) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = KimoSpacing.sm),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(KimoSpacing.xs))
                                    Text("Scanning folder media…", style = MaterialTheme.typography.bodyMedium)
                                }
                            } else if (filteredFolderItems.isEmpty()) {
                                Text(
                                    text = "No matching video, image, or audio files found in this folder.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StudioBorderlessButton(
                                        text = if (selectedFolderUris.size == filteredFolderItems.size) {
                                            "Clear Selection"
                                        } else {
                                            "Select All (${filteredFolderItems.size})"
                                        },
                                        onClick = {
                                            selectedFolderUris = if (selectedFolderUris.size == filteredFolderItems.size) {
                                                emptySet()
                                            } else {
                                                filteredFolderItems.map { it.uriString }.toSet()
                                            }
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "folder_select_all_button"
                                    )

                                    if (selectedFolderUris.isNotEmpty()) {
                                        StudioSecondaryButton(
                                            text = "Stage ${selectedFolderUris.size}",
                                            onClick = {
                                                val chosen = filteredFolderItems.filter { it.uriString in selectedFolderUris }
                                                onStageFolderItems(chosen)
                                                selectedFolderUris = emptySet()
                                            },
                                            hapticsEnabled = hapticsEnabled,
                                            testTag = "folder_stage_selected_button"
                                        )
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    filteredFolderItems.take(40).forEach { item ->
                                        val isChecked = item.uriString in selectedFolderUris
                                        FolderBrowserItemRow(
                                            item = item,
                                            checked = isChecked,
                                            onToggle = {
                                                selectedFolderUris = if (isChecked) {
                                                    selectedFolderUris - item.uriString
                                                } else {
                                                    selectedFolderUris + item.uriString
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Staged Queue Header & Items
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val videoCount = stagedItems.count { it.mediaType == MediaType.VIDEO }
                        val imageCount = stagedItems.count { it.mediaType == MediaType.IMAGE }
                        val audioCount = stagedItems.count { it.mediaType == MediaType.AUDIO }
                        Text(
                            text = if (stagedItems.isEmpty()) {
                                "Staged Upload Queue (0)"
                            } else {
                                "Staged (${stagedItems.size}): ${videoCount}V • ${imageCount}I • ${audioCount}A"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (stagedItems.isNotEmpty()) {
                            StudioBorderlessButton(
                                text = "Clear",
                                tint = KimoPalette.ErrorCoral,
                                onClick = onClearStaged,
                                hapticsEnabled = hapticsEnabled,
                                testTag = "upload_clear_staged"
                            )
                        }
                    }
                }

                if (stagedItems.isEmpty()) {
                    item {
                        StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Select multiple photos, video clips, or audio tracks above. Long-press and drag to reorder, then choose Auto Edit or Manual Edit.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    itemsIndexed(stagedItems, key = { _, item -> item.id }) { index, item ->
                        StagedQueueRow(
                            item = item,
                            index = index,
                            totalCount = stagedItems.size,
                            hapticsEnabled = hapticsEnabled,
                            onMoveUp = { onMoveStagedItem(item.id, -1) },
                            onMoveDown = { onMoveStagedItem(item.id, 1) },
                            onDragReorder = { toIdx -> onReorderStagedItem(index, toIdx) },
                            onRemove = { onRemoveStagedItem(item.id) }
                        )
                    }
                }
            }

            if (isImportingMedia) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = KimoSpacing.xs),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(KimoSpacing.xs))
                    Text("Inspecting selected media…", style = MaterialTheme.typography.bodyMedium)
                }
            }

            // Dual Bottom Action: Manual Edit vs Auto Edit
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = KimoSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
            ) {
                StudioSecondaryButton(
                    text = stringResource(R.string.upload_action_manual_edit),
                    leadingIcon = Icons.Default.Tune,
                    onClick = {
                        if (stagedItems.isNotEmpty() && !isImportingMedia) {
                            KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                            onConfirmUpload(false)
                        }
                    },
                    modifier = Modifier.weight(1f),
                    testTag = "upload_confirm_manual_edit"
                )
                StudioPrimaryPillButton(
                    text = stringResource(R.string.upload_action_auto_edit),
                    leadingIcon = Icons.Default.AutoAwesome,
                    enabled = stagedItems.isNotEmpty() && !isImportingMedia,
                    onClick = {
                        KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                        onConfirmUpload(true)
                    },
                    modifier = Modifier.weight(1.2f),
                    testTag = "upload_confirm_auto_edit"
                )
            }
        }
    }
}

@Composable
private fun UploadSourceButton(
    icon: ImageVector,
    label: String,
    sublabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = modifier.testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = KimoSpacing.xs, vertical = KimoSpacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sublabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun FolderBrowserItemRow(
    item: StagedMediaItem,
    checked: Boolean,
    onToggle: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (checked) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(
            1.dp,
            if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onToggle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = KimoSpacing.xs, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MediaThumbnailBadge(item = item)
            Spacer(modifier = Modifier.width(KimoSpacing.xs))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.mediaType.name} • ${formatFileSize(item.sizeBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = if (checked) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                contentDescription = if (checked) "Selected" else "Not selected",
                tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StagedQueueRow(
    item: StagedMediaItem,
    index: Int,
    totalCount: Int,
    hapticsEnabled: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDragReorder: (Int) -> Unit,
    onRemove: () -> Unit
) {
    val view = LocalView.current
    val rowHeightPx = with(LocalDensity.current) { 64.dp.toPx() }
    var dragOffsetY by remember(item.id, index) { mutableFloatStateOf(0f) }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
        modifier = Modifier
            .fillMaxWidth()
            .offset { IntOffset(0, dragOffsetY.roundToInt()) }
            .pointerInput(item.id, index, totalCount) {
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        KimoHaptics.performDragStart(view, hapticsEnabled)
                        dragOffsetY = 0f
                    },
                    onDragEnd = {
                        val shift = (dragOffsetY / rowHeightPx).roundToInt()
                        val target = (index + shift).coerceIn(0, (totalCount - 1).coerceAtLeast(0))
                        dragOffsetY = 0f
                        if (target != index) {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onDragReorder(target)
                        }
                    },
                    onDragCancel = { dragOffsetY = 0f },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragOffsetY += dragAmount.y
                    }
                )
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = KimoSpacing.xs, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.DragIndicator,
                contentDescription = "Drag to reorder",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            MediaThumbnailBadge(item = item)
            Spacer(modifier = Modifier.width(KimoSpacing.xs))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val durText = item.durationUs?.let { formatDurationUs(it) } ?: if (item.mediaType == MediaType.IMAGE) "Photo" else "Media"
                Text(
                    text = "${item.mediaType.name} • $durText",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }
            IconButton(onClick = onMoveUp) {
                Icon(Icons.Default.ArrowUpward, contentDescription = "Move earlier", modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onMoveDown) {
                Icon(Icons.Default.ArrowDownward, contentDescription = "Move later", modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Default.Close, contentDescription = "Remove", tint = KimoPalette.ErrorCoral, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun MediaThumbnailBadge(item: StagedMediaItem) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center
    ) {
        if (item.mediaType == MediaType.IMAGE) {
            AsyncImage(
                model = Uri.parse(item.uriString),
                contentDescription = item.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
        } else {
            val icon = if (item.mediaType == MediaType.VIDEO) Icons.Default.Videocam else Icons.Default.AudioFile
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        Surface(
            shape = CircleShape,
            color = KimoPalette.StudioVoid.copy(alpha = 0.78f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(2.dp)
        ) {
            val badgeIcon = when (item.mediaType) {
                MediaType.VIDEO -> Icons.Default.Videocam
                MediaType.IMAGE -> Icons.Default.Image
                MediaType.AUDIO -> Icons.Default.AudioFile
            }
            Icon(
                imageVector = badgeIcon,
                contentDescription = null,
                tint = KimoPalette.IceCyan,
                modifier = Modifier
                    .padding(2.dp)
                    .size(10.dp)
            )
        }
    }
}

private fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "File"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) String.format("%.1f MB", mb) else "${(bytes / 1024L).coerceAtLeast(1L)} KB"
}

private fun formatDurationUs(durationUs: Long): String {
    val totalSec = (durationUs / 1_000_000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format("%d:%02d", mins, secs)
}
