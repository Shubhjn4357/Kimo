package com.kimo.features.projects
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.core.ui.icons.NavigationIcons

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.kimo.R
import com.kimo.core.database.ProjectEntity
import com.kimo.core.model.CreationMode
import com.kimo.core.model.ProjectStatus
import com.kimo.design.components.StudioAlertDialog
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSecondaryButton
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.components.StudioStaggeredReveal
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.components.kimoPressScale
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
import com.kimo.feature.camera.domain.model.RecordedTake
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private enum class ProjectSortMode(val label: String) {
    RECENT("Recent"),
    NAME("Name"),
    DURATION("Duration")
}

private enum class ProjectFilterMode(val label: String) {
    ALL("All"),
    FAVORITES("Favorites"),
    DRAFT("Draft"),
    EDITING("Editing"),
    EXPORTED("Exported")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ProjectsScreen(
    projects: List<ProjectEntity>,
    hapticsEnabled: Boolean,
    onNewProject: () -> Unit = {},
    onOpenUploadDrawer: () -> Unit = onNewProject,
    onOpenPromptDrawer: () -> Unit = onNewProject,
    onOpenCamera: () -> Unit = {},
    onOpenTemplates: () -> Unit = {},
    onOpenProject: (String) -> Unit,
    onOpenThumbnailStudio: (String) -> Unit = {},
    onToggleFavorite: (String) -> Unit = {},
    onRenameProject: (String, String) -> Unit,
    onDuplicateProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onSetProjectFolder: (String, String) -> Unit = { _, _ -> },
    onBackupProjectToUri: (String, Uri) -> Unit = { _, _ -> },
    onImportProjectBackupUri: (Uri) -> Unit = {},
    cameraTakes: List<RecordedTake> = emptyList(),
    onCreateProjectFromTakes: (List<RecordedTake>) -> Unit = {},
    onBranchProjectCutB: (String) -> Unit = onDuplicateProject,
    onRefresh: suspend () -> Unit = { delay(280L) },
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var sortMode by rememberSaveable { mutableStateOf(ProjectSortMode.RECENT) }
    var filterMode by rememberSaveable { mutableStateOf(ProjectFilterMode.ALL) }
    var selectedFolder by rememberSaveable { mutableStateOf("") }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var fabMenuExpanded by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var selectedProjectForActions by remember { mutableStateOf<ProjectEntity?>(null) }
    var multiSelectMode by remember { mutableStateOf(false) }
    var selectedProjectIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBatchFolderDialog by remember { mutableStateOf(false) }
    var showBatchDeleteDialog by remember { mutableStateOf(false) }
    var showTakesPickerDialog by remember { mutableStateOf(false) }
    var selectedTakeIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var renameTarget by remember { mutableStateOf<ProjectEntity?>(null) }
    var renameText by rememberSaveable { mutableStateOf("") }
    var folderTarget by remember { mutableStateOf<ProjectEntity?>(null) }
    var folderInputText by rememberSaveable { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<ProjectEntity?>(null) }
    var pendingBackupProjectId by remember { mutableStateOf<String?>(null) }
    var batchMoreMenuExpanded by remember { mutableStateOf(false) }
    var ctxMoreMenuExpanded by remember { mutableStateOf(false) }
    var headerMoreMenuExpanded by remember { mutableStateOf(false) }

    BackHandler(enabled = fabMenuExpanded || selectedProjectForActions != null || multiSelectMode) {
        when {
            fabMenuExpanded -> fabMenuExpanded = false
            multiSelectMode -> {
                multiSelectMode = false
                selectedProjectIds = emptySet()
            }
            else -> selectedProjectForActions = null
        }
    }

    val backupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val projectId = pendingBackupProjectId
        pendingBackupProjectId = null
        if (uri != null && projectId != null) {
            onBackupProjectToUri(projectId, uri)
        }
    }
    val backupImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportProjectBackupUri(uri)
        }
    }

    val presetFolders = remember { listOf("Reels", "Client Work", "Drafts") }
    val availableFolders = remember(projects) {
        val dynamic = projects.mapNotNull { it.folderName.trim().takeIf { f -> f.isNotEmpty() } }
        (presetFolders + dynamic).distinct()
    }

    val filtered = remember(projects, searchQuery, sortMode, filterMode, selectedFolder) {
        val q = searchQuery.trim()
        val matchingFolder = if (selectedFolder.isBlank()) {
            projects
        } else {
            projects.filter { it.folderName.equals(selectedFolder, ignoreCase = true) }
        }
        val matchingFilter = matchingFolder.filter { p ->
            when (filterMode) {
                ProjectFilterMode.ALL -> true
                ProjectFilterMode.FAVORITES -> p.isFavorite
                ProjectFilterMode.DRAFT -> p.status == ProjectStatus.DRAFT.name
                ProjectFilterMode.EDITING -> p.status == ProjectStatus.IN_PROGRESS.name
                ProjectFilterMode.EXPORTED -> p.status == ProjectStatus.EXPORTED.name
            }
        }
        val matchingSearch = if (q.isEmpty()) {
            matchingFilter
        } else {
            matchingFilter.filter {
                it.name.contains(q, ignoreCase = true) ||
                    it.folderName.contains(q, ignoreCase = true) ||
                    it.aspectRatioLabel.contains(q, ignoreCase = true) ||
                    it.creationMode.contains(q, ignoreCase = true) ||
                    it.status.contains(q, ignoreCase = true)
            }
        }
        when (sortMode) {
            ProjectSortMode.RECENT -> matchingSearch.sortedWith(
                compareByDescending<ProjectEntity> { it.isFavorite }.thenByDescending { it.updatedAt }
            )
            ProjectSortMode.NAME -> matchingSearch.sortedBy { it.name.lowercase(Locale.US) }
            ProjectSortMode.DURATION -> matchingSearch.sortedByDescending { it.durationUs }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = KimoSpacing.md)
            .testTag("projects_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        val columns = if (maxWidth >= 680.dp) 2 else 1

        Column(
            modifier = Modifier
                .widthIn(max = 920.dp)
                .fillMaxSize()
        ) {
            Spacer(modifier = Modifier.height(KimoSpacing.sm))
            val contextProject = selectedProjectForActions?.let { sel ->
                projects.firstOrNull { it.id == sel.id }
            }
            if (multiSelectMode) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.90f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("projects_batch_action_bar")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            StudioIconButton(
                                icon = AppIcons.Close,
                                contentDescription = "Exit batch select",
                                onClick = {
                                    batchMoreMenuExpanded = false
                                    multiSelectMode = false
                                    selectedProjectIds = emptySet()
                                },
                                containerColor = Color.Transparent,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                hapticsEnabled = hapticsEnabled,
                                testTag = "projects_batch_close"
                            )
                            Text(
                                text = "${selectedProjectIds.size} selected",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StudioBorderlessButton(
                                text = if (selectedProjectIds.size == filtered.size && filtered.isNotEmpty()) "None" else "All",
                                onClick = {
                                    selectedProjectIds = if (selectedProjectIds.size == filtered.size) {
                                        emptySet()
                                    } else {
                                        filtered.map { it.id }.toSet()
                                    }
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "projects_batch_select_all"
                            )
                            StudioIconButton(
                                icon = AppIcons.Delete,
                                contentDescription = "Batch delete",
                                onClick = {
                                    if (selectedProjectIds.isNotEmpty()) showBatchDeleteDialog = true
                                },
                                containerColor = Color.Transparent,
                                tint = if (selectedProjectIds.isNotEmpty()) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.38f)
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "projects_batch_delete"
                            )
                            Box {
                                StudioIconButton(
                                    icon = AppIcons.More,
                                    contentDescription = "More batch actions",
                                    onClick = { batchMoreMenuExpanded = true },
                                    containerColor = Color.Transparent,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "projects_batch_more_menu"
                                )
                                DropdownMenu(
                                    expanded = batchMoreMenuExpanded,
                                    onDismissRequest = { batchMoreMenuExpanded = false },
                                    shape = RoundedCornerShape(16.dp),
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Favorite selected") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = AppIcons.StarFilled,
                                                contentDescription = null,
                                                tint = KimoDesign.colors.warning,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        enabled = selectedProjectIds.isNotEmpty(),
                                        onClick = {
                                            batchMoreMenuExpanded = false
                                            selectedProjectIds.forEach { onToggleFavorite(it) }
                                            multiSelectMode = false
                                            selectedProjectIds = emptySet()
                                        },
                                        modifier = Modifier.testTag("projects_batch_fav")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Move to folder") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = MediaIcons.Folder,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        enabled = selectedProjectIds.isNotEmpty(),
                                        onClick = {
                                            batchMoreMenuExpanded = false
                                            folderInputText = ""
                                            showBatchFolderDialog = true
                                        },
                                        modifier = Modifier.testTag("projects_batch_folder")
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (contextProject != null) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("projects_contextual_header")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            StudioIconButton(
                                icon = AppIcons.Close,
                                contentDescription = "Clear selection",
                                onClick = {
                                    ctxMoreMenuExpanded = false
                                    selectedProjectForActions = null
                                },
                                containerColor = Color.Transparent,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                hapticsEnabled = hapticsEnabled,
                                testTag = "projects_ctx_close"
                            )
                            Text(
                                text = contextProject.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StudioIconButton(
                                icon = if (contextProject.isFavorite) AppIcons.StarFilled else AppIcons.Star,
                                contentDescription = "Toggle favorite",
                                onClick = {
                                    onToggleFavorite(contextProject.id)
                                    selectedProjectForActions = null
                                },
                                containerColor = Color.Transparent,
                                tint = if (contextProject.isFavorite) KimoDesign.colors.warning else MaterialTheme.colorScheme.onPrimaryContainer,
                                hapticsEnabled = hapticsEnabled,
                                testTag = "projects_ctx_fav"
                            )
                            StudioIconButton(
                                icon = AppIcons.Delete,
                                contentDescription = "Delete project",
                                onClick = {
                                    deleteTarget = contextProject
                                    selectedProjectForActions = null
                                },
                                containerColor = Color.Transparent,
                                tint = MaterialTheme.colorScheme.error,
                                hapticsEnabled = hapticsEnabled,
                                testTag = "projects_ctx_delete"
                            )
                            Box {
                                StudioIconButton(
                                    icon = AppIcons.More,
                                    contentDescription = "More project actions",
                                    onClick = { ctxMoreMenuExpanded = true },
                                    containerColor = Color.Transparent,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "projects_ctx_more_menu"
                                )
                                DropdownMenu(
                                    expanded = ctxMoreMenuExpanded,
                                    onDismissRequest = { ctxMoreMenuExpanded = false },
                                    shape = RoundedCornerShape(16.dp),
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.projects_action_rename)) },
                                        leadingIcon = {
                                            Icon(AppIcons.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        onClick = {
                                            ctxMoreMenuExpanded = false
                                            renameTarget = contextProject
                                            renameText = contextProject.name
                                            selectedProjectForActions = null
                                        },
                                        modifier = Modifier.testTag("projects_ctx_rename")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Move to folder") },
                                        leadingIcon = {
                                            Icon(MediaIcons.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        onClick = {
                                            ctxMoreMenuExpanded = false
                                            folderTarget = contextProject
                                            folderInputText = contextProject.folderName
                                            selectedProjectForActions = null
                                        },
                                        modifier = Modifier.testTag("projects_ctx_folder")
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.projects_action_duplicate)) },
                                        leadingIcon = {
                                            Icon(AppIcons.Copy, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        onClick = {
                                            ctxMoreMenuExpanded = false
                                            onDuplicateProject(contextProject.id)
                                            selectedProjectForActions = null
                                        },
                                        modifier = Modifier.testTag("projects_ctx_duplicate")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Branch Cut B") },
                                        leadingIcon = {
                                            Icon(EditorIcons.Split, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        onClick = {
                                            ctxMoreMenuExpanded = false
                                            onBranchProjectCutB(contextProject.id)
                                            selectedProjectForActions = null
                                        },
                                        modifier = Modifier.testTag("projects_ctx_branch_cut_b")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Thumbnail cover") },
                                        leadingIcon = {
                                            Icon(MediaIcons.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        onClick = {
                                            ctxMoreMenuExpanded = false
                                            onOpenThumbnailStudio(contextProject.id)
                                            selectedProjectForActions = null
                                        },
                                        modifier = Modifier.testTag("projects_ctx_cover")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Backup JSON") },
                                        leadingIcon = {
                                            Icon(MediaIcons.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        onClick = {
                                            ctxMoreMenuExpanded = false
                                            pendingBackupProjectId = contextProject.id
                                            val safe = contextProject.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "project" }
                                            backupExportLauncher.launch("${safe}.kimo.json")
                                            selectedProjectForActions = null
                                        },
                                        modifier = Modifier.testTag("projects_ctx_backup")
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.projects_title),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (filtered.isNotEmpty()) {
                            StudioBorderlessButton(
                                text = "Select",
                                onClick = {
                                    selectedProjectForActions = null
                                    multiSelectMode = true
                                    selectedProjectIds = emptySet()
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "projects_batch_select_toggle"
                            )
                        }
                        if (cameraTakes.isEmpty()) {
                            StudioBorderlessButton(
                                text = "Import",
                                leadingIcon = MediaIcons.Upload,
                                onClick = {
                                    backupImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                hapticsEnabled = hapticsEnabled,
                                modifier = Modifier.defaultMinSize(minWidth = 76.dp, minHeight = 44.dp),
                                testTag = "projects_import_backup_button"
                            )
                        } else {
                            Box {
                                StudioIconButton(
                                    icon = AppIcons.More,
                                    contentDescription = "Project options",
                                    onClick = { headerMoreMenuExpanded = true },
                                    containerColor = Color.Transparent,
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "projects_header_more_menu"
                                )
                                DropdownMenu(
                                    expanded = headerMoreMenuExpanded,
                                    onDismissRequest = { headerMoreMenuExpanded = false },
                                    shape = RoundedCornerShape(16.dp),
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("From Camera Takes (${cameraTakes.size})") },
                                        leadingIcon = {
                                            Icon(CameraIcons.VideoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        onClick = {
                                            headerMoreMenuExpanded = false
                                            selectedTakeIds = cameraTakes.take(3).map { it.id }.toSet()
                                            showTakesPickerDialog = true
                                        },
                                        modifier = Modifier.testTag("projects_from_takes_header_btn")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Import Backup") },
                                        leadingIcon = {
                                            Icon(MediaIcons.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        onClick = {
                                            headerMoreMenuExpanded = false
                                            backupImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                        },
                                        modifier = Modifier.testTag("projects_import_backup_button")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = {
                        Icon(
                            imageVector = AppIcons.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    placeholder = { Text(stringResource(R.string.projects_search_hint)) },
                    singleLine = true,
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("projects_search_input")
                )
                StudioIconButton(
                    icon = AppIcons.Filter,
                    contentDescription = if (showFilters) "Hide filters" else "Show filters",
                    onClick = { showFilters = !showFilters },
                    containerColor = if (showFilters || filterMode != ProjectFilterMode.ALL || sortMode != ProjectSortMode.RECENT) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    },
                    tint = if (showFilters || filterMode != ProjectFilterMode.ALL || sortMode != ProjectSortMode.RECENT) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "projects_filter_toggle"
                )
            }

            AnimatedVisibility(visible = showFilters) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ProjectFilterMode.entries.forEach { mode ->
                        StudioSelectableChip(
                            label = mode.label,
                            selected = filterMode == mode,
                            onClick = { filterMode = mode },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "projects_filter_${mode.name.lowercase()}"
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    ProjectSortMode.entries.forEach { sMode ->
                        StudioSelectableChip(
                            label = "Sort: ${sMode.label}",
                            selected = sortMode == sMode,
                            onClick = { sortMode = sMode },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "projects_sort_${sMode.name.lowercase()}"
                        )
                    }
                }
            }

            // Project Folder Filter Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .horizontalScroll(rememberScrollState())
                    .testTag("projects_folder_strip"),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioSelectableChip(
                    label = "All Folders",
                    selected = selectedFolder.isBlank(),
                    onClick = { selectedFolder = "" },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "projects_folder_all"
                )
                availableFolders.forEach { folder ->
                    val count = projects.count { it.folderName.equals(folder, ignoreCase = true) }
                    StudioSelectableChip(
                        label = if (count > 0) "$folder ($count)" else folder,
                        selected = selectedFolder.equals(folder, ignoreCase = true),
                        onClick = {
                            selectedFolder = if (selectedFolder.equals(folder, ignoreCase = true)) "" else folder
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "projects_folder_${folder.lowercase(Locale.US).replace(' ', '_')}"
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = {
                    if (!isRefreshing) {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        scope.launch {
                            isRefreshing = true
                            runCatching { onRefresh() }
                            isRefreshing = false
                        }
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("projects_pull_refresh")
            ) {
                if (filtered.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                    ) {
                        StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = KimoSpacing.lg),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = MediaIcons.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(modifier = Modifier.height(KimoSpacing.sm))
                                Text(
                                    text = stringResource(R.string.projects_empty_title),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(KimoSpacing.xs))
                                Text(
                                    text = stringResource(R.string.projects_empty_body),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(KimoSpacing.md))
                                StudioPrimaryPillButton(
                                    text = stringResource(R.string.projects_menu_upload),
                                    leadingIcon = AppIcons.Add,
                                    onClick = { fabMenuExpanded = true },
                                    testTag = "projects_empty_create_button"
                                )
                            }
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        verticalArrangement = Arrangement.spacedBy(KimoSpacing.sm),
                        horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm),
                        contentPadding = PaddingValues(bottom = 84.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(
                            items = filtered,
                            key = { _, p -> p.id },
                            contentType = { _, _ -> "project_card" }
                        ) { index, project ->
                            val isCtxSelected = if (multiSelectMode) {
                                project.id in selectedProjectIds
                            } else {
                                contextProject?.id == project.id
                            }
                            StudioStaggeredReveal(index = index) {
                                ProjectListCard(
                                    project = project,
                                    selected = isCtxSelected,
                                    multiSelectMode = multiSelectMode,
                                    hapticsEnabled = hapticsEnabled,
                                    onOpen = {
                                        if (multiSelectMode) {
                                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                                            selectedProjectIds = if (project.id in selectedProjectIds) {
                                                selectedProjectIds - project.id
                                            } else {
                                                selectedProjectIds + project.id
                                            }
                                        } else if (contextProject != null) {
                                            selectedProjectForActions = if (isCtxSelected) null else project
                                        } else {
                                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                                            onOpenProject(project.id)
                                        }
                                    },
                                    onLongPress = {
                                        KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                                        if (multiSelectMode) {
                                            selectedProjectIds = selectedProjectIds + project.id
                                        } else {
                                            selectedProjectForActions = if (isCtxSelected) null else project
                                        }
                                    },
                                    onOpenThumbnailStudio = { onOpenThumbnailStudio(project.id) },
                                    onBranchCutB = {
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        onBranchProjectCutB(project.id)
                                    },
                                    onToggleFavorite = {
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        onToggleFavorite(project.id)
                                    },
                                    onRename = {
                                        renameTarget = project
                                        renameText = project.name
                                    },
                                    onDuplicate = {
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        onDuplicateProject(project.id)
                                    },
                                    onMoveToFolder = {
                                        folderTarget = project
                                        folderInputText = project.folderName
                                    },
                                    onBackup = {
                                        pendingBackupProjectId = project.id
                                        val safe = project.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "project" }
                                        backupExportLauncher.launch("${safe}.kimo.json")
                                    },
                                    onDelete = { deleteTarget = project }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (fabMenuExpanded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { fabMenuExpanded = false }
                    )
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 12.dp, end = 4.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnimatedVisibility(
                visible = fabMenuExpanded,
                enter = scaleIn(
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
                    initialScale = 0.86f,
                    transformOrigin = TransformOrigin(1f, 1f)
                ) + fadeIn(tween(140)),
                exit = scaleOut(
                    animationSpec = tween(110),
                    targetScale = 0.90f,
                    transformOrigin = TransformOrigin(1f, 1f)
                ) + fadeOut(tween(110))
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .width(204.dp)
                        .testTag("projects_fab_menu")
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 8.dp)
                    ) {
                        StudioStaggeredReveal(index = 0) {
                            ProjectsFabMenuItem(
                                label = stringResource(R.string.projects_menu_prompt),
                                icon = AppIcons.Edit,
                                onClick = {
                                    fabMenuExpanded = false
                                    onOpenPromptDrawer()
                                },
                                testTag = "projects_menu_prompt"
                            )
                        }
                        StudioStaggeredReveal(index = 1) {
                            ProjectsFabMenuItem(
                                label = stringResource(R.string.projects_menu_templates),
                                icon = NavigationIcons.Inspiration,
                                onClick = {
                                    fabMenuExpanded = false
                                    onOpenTemplates()
                                },
                                testTag = "projects_menu_templates"
                            )
                        }
                        Text(
                            text = "Video",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 18.dp, top = 8.dp, bottom = 4.dp)
                        )
                        StudioStaggeredReveal(index = 2) {
                            ProjectsFabMenuItem(
                                label = stringResource(R.string.projects_menu_camera),
                                icon = CameraIcons.Camera,
                                onClick = {
                                    fabMenuExpanded = false
                                    onOpenCamera()
                                },
                                testTag = "projects_menu_camera"
                            )
                        }
                        StudioStaggeredReveal(index = 3) {
                            ProjectsFabMenuItem(
                                label = stringResource(R.string.projects_menu_upload),
                                icon = MediaIcons.Gallery,
                                highlighted = true,
                                onClick = {
                                    fabMenuExpanded = false
                                    onOpenUploadDrawer()
                                },
                                testTag = "projects_menu_upload"
                            )
                        }
                        if (cameraTakes.isNotEmpty()) {
                            StudioStaggeredReveal(index = 4) {
                                ProjectsFabMenuItem(
                                    label = "From Camera Takes (${cameraTakes.size})",
                                    icon = MediaIcons.FilmSlate,
                                    onClick = {
                                        fabMenuExpanded = false
                                        selectedTakeIds = cameraTakes.take(3).map { it.id }.toSet()
                                        showTakesPickerDialog = true
                                    },
                                    testTag = "projects_menu_from_takes"
                                )
                            }
                        }
                    }
                }
            }

            val fabRot by animateFloatAsState(
                targetValue = if (fabMenuExpanded) 45f else 0f,
                animationSpec = spring(dampingRatio = 0.65f, stiffness = 500f),
                label = "projects_fab_rot"
            )
            val fabCorner by animateDpAsState(
                targetValue = if (fabMenuExpanded) 27.dp else 16.dp,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f),
                label = "projects_fab_corner"
            )
            val fabInteraction = remember { MutableInteractionSource() }
            Surface(
                onClick = {
                    KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                    fabMenuExpanded = !fabMenuExpanded
                },
                interactionSource = fabInteraction,
                shape = RoundedCornerShape(fabCorner),
                color = MaterialTheme.colorScheme.onBackground,
                contentColor = MaterialTheme.colorScheme.background,
                modifier = Modifier
                    .kimoPressScale(fabInteraction, pressedScale = 0.90f)
                    .size(54.dp)
                    .testTag("projects_fab_add")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = AppIcons.AddBold,
                        contentDescription = stringResource(R.string.projects_fab_cd),
                        modifier = Modifier
                            .size(24.dp)
                            .rotate(fabRot)
                    )
                }
            }
        }
    }

    val activeRename = renameTarget
    if (activeRename != null) {
        StudioAlertDialog(
            title = stringResource(R.string.projects_action_rename),
            body = "",
            confirmLabel = stringResource(R.string.action_save),
            dismissLabel = stringResource(R.string.action_cancel),
            onConfirm = {
                onRenameProject(activeRename.id, renameText)
                renameTarget = null
            },
            onDismiss = { renameTarget = null },
            hapticsEnabled = hapticsEnabled
        ) {
            OutlinedTextField(
                value = renameText,
                onValueChange = { renameText = it },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("project_rename_input")
            )
        }
    }

    val activeFolderTarget = folderTarget
    if (activeFolderTarget != null) {
        StudioAlertDialog(
            title = "Move to Folder",
            body = "Organize \"${activeFolderTarget.name}\" into a folder or leave blank to unassign.",
            confirmLabel = stringResource(R.string.action_save),
            dismissLabel = stringResource(R.string.action_cancel),
            onConfirm = {
                onSetProjectFolder(activeFolderTarget.id, folderInputText.trim())
                folderTarget = null
            },
            onDismiss = { folderTarget = null },
            hapticsEnabled = hapticsEnabled
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StudioSelectableChip(
                        label = "None",
                        selected = folderInputText.isBlank(),
                        onClick = { folderInputText = "" },
                        hapticsEnabled = hapticsEnabled
                    )
                    availableFolders.forEach { preset ->
                        StudioSelectableChip(
                            label = preset,
                            selected = folderInputText.equals(preset, ignoreCase = true),
                            onClick = { folderInputText = preset },
                            hapticsEnabled = hapticsEnabled
                        )
                    }
                }
                OutlinedTextField(
                    value = folderInputText,
                    onValueChange = { folderInputText = it },
                    placeholder = { Text("Custom folder name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("project_folder_input")
                )
            }
        }
    }

    val activeDelete = deleteTarget
    if (activeDelete != null) {
        StudioAlertDialog(
            title = stringResource(R.string.projects_delete_title),
            body = stringResource(R.string.projects_delete_body),
            confirmLabel = stringResource(R.string.action_confirm_delete),
            dismissLabel = stringResource(R.string.action_cancel),
            isDestructive = true,
            onConfirm = {
                onDeleteProject(activeDelete.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
            hapticsEnabled = hapticsEnabled
        )
    }

    // Batch Move to Folder dialog
    if (showBatchFolderDialog) {
        StudioAlertDialog(
            title = "Move ${selectedProjectIds.size} Projects",
            body = "Assign a folder to all selected projects or leave blank to unassign.",
            confirmLabel = stringResource(R.string.action_save),
            dismissLabel = stringResource(R.string.action_cancel),
            onConfirm = {
                val dest = folderInputText.trim()
                selectedProjectIds.forEach { onSetProjectFolder(it, dest) }
                showBatchFolderDialog = false
                multiSelectMode = false
                selectedProjectIds = emptySet()
            },
            onDismiss = { showBatchFolderDialog = false },
            hapticsEnabled = hapticsEnabled
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableFolders.forEach { preset ->
                        StudioSelectableChip(
                            label = preset,
                            selected = folderInputText.equals(preset, ignoreCase = true),
                            onClick = { folderInputText = preset },
                            hapticsEnabled = hapticsEnabled
                        )
                    }
                }
                OutlinedTextField(
                    value = folderInputText,
                    onValueChange = { folderInputText = it },
                    placeholder = { Text("Folder name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    // Batch Delete confirmation dialog
    if (showBatchDeleteDialog) {
        StudioAlertDialog(
            title = "Delete ${selectedProjectIds.size} Projects?",
            body = "All selected timelines and synced draft data will be permanently removed.",
            confirmLabel = stringResource(R.string.action_confirm_delete),
            dismissLabel = stringResource(R.string.action_cancel),
            isDestructive = true,
            onConfirm = {
                selectedProjectIds.forEach { onDeleteProject(it) }
                showBatchDeleteDialog = false
                multiSelectMode = false
                selectedProjectIds = emptySet()
            },
            onDismiss = { showBatchDeleteDialog = false },
            hapticsEnabled = hapticsEnabled
        )
    }

    // Instant Project from Camera Takes multi-select dialog
    if (showTakesPickerDialog) {
        StudioAlertDialog(
            title = "Build Project from Takes",
            body = "Pick one or more recorded camera takes to assemble into a fresh Editor timeline.",
            confirmLabel = "Create (${selectedTakeIds.size})",
            dismissLabel = stringResource(R.string.action_cancel),
            onConfirm = {
                val chosen = cameraTakes.filter { it.id in selectedTakeIds }
                if (chosen.isNotEmpty()) {
                    onCreateProjectFromTakes(chosen)
                }
                showTakesPickerDialog = false
            },
            onDismiss = { showTakesPickerDialog = false },
            hapticsEnabled = hapticsEnabled
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .verticalScroll(rememberScrollState())
                    .testTag("projects_takes_picker_dialog"),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                cameraTakes.forEach { take ->
                    val checked = take.id in selectedTakeIds
                    Surface(
                        onClick = {
                            selectedTakeIds = if (checked) selectedTakeIds - take.id else selectedTakeIds + take.id
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, if (checked) MaterialTheme.colorScheme.primary else Color.Transparent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = String.format(Locale.US, "Take • %.1fs (%dx%d)", take.durationMs / 1000.0, take.width, take.height),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = buildString {
                                        append("${take.fps}fps • ${(take.fileSizeBytes / (1024L * 1024L)).coerceAtLeast(1L)} MB")
                                        if (take.markersMs.isNotEmpty()) append(" • ★${take.markersMs.size}")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = if (checked) AppIcons.CheckCircleFilled else AppIcons.Check,
                                contentDescription = if (checked) "Selected" else "Unselected",
                                tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProjectListCard(
    project: ProjectEntity,
    selected: Boolean,
    multiSelectMode: Boolean = false,
    hapticsEnabled: Boolean,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
    onOpenThumbnailStudio: () -> Unit,
    onBranchCutB: () -> Unit = {},
    onToggleFavorite: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onMoveToFolder: () -> Unit = {},
    onBackup: () -> Unit = {},
    onDelete: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val dateLabel = remember(project.updatedAt) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(project.updatedAt))
    }
    val durationLabel = remember(project.durationUs) {
        val totalSecs = (project.durationUs / 1_000_000L).coerceAtLeast(0L)
        String.format(Locale.US, "%02d:%02d", totalSecs / 60L, totalSecs % 60L)
    }
    val statusEnum = remember(project.status) {
        ProjectStatus.entries.firstOrNull { it.name == project.status } ?: ProjectStatus.DRAFT
    }
    val context = LocalContext.current
    val storageLabel by produceState(
        initialValue = "",
        project.id,
        project.thumbnailUri,
        project.exportThumbnailPath,
        project.assetCount
    ) {
        value = withContext(Dispatchers.IO) {
            var bytes = 0L
            project.thumbnailUri?.takeIf { it.startsWith("/") }?.let {
                bytes += File(it).takeIf { f -> f.exists() }?.length() ?: 0L
            }
            project.exportThumbnailPath?.takeIf { it.startsWith("/") }?.let {
                bytes += File(it).takeIf { f -> f.exists() }?.length() ?: 0L
            }
            val projDir = File(context.filesDir, "projects/${project.id}")
            if (projDir.exists()) {
                projDir.walkTopDown().filter { it.isFile }.forEach { bytes += it.length() }
            }
            val mb = bytes / (1024.0 * 1024.0)
            if (mb >= 0.1) String.format(Locale.US, "%.1f MB", mb) else "<0.1 MB"
        }
    }
    val thumbModel: Any? = remember(project.thumbnailUri) {
        val raw = project.thumbnailUri?.trim()?.takeIf { it.isNotEmpty() } ?: return@remember null
        val lower = raw.lowercase(Locale.US)
        if (lower.endsWith(".mp4") || lower.endsWith(".mov") || lower.endsWith(".mkv") || lower.endsWith(".webm")) {
            return@remember null
        }
        if (raw.startsWith("/")) {
            File(raw)
        } else {
            runCatching { Uri.parse(raw) }.getOrNull()
        }
    }
    val thumbRequest = remember(thumbModel, context) {
        thumbModel?.let { model ->
            ImageRequest.Builder(context)
                .data(model)
                .size(240, 180)
                .crossfade(false)
                .build()
        }
    }
    var thumbFailed by remember(project.thumbnailUri) { mutableStateOf(false) }
    var cardMenuExpanded by remember(project.id) { mutableStateOf(false) }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.8.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.20f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .kimoPressScale(interactionSource, pressedScale = 0.975f)
            .clip(MaterialTheme.shapes.large)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onOpen,
                onLongClick = onLongPress
            )
            .testTag("project_card_${project.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Project Thumbnail Stage
            Box(
                modifier = Modifier
                    .size(width = 88.dp, height = 66.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (thumbRequest != null && !thumbFailed) {
                    AsyncImage(
                        model = thumbRequest,
                        contentDescription = project.name,
                        contentScale = ContentScale.Crop,
                        onError = { thumbFailed = true },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    val icon = when (project.creationMode) {
                        CreationMode.IMAGE_MOTION.name -> MediaIcons.Gallery
                        CreationMode.MULTI_CLIP.name -> MediaIcons.FilmSlate
                        else -> MediaIcons.VideoCamera
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                if (multiSelectMode) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(5.dp)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.45f)
                            )
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = AppIcons.Check,
                                contentDescription = "Selected",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                ) {
                    Text(
                        text = durationLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = project.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (project.isFavorite) {
                        Icon(
                            imageVector = AppIcons.StarFilled,
                            contentDescription = "Favorite",
                            tint = KimoDesign.colors.warning,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Text(
                    text = "${project.resolutionLabel} • ${project.frameRate}fps • ${project.aspectRatioLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (storageLabel.isNotEmpty()) {
                        "${project.assetCount} clips • $storageLabel • $dateLabel"
                    } else {
                        "${project.assetCount} clips • $dateLabel"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = when (statusEnum) {
                            ProjectStatus.EXPORTED -> KimoDesign.colors.success.copy(alpha = 0.14f)
                            ProjectStatus.IN_PROGRESS -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            ProjectStatus.DRAFT -> MaterialTheme.colorScheme.surfaceVariant
                        }
                    ) {
                        Text(
                            text = statusEnum.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = when (statusEnum) {
                                ProjectStatus.EXPORTED -> KimoDesign.colors.success
                                ProjectStatus.IN_PROGRESS -> MaterialTheme.colorScheme.primary
                                ProjectStatus.DRAFT -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    if (project.folderName.isNotBlank()) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = MediaIcons.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(11.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = project.folderName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                    if (project.noiseCleanEnabled) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = AudioIcons.Waveform,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(11.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "Denoise",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                    if (!project.exportThumbnailPath.isNullOrBlank()) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Text(
                                text = "Cover",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            if (!multiSelectMode) {
                Box {
                    StudioIconButton(
                        icon = AppIcons.More,
                        contentDescription = "Project menu",
                        onClick = { cardMenuExpanded = true },
                        containerColor = Color.Transparent,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "project_menu_${project.id}"
                    )
                    DropdownMenu(
                        expanded = cardMenuExpanded,
                        onDismissRequest = { cardMenuExpanded = false },
                        shape = RoundedCornerShape(16.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.testTag("project_card_menu_${project.id}")
                    ) {
                        DropdownMenuItem(
                            text = { Text("Open in editor") },
                            leadingIcon = {
                                Icon(EditorIcons.Play, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                cardMenuExpanded = false
                                onOpen()
                            },
                            modifier = Modifier.testTag("project_resume_${project.id}")
                        )
                        DropdownMenuItem(
                            text = { Text(if (project.isFavorite) "Remove favorite" else "Favorite") },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (project.isFavorite) AppIcons.StarFilled else AppIcons.Star,
                                    contentDescription = null,
                                    tint = if (project.isFavorite) KimoDesign.colors.warning else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                cardMenuExpanded = false
                                onToggleFavorite()
                            },
                            modifier = Modifier.testTag("project_favorite_${project.id}")
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.projects_action_rename)) },
                            leadingIcon = {
                                Icon(AppIcons.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                cardMenuExpanded = false
                                onRename()
                            },
                            modifier = Modifier.testTag("project_rename_${project.id}")
                        )
                        DropdownMenuItem(
                            text = { Text("Move to folder") },
                            leadingIcon = {
                                Icon(MediaIcons.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                cardMenuExpanded = false
                                onMoveToFolder()
                            },
                            modifier = Modifier.testTag("project_folder_${project.id}")
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.projects_action_duplicate)) },
                            leadingIcon = {
                                Icon(AppIcons.Copy, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                cardMenuExpanded = false
                                onDuplicate()
                            },
                            modifier = Modifier.testTag("project_duplicate_${project.id}")
                        )
                        DropdownMenuItem(
                            text = { Text("Branch Cut B") },
                            leadingIcon = {
                                Icon(EditorIcons.Split, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                cardMenuExpanded = false
                                onBranchCutB()
                            },
                            modifier = Modifier.testTag("project_branch_cut_b_${project.id}")
                        )
                        DropdownMenuItem(
                            text = { Text("Thumbnail cover") },
                            leadingIcon = {
                                Icon(MediaIcons.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                cardMenuExpanded = false
                                onOpenThumbnailStudio()
                            },
                            modifier = Modifier.testTag("project_cover_${project.id}")
                        )
                        DropdownMenuItem(
                            text = { Text("Backup JSON") },
                            leadingIcon = {
                                Icon(MediaIcons.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                cardMenuExpanded = false
                                onBackup()
                            },
                            modifier = Modifier.testTag("project_backup_${project.id}")
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.projects_action_delete),
                                    color = MaterialTheme.colorScheme.error
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = AppIcons.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                cardMenuExpanded = false
                                onDelete()
                            },
                            modifier = Modifier.testTag("project_delete_${project.id}")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectsFabMenuItem(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String,
    highlighted: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 13.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
            color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false
        )
    }
}

