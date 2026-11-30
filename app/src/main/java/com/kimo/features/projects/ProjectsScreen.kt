package com.kimo.features.projects

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kimo.R
import com.kimo.core.database.ProjectEntity
import com.kimo.core.model.CreationMode
import com.kimo.core.model.ProjectStatus
import com.kimo.design.components.StudioAlertDialog
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSecondaryButton
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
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

@Composable
fun ProjectsScreen(
    projects: List<ProjectEntity>,
    hapticsEnabled: Boolean,
    onNewProject: () -> Unit,
    onOpenProject: (String) -> Unit,
    onOpenThumbnailStudio: (String) -> Unit = {},
    onToggleFavorite: (String) -> Unit = {},
    onRenameProject: (String, String) -> Unit,
    onDuplicateProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var sortMode by rememberSaveable { mutableStateOf(ProjectSortMode.RECENT) }
    var filterMode by rememberSaveable { mutableStateOf(ProjectFilterMode.ALL) }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<ProjectEntity?>(null) }
    var renameText by rememberSaveable { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<ProjectEntity?>(null) }

    val filtered = remember(projects, searchQuery, sortMode, filterMode) {
        val q = searchQuery.trim()
        val matchingFilter = projects.filter { p ->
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
            .padding(horizontal = KimoSpacing.md),
        contentAlignment = Alignment.TopCenter
    ) {
        val columns = if (maxWidth >= 680.dp) 2 else 1

        Column(
            modifier = Modifier
                .widthIn(max = 920.dp)
                .fillMaxSize()
        ) {
            Spacer(modifier = Modifier.height(KimoSpacing.sm))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.projects_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                StudioSecondaryButton(
                    text = stringResource(R.string.projects_new_project),
                    leadingIcon = Icons.Default.Add,
                    onClick = {
                        KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                        onNewProject()
                    },
                    testTag = "projects_new_button"
                )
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
                            imageVector = Icons.Default.Search,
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
                    icon = Icons.Default.FilterList,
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
                        FilterChip(
                            selected = filterMode == mode,
                            onClick = { filterMode = mode },
                            label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    ProjectSortMode.entries.forEach { sMode ->
                        FilterChip(
                            selected = sortMode == sMode,
                            onClick = { sortMode = sMode },
                            label = { Text("Sort: ${sMode.label}", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (filtered.isEmpty()) {
                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = KimoSpacing.lg),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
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
                            text = stringResource(R.string.projects_new_project),
                            leadingIcon = Icons.Default.Add,
                            onClick = onNewProject,
                            testTag = "projects_empty_create_button"
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    verticalArrangement = Arrangement.spacedBy(KimoSpacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm),
                    contentPadding = PaddingValues(bottom = 104.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filtered, key = { it.id }) { project ->
                        ProjectListCard(
                            project = project,
                            hapticsEnabled = hapticsEnabled,
                            onOpen = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onOpenProject(project.id)
                            },
                            onOpenThumbnailStudio = { onOpenThumbnailStudio(project.id) },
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
                            onDelete = { deleteTarget = project }
                        )
                    }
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
}

@Composable
private fun ProjectListCard(
    project: ProjectEntity,
    hapticsEnabled: Boolean,
    onOpen: () -> Unit,
    onOpenThumbnailStudio: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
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
    val thumbModel: Any? = remember(project.thumbnailUri) {
        val raw = project.thumbnailUri?.takeIf { it.isNotBlank() } ?: return@remember null
        if (raw.startsWith("/")) File(raw).takeIf { it.exists() }
        else Uri.parse(raw)
    }

    StudioSurfaceCard(
        onClick = onOpen,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("project_card_${project.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Project Thumbnail Stage
            Box(
                modifier = Modifier
                    .size(width = 82.dp, height = 62.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (thumbModel != null) {
                    AsyncImage(
                        model = thumbModel,
                        contentDescription = project.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    val icon = when (project.creationMode) {
                        CreationMode.IMAGE_MOTION.name -> Icons.Default.PhotoLibrary
                        CreationMode.MULTI_CLIP.name -> Icons.Default.Movie
                        else -> Icons.Default.Videocam
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                ) {
                    Text(
                        text = durationLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = project.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    StudioIconButton(
                        icon = if (project.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                        contentDescription = if (project.isFavorite) "Remove favorite" else "Favorite project",
                        tint = if (project.isFavorite) KimoDesign.colors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = onToggleFavorite,
                        testTag = "project_favorite_${project.id}"
                    )
                }
                Text(
                    text = "${project.resolutionLabel} • ${project.frameRate}fps • ${project.aspectRatioLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${project.assetCount} assets • Updated $dateLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = when (statusEnum) {
                    ProjectStatus.EXPORTED -> KimoDesign.colors.success.copy(alpha = 0.16f)
                    ProjectStatus.IN_PROGRESS -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    ProjectStatus.DRAFT -> MaterialTheme.colorScheme.surfaceVariant
                },
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            ) {
                Text(
                    text = statusEnum.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = when (statusEnum) {
                        ProjectStatus.EXPORTED -> KimoDesign.colors.success
                        ProjectStatus.IN_PROGRESS -> MaterialTheme.colorScheme.primary
                        ProjectStatus.DRAFT -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            if (project.noiseCleanEnabled) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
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
                        text = "Cover Set",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StudioBorderlessButton(
                    text = "Resume",
                    leadingIcon = Icons.Default.PlayArrow,
                    selected = true,
                    onClick = onOpen,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "project_resume_${project.id}"
                )
                StudioBorderlessButton(
                    text = "Cover",
                    leadingIcon = Icons.Default.Image,
                    onClick = onOpenThumbnailStudio,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "project_cover_${project.id}"
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                StudioIconButton(
                    icon = Icons.Default.Edit,
                    contentDescription = stringResource(R.string.projects_action_rename),
                    onClick = onRename,
                    testTag = "project_rename_${project.id}"
                )
                StudioIconButton(
                    icon = Icons.Default.ContentCopy,
                    contentDescription = stringResource(R.string.projects_action_duplicate),
                    onClick = onDuplicate,
                    testTag = "project_duplicate_${project.id}"
                )
                StudioIconButton(
                    icon = Icons.Default.DeleteOutline,
                    contentDescription = stringResource(R.string.projects_action_delete),
                    onClick = onDelete,
                    tint = MaterialTheme.colorScheme.error,
                    testTag = "project_delete_${project.id}"
                )
            }
        }
    }
}
