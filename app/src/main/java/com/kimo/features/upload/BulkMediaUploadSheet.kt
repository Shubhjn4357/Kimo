package com.kimo.features.upload
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.MediaIcons

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kimo.R
import com.kimo.core.media.AutoClipPipelineEngine
import com.kimo.core.media.GrantedStorageFolder
import com.kimo.core.media.StagedMediaItem
import com.kimo.core.media.UploadActionMode
import com.kimo.core.media.UploadProcessingState
import com.kimo.core.model.MediaType
import com.kimo.design.components.GlassMaterialVariant
import com.kimo.design.components.LiquidGlassChip
import com.kimo.design.components.LiquidGlassSpec
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioProgressBar
import com.kimo.design.components.StudioSecondaryButton
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.components.kimoLiquidGlassSurface
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import coil.request.ImageRequest
import java.io.File
import kotlin.math.roundToInt

@Composable
fun BulkMediaUploadSheet(
    stagedItems: List<StagedMediaItem>,
    processingState: UploadProcessingState,
    hapticsEnabled: Boolean,
    onDismiss: () -> Unit,
    onPickMultipleMediaUris: (List<Uri>) -> Unit,
    onRemoveStagedItem: (String) -> Unit,
    onReorderStagedItem: (fromIndex: Int, toIndex: Int) -> Unit = { _, _ -> },
    onClearStaged: () -> Unit,
    onConfirmUpload: (autoEditMode: Boolean) -> Unit,
    onCancelProcessing: () -> Unit,
    grantedFolders: List<GrantedStorageFolder> = emptyList(),
    activeFolderTreeUri: String? = null,
    folderMediaItems: List<StagedMediaItem> = emptyList(),
    isScanningFolder: Boolean = false,
    onFolderPermissionGranted: (Uri) -> Unit = {},
    onSelectGrantedFolder: (String) -> Unit = {},
    onStageFolderItems: (List<StagedMediaItem>) -> Unit = {}
) {
    val view = LocalView.current
    val context = LocalContext.current
    val isProcessing = processingState is UploadProcessingState.Processing

    // Two-tap removal state: 1st tap on an item reveals its hidden trash button; 2nd tap on trash deletes it.
    var armedDeleteUri by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(stagedItems) {
        if (armedDeleteUri != null && stagedItems.none { it.uriString == armedDeleteUri }) {
            armedDeleteUri = null
        }
    }

    var pickerErrorMessage by remember { mutableStateOf<String?>(null) }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        pickerErrorMessage = null
        if (uris.isNotEmpty()) {
            armedDeleteUri = null
            onPickMultipleMediaUris(uris)
        }
    }

    val audioAndFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        pickerErrorMessage = null
        if (uris.isNotEmpty()) {
            armedDeleteUri = null
            uris.forEach { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }
            onPickMultipleMediaUris(uris)
        }
    }

    val folderTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        pickerErrorMessage = null
        if (treeUri != null) {
            armedDeleteUri = null
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            onFolderPermissionGranted(treeUri)
        }
    }

    val fallbackContentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        pickerErrorMessage = null
        if (uris.isNotEmpty()) {
            armedDeleteUri = null
            onPickMultipleMediaUris(uris)
        }
    }

    fun launchSafeVisualPicker() {
        pickerErrorMessage = null
        val launched = runCatching {
            mediaPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
            )
            true
        }.getOrElse {
            runCatching {
                audioAndFilesLauncher.launch(arrayOf("image/*", "video/*"))
                true
            }.getOrElse {
                runCatching {
                    fallbackContentLauncher.launch("*/*")
                    true
                }.getOrDefault(false)
            }
        }
        if (!launched) {
            pickerErrorMessage = "No compatible media picker found on this device."
        }
    }

    fun launchSafeFilesPicker() {
        pickerErrorMessage = null
        val launched = runCatching {
            audioAndFilesLauncher.launch(arrayOf("video/*", "image/*", "audio/*"))
            true
        }.getOrElse {
            runCatching {
                fallbackContentLauncher.launch("*/*")
                true
            }.getOrDefault(false)
        }
        if (!launched) {
            pickerErrorMessage = "No compatible file browser found on this device."
        }
    }

    fun launchSafeFolderTreePicker() {
        pickerErrorMessage = null
        val launched = runCatching {
            folderTreeLauncher.launch(null)
            true
        }.getOrElse {
            launchSafeFilesPicker()
            true
        }
        if (!launched) {
            pickerErrorMessage = "No external folder or USB document provider available."
        }
    }

    StudioBottomDrawer(
        onDismiss = {
            if (!isProcessing) onDismiss()
        },
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = KimoSpacing.md)
        ) {
            // Minimal, clean sheet header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Upload Media",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (stagedItems.isEmpty()) {
                            "Import from Google Photos, Google Drive, Downloads, SD cards, or USB drives"
                        } else {
                            "${stagedItems.size} file${if (stagedItems.size == 1) "" else "s"} ready • Import directly or auto-clip"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = {
                        if (isProcessing) onCancelProcessing() else onDismiss()
                    },
                    modifier = Modifier.testTag("upload_sheet_close")
                ) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = stringResource(R.string.action_cancel),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(KimoSpacing.md))

            if (processingState is UploadProcessingState.Processing) {
                UploadProcessingProgressCard(
                    state = processingState,
                    hapticsEnabled = hapticsEnabled,
                    onCancel = onCancelProcessing
                )
            } else {
                // Single centered dashed-border dropzone card
                DashedUploadDropCard(
                    hasSelectedItems = stagedItems.isNotEmpty(),
                    onOpenMediaPicker = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        armedDeleteUri = null
                        launchSafeVisualPicker()
                    },
                    onOpenFilesPicker = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        armedDeleteUri = null
                        launchSafeFilesPicker()
                    }
                )

                Spacer(modifier = Modifier.height(KimoSpacing.sm))

                // Quick multi-source Liquid Glass pills (Google Photos, Google Drive & Downloads, SD Card & USB)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    UploadSourceGlassPill(
                        label = "Google Photos & Gallery",
                        icon = MediaIcons.Gallery,
                        highlighted = true,
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            armedDeleteUri = null
                            launchSafeVisualPicker()
                        },
                        testTag = "upload_source_photos"
                    )
                    UploadSourceGlassPill(
                        label = "Drive, Files & Downloads",
                        icon = MediaIcons.CloudUpload,
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            armedDeleteUri = null
                            launchSafeFilesPicker()
                        },
                        testTag = "upload_source_drive_files"
                    )
                    UploadSourceGlassPill(
                        label = "SD Card & USB Drives",
                        icon = MediaIcons.Document,
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            armedDeleteUri = null
                            launchSafeFolderTreePicker()
                        },
                        testTag = "upload_source_sd_usb"
                    )
                }

                // Connected External Folders / SD Cards / USB Drives strip
                if (grantedFolders.isNotEmpty() || isScanningFolder) {
                    Spacer(modifier = Modifier.height(KimoSpacing.sm))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        grantedFolders.forEach { folder ->
                            val isSelectedFolder = folder.treeUri == activeFolderTreeUri
                            LiquidGlassChip(
                                label = folder.displayName,
                                selected = isSelectedFolder,
                                onClick = {
                                    armedDeleteUri = null
                                    onSelectGrantedFolder(folder.treeUri)
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "upload_granted_folder_${folder.displayName}"
                            )
                        }
                        if (isScanningFolder) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        }
                    }

                    if (folderMediaItems.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${folderMediaItems.size} media files in folder",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            StudioBorderlessButton(
                                text = "Stage All",
                                leadingIcon = AppIcons.Add,
                                selected = true,
                                onClick = {
                                    armedDeleteUri = null
                                    onStageFolderItems(folderMediaItems)
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "upload_stage_all_folder"
                            )
                        }
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 4.dp)
                        ) {
                            items(folderMediaItems, key = { it.uriString }) { folderItem ->
                                val alreadyStaged = stagedItems.any { it.uriString == folderItem.uriString }
                                LiquidGlassChip(
                                    label = folderItem.displayName,
                                    selected = alreadyStaged,
                                    onClick = {
                                        if (!alreadyStaged) {
                                            onStageFolderItems(listOf(folderItem))
                                        }
                                    },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "upload_folder_item_${folderItem.id}"
                                )
                            }
                        }
                    }
                }

                // Feedback banner if user cancelled or hit an error
                if (pickerErrorMessage != null) {
                    Spacer(modifier = Modifier.height(KimoSpacing.sm))
                    Text(
                        text = pickerErrorMessage.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                } else if (processingState is UploadProcessingState.Cancelled) {
                    Spacer(modifier = Modifier.height(KimoSpacing.sm))
                    Text(
                        text = processingState.message,
                        style = MaterialTheme.typography.labelMedium,
                        color = KimoDesign.colors.warning,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                } else if (processingState is UploadProcessingState.Error) {
                    Spacer(modifier = Modifier.height(KimoSpacing.sm))
                    Text(
                        text = processingState.message,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }

                // Dynamic single-row horizontal swipeable selected media strip
                AnimatedVisibility(visible = stagedItems.isNotEmpty()) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(modifier = Modifier.height(KimoSpacing.md))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Selected (${stagedItems.size}) • Tap to remove • Hold & drag to reorder",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            StudioBorderlessButton(
                                text = "Clear",
                                tint = MaterialTheme.colorScheme.error,
                                onClick = {
                                    armedDeleteUri = null
                                    onClearStaged()
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "upload_clear_all"
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("upload_staged_carousel"),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(end = 8.dp)
                        ) {
                            itemsIndexed(
                                items = stagedItems,
                                key = { _, item -> item.uriString }
                            ) { index, item ->
                                val isArmed = armedDeleteUri == item.uriString
                                StagedCarouselItemCard(
                                    item = item,
                                    index = index,
                                    totalCount = stagedItems.size,
                                    showTrashOverlay = isArmed,
                                    hapticsEnabled = hapticsEnabled,
                                    onTapCard = {
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        armedDeleteUri = if (isArmed) null else item.uriString
                                    },
                                    onConfirmDelete = {
                                        KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                                        armedDeleteUri = null
                                        onRemoveStagedItem(item.uriString)
                                    },
                                    onReorder = { fromIdx, toIdx ->
                                        armedDeleteUri = null
                                        onReorderStagedItem(fromIdx, toIdx)
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(KimoSpacing.lg))

                // 2 Clear Action Modes: Direct Import vs Clip Video Auto-Pipeline
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
                ) {
                    StudioSecondaryButton(
                        text = "Import",
                        leadingIcon = MediaIcons.Download,
                        enabled = stagedItems.isNotEmpty(),
                        onClick = {
                            armedDeleteUri = null
                            onConfirmUpload(false)
                        },
                        hapticsEnabled = hapticsEnabled,
                        modifier = Modifier.weight(1f),
                        testTag = "upload_confirm_import"
                    )
                    StudioPrimaryPillButton(
                        text = "Clip Video",
                        leadingIcon = AppIcons.Sparkle,
                        enabled = stagedItems.isNotEmpty(),
                        onClick = {
                            armedDeleteUri = null
                            onConfirmUpload(true)
                        },
                        hapticsEnabled = hapticsEnabled,
                        modifier = Modifier.weight(1f),
                        testTag = "upload_confirm_clip_video"
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Import adds raw clips directly • Clip Video auto-edits effects, noise clean & subtitles into an editable timeline",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun DashedUploadDropCard(
    hasSelectedItems: Boolean,
    onOpenMediaPicker: () -> Unit,
    onOpenFilesPicker: () -> Unit
) {
    val borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
    val fillColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    val cardHeight = if (hasSelectedItems) 142.dp else 188.dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(cardHeight)
            .kimoLiquidGlassSurface(
                spec = LiquidGlassSpec(
                    variant = GlassMaterialVariant.SUBTLE,
                    cornerRadius = 22.dp,
                    tintColor = fillColor
                ),
                shape = RoundedCornerShape(22.dp)
            )
            .drawBehind {
                val strokeWidth = 1.8.dp.toPx()
                val dash = PathEffect.dashPathEffect(floatArrayOf(18f, 12f), 0f)
                drawRoundRect(
                    color = borderColor,
                    cornerRadius = CornerRadius(22.dp.toPx(), 22.dp.toPx()),
                    style = Stroke(width = strokeWidth, pathEffect = dash)
                )
            }
            .clickable(onClick = onOpenMediaPicker)
            .testTag("upload_dropzone_card"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = KimoSpacing.md)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = MediaIcons.CloudUpload,
                        contentDescription = "Upload media",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = if (hasSelectedItems) "Tap to Add More Media" else "Tap to Upload Media",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = "Select single or multiple videos & photos",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onOpenFilesPicker)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("upload_audio_files_link")
            ) {
                Icon(
                    imageVector = MediaIcons.Document,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Browse audio & files",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun StagedCarouselItemCard(
    item: StagedMediaItem,
    index: Int,
    totalCount: Int,
    showTrashOverlay: Boolean,
    hapticsEnabled: Boolean,
    onTapCard: () -> Unit,
    onConfirmDelete: () -> Unit,
    onReorder: (fromIndex: Int, toIndex: Int) -> Unit
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val cardStepPx = with(density) { 114.dp.toPx() }
    val latestIndex by rememberUpdatedState(index)
    val latestTotal by rememberUpdatedState(totalCount)
    var isDragging by remember(item.uriString) { mutableStateOf(false) }
    var dragOffsetX by remember(item.uriString) { mutableFloatStateOf(0f) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            width = when {
                isDragging -> 2.dp
                showTrashOverlay -> 1.5.dp
                else -> 1.dp
            },
            color = when {
                isDragging -> MaterialTheme.colorScheme.primary
                showTrashOverlay -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        ),
        shadowElevation = if (isDragging) 10.dp else 0.dp,
        modifier = Modifier
            .zIndex(if (isDragging) 20f else 0f)
            .offset { IntOffset(if (isDragging) dragOffsetX.roundToInt() else 0, 0) }
            .graphicsLayer {
                if (isDragging) {
                    scaleX = 1.06f
                    scaleY = 1.06f
                    alpha = 0.95f
                }
            }
            .width(104.dp)
            .height(114.dp)
            .pointerInput(item.uriString, totalCount > 1) {
                if (totalCount <= 1) return@pointerInput
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        KimoHaptics.performDragStart(view, hapticsEnabled)
                        isDragging = true
                        dragOffsetX = 0f
                    },
                    onDragEnd = {
                        isDragging = false
                        dragOffsetX = 0f
                    },
                    onDragCancel = {
                        isDragging = false
                        dragOffsetX = 0f
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragOffsetX += dragAmount.x
                        if (dragOffsetX > cardStepPx * 0.65f && latestIndex < latestTotal - 1) {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onReorder(latestIndex, latestIndex + 1)
                            dragOffsetX -= cardStepPx
                        } else if (dragOffsetX < -cardStepPx * 0.65f && latestIndex > 0) {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onReorder(latestIndex, latestIndex - 1)
                            dragOffsetX += cardStepPx
                        }
                    }
                )
            }
            .clickable(onClick = onTapCard)
            .testTag("staged_carousel_item_$index")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Live media preview thumbnail or audio waveform visual
            if (item.mediaType == MediaType.AUDIO) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    val trackAudioColor = KimoDesign.colors.trackAudio
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .padding(horizontal = 12.dp)
                    ) {
                        val bars = 12
                        val step = size.width / bars
                        val heights = floatArrayOf(0.32f, 0.72f, 0.55f, 0.92f, 0.48f, 0.85f, 0.64f, 0.95f, 0.42f, 0.76f, 0.52f, 0.36f)
                        for (i in 0 until bars) {
                            val h = size.height * heights[i % heights.size]
                            val x = i * step + step * 0.5f
                            val top = (size.height - h) / 2f
                            drawLine(
                                color = trackAudioColor.copy(alpha = 0.82f),
                                start = Offset(x, top),
                                end = Offset(x, top + h),
                                strokeWidth = 4.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }
                    Icon(
                        imageVector = AudioIcons.AudioFile,
                        contentDescription = item.displayName,
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                val context = LocalContext.current
                val previewFile = remember(item.previewPath) {
                    item.previewPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
                }
                val previewData: Any? = remember(previewFile, item.uriString, item.mediaType) {
                    previewFile ?: if (item.mediaType == MediaType.IMAGE) {
                        runCatching { Uri.parse(item.uriString) }.getOrNull()
                    } else {
                        null
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (item.mediaType == MediaType.VIDEO) MediaIcons.VideoCamera else MediaIcons.Image,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                        modifier = Modifier.size(28.dp)
                    )
                    if (previewData != null) {
                        val request = remember(previewData) {
                            ImageRequest.Builder(context)
                                .data(previewData)
                                .size(280)
                                .crossfade(true)
                                .build()
                        }
                        AsyncImage(
                            model = request,
                            contentDescription = item.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            // Order badge + drag grip in top-right
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (isDragging) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.65f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(1.dp),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    if (totalCount > 1) {
                        Icon(
                            imageVector = AppIcons.DragHandle,
                            contentDescription = "Hold and drag to reorder",
                            tint = if (isDragging) MaterialTheme.colorScheme.onPrimary else Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.size(10.dp)
                        )
                    }
                    Text(
                        text = "#${index + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isDragging) MaterialTheme.colorScheme.onPrimary else Color.White
                    )
                }
            }

            // Subtle bottom gradient scrim with filename & media type icon
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.68f))
                    .padding(horizontal = 6.dp, vertical = 5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = when (item.mediaType) {
                            MediaType.VIDEO -> MediaIcons.VideoCamera
                            MediaType.IMAGE -> MediaIcons.Image
                            MediaType.AUDIO -> AudioIcons.AudioFile
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = item.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Duration pill in top-left when available
            item.durationUs?.takeIf { it > 0L }?.let { durUs ->
                val sec = (durUs / 1_000_000L).coerceAtLeast(1L)
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp)
                ) {
                    Text(
                        text = String.format("%d:%02d", sec / 60L, sec % 60L),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }

            // Hidden by default; revealed on 1st tap; 2nd tap on trash button deletes the item
            AnimatedVisibility(
                visible = showTrashOverlay,
                enter = fadeIn() + scaleIn(initialScale = 0.85f),
                exit = fadeOut() + scaleOut(targetScale = 0.85f),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.62f)),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .size(48.dp)
                            .clickable(onClick = onConfirmDelete)
                            .testTag("staged_delete_confirm_$index")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = AppIcons.Delete,
                                contentDescription = "Remove ${item.displayName}",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UploadProcessingProgressCard(
    state: UploadProcessingState.Processing,
    hapticsEnabled: Boolean,
    onCancel: () -> Unit
) {
    val pct = (state.progress.coerceIn(0f, 1f) * 100f).toInt()
    val elapsedText = AutoClipPipelineEngine.formatTimelapseMs(state.elapsedMs)
    val etaText = AutoClipPipelineEngine.formatEtaMs(state.estimatedRemainingMs)

    StudioSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("upload_processing_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (state.mode == UploadActionMode.CLIP_VIDEO_AUTO) {
                        AppIcons.Sparkle
                    } else {
                        MediaIcons.Download
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = state.stageLabel,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = state.detailLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(
                text = "$pct%",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(modifier = Modifier.height(KimoSpacing.md))

        StudioProgressBar(
            progress = state.progress.coerceIn(0.02f, 1f),
            height = 8.dp,
            fillColor = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Elapsed $elapsedText",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = etaText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(modifier = Modifier.height(KimoSpacing.md))

        StudioBorderlessButton(
            text = "Cancel Processing",
            leadingIcon = AppIcons.Close,
            tint = MaterialTheme.colorScheme.error,
            onClick = onCancel,
            hapticsEnabled = hapticsEnabled,
            modifier = Modifier.fillMaxWidth(),
            testTag = "upload_processing_cancel_button"
        )
    }
}

@Composable
private fun UploadSourceGlassPill(
    label: String,
    icon: ImageVector,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    testTag: String
) {
    val scheme = MaterialTheme.colorScheme
    val fg = if (highlighted) scheme.onPrimary else scheme.onSurface
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .height(48.dp)
            .kimoLiquidGlassSurface(
                spec = LiquidGlassSpec(
                    variant = if (highlighted) GlassMaterialVariant.TINTED else GlassMaterialVariant.REGULAR,
                    cornerRadius = 999.dp,
                    tintColor = if (highlighted) scheme.primary else null
                ),
                shape = CircleShape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp)
            .testTag(testTag)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(17.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
                color = fg,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
