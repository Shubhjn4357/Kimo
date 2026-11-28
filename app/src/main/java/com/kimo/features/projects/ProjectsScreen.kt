package com.kimo.features.projects

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Videocam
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.R
import com.kimo.core.database.ProjectEntity
import com.kimo.core.model.CreationMode
import com.kimo.design.components.StudioAlertDialog
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSecondaryButton
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
import java.text.DateFormat
import java.util.Date

@Composable
fun ProjectsScreen(
    projects: List<ProjectEntity>,
    hapticsEnabled: Boolean,
    onNewProject: () -> Unit,
    onOpenProject: (String) -> Unit,
    onRenameProject: (String, String) -> Unit,
    onDuplicateProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<ProjectEntity?>(null) }
    var renameText by rememberSaveable { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<ProjectEntity?>(null) }

    val filtered = remember(projects, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) projects
        else projects.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.aspectRatioLabel.contains(q, ignoreCase = true) ||
                it.creationMode.contains(q, ignoreCase = true)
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
                .widthIn(max = 880.dp)
                .fillMaxSize()
        ) {
            Spacer(modifier = Modifier.height(KimoSpacing.md))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.projects_title),
                    style = MaterialTheme.typography.headlineLarge,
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

            Spacer(modifier = Modifier.height(KimoSpacing.sm))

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
                placeholder = {
                    Text(stringResource(R.string.projects_search_hint))
                },
                singleLine = true,
                shape = CircleShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("projects_search_input")
            )

            Spacer(modifier = Modifier.height(KimoSpacing.md))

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
                    contentPadding = PaddingValues(bottom = KimoSpacing.lg),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filtered, key = { it.id }) { project ->
                        ProjectListCard(
                            project = project,
                            onOpen = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onOpenProject(project.id)
                            },
                            onRename = {
                                renameTarget = project
                                renameText = project.name
                            },
                            onDuplicate = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onDuplicateProject(project.id)
                            },
                            onDelete = {
                                deleteTarget = project
                            }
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
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val dateLabel = remember(project.updatedAt) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(project.updatedAt))
    }
    StudioSurfaceCard(
        onClick = onOpen,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("project_card_${project.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(40.dp)
                ) {
                    val icon = when (project.creationMode) {
                        CreationMode.IMAGE_MOTION.name -> Icons.Default.PhotoLibrary
                        CreationMode.MULTI_CLIP.name -> Icons.Default.Movie
                        else -> Icons.Default.Videocam
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(9.dp)
                    )
                }
                Spacer(modifier = Modifier.width(KimoSpacing.sm))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = project.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${project.aspectRatioLabel} • ${project.resolutionLabel} • $dateLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(KimoSpacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (project.noiseCleanEnabled) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Noise Clean",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.width(1.dp))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(KimoSpacing.xs)) {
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
                    tint = Color(0xFFFF7A85),
                    testTag = "project_delete_${project.id}"
                )
            }
        }
    }
}
