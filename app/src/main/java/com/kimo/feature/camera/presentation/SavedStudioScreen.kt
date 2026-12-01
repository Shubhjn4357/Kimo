package com.kimo.feature.camera.presentation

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.kimo.core.database.ProjectEntity
import com.kimo.core.model.MotionTemplatePreset
import com.kimo.core.ui.icons.AppIconSize
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.core.ui.icons.NavigationIcons
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoSpacing
import com.kimo.feature.camera.data.repository.CameraStudioRepository
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CreatorIdea
import com.kimo.feature.camera.domain.model.RecordedTake
import com.kimo.feature.camera.domain.model.TeleprompterScript
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private enum class SavedHubTab(val label: String) {
    PROJECTS("Projects"),
    RECORDINGS("Takes"),
    SCRIPTS("Scripts"),
    IDEAS("Ideas"),
    FAVORITES("Favorites")
}

/**
 * Offline Creator Saved Hub ("Saved" bottom-nav destination).
 * Unifies Saved Projects, Draft Camera Takes, Teleprompter Scripts, Creator Ideas,
 * Favorite Filters/Templates, and quick access to Studio Utilities (Import, Clip Studio, AI Models, Settings).
 */
@Composable
fun SavedStudioScreen(
    projects: List<ProjectEntity>,
    templatePresets: List<MotionTemplatePreset>,
    cameraRepository: CameraStudioRepository,
    hapticsEnabled: Boolean,
    onOpenProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onDuplicateProject: (String) -> Unit,
    onToggleProjectFavorite: (String) -> Unit,
    onOpenTakeInEditor: (RecordedTake) -> Unit,
    onLaunchCameraWithScript: (String) -> Unit,
    onLaunchCameraWithFilter: (String) -> Unit,
    onUseTemplate: (MotionTemplatePreset) -> Unit,
    onOpenImportMedia: () -> Unit,
    onOpenClipStudio: () -> Unit,
    onOpenAiModels: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val scripts by cameraRepository.scriptsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val recordings by cameraRepository.recordingsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val ideas by cameraRepository.ideasFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val prefs by cameraRepository.preferencesFlow.collectAsStateWithLifecycle(initialValue = null)

    var selectedTab by rememberSaveable { mutableStateOf(SavedHubTab.PROJECTS) }
    var showAddIdeaDialog by remember { mutableStateOf(false) }
    var showAddScriptDialog by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }
    var newBody by remember { mutableStateOf("") }

    val favoriteFilters = remember(prefs?.favoriteFilterIds) {
        val ids = prefs?.favoriteFilterIds.orEmpty()
        CameraFilterCatalog.presets.filter { it.id in ids }
    }
    val favoriteTemplates = remember(prefs?.favoriteTemplateIds, templatePresets) {
        val ids = prefs?.favoriteTemplateIds.orEmpty()
        templatePresets.filter { it.id in ids }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("saved_studio_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize()
                .padding(horizontal = KimoSpacing.md)
        ) {
            Spacer(modifier = Modifier.height(KimoSpacing.sm))

            // Clean Header + Quick Studio Utility Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Saved",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${projects.size} projects • ${recordings.size} takes • ${scripts.size} scripts",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = onOpenImportMedia,
                        modifier = Modifier.testTag("saved_import_media_btn")
                    ) {
                        Icon(MediaIcons.Gallery, contentDescription = "Import Media", modifier = Modifier.size(AppIconSize.Md))
                    }
                    IconButton(
                        onClick = onOpenClipStudio,
                        modifier = Modifier.testTag("saved_clip_studio_btn")
                    ) {
                        Icon(NavigationIcons.ClipStudio, contentDescription = "Smart Clips", modifier = Modifier.size(AppIconSize.Md))
                    }
                    IconButton(
                        onClick = onOpenAiModels,
                        modifier = Modifier.testTag("saved_ai_models_btn")
                    ) {
                        Icon(NavigationIcons.AiModels, contentDescription = "AI Models", modifier = Modifier.size(AppIconSize.Md))
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("saved_settings_btn")
                    ) {
                        Icon(NavigationIcons.Settings, contentDescription = "Settings", modifier = Modifier.size(AppIconSize.Md))
                    }
                }
            }

            Spacer(modifier = Modifier.height(KimoSpacing.sm))

            // Single horizontal filter chip row (zero clutter)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SavedHubTab.entries.forEach { tab ->
                    FilterChip(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        label = { Text(tab.label, maxLines = 1) },
                        modifier = Modifier.testTag("saved_tab_${tab.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(KimoSpacing.sm))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (selectedTab) {
                    SavedHubTab.PROJECTS -> {
                        item {
                            StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Edit from Gallery",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "Import local videos or photos straight to timeline",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    StudioPrimaryPillButton(
                                        text = "Import",
                                        onClick = onOpenImportMedia,
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "saved_new_import_project"
                                    )
                                }
                            }
                        }
                        if (projects.isEmpty()) {
                            item {
                                EmptySavedStateCard(
                                    title = "No saved projects yet",
                                    subtitle = "Record clips in Create or import media to start editing."
                                )
                            }
                        } else {
                            items(projects, key = { it.id }) { proj ->
                                StudioSurfaceCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenProject(proj.id) }
                                        .testTag("saved_project_${proj.id}")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        val thumbFile = proj.exportThumbnailPath?.let { File(it) }?.takeIf { it.exists() }
                                        Box(
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (thumbFile != null) {
                                                AsyncImage(
                                                    model = thumbFile,
                                                    contentDescription = proj.name,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Icon(
                                                    EditorIcons.Layers,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = proj.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${proj.aspectRatioLabel} • ${proj.resolutionLabel} • ${formatSavedDate(proj.updatedAt)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                        IconButton(onClick = { onToggleProjectFavorite(proj.id) }) {
                                            Icon(
                                                imageVector = if (proj.isFavorite) AppIcons.StarFilled else AppIcons.Star,
                                                contentDescription = "Favorite Project",
                                                tint = if (proj.isFavorite) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = { onDuplicateProject(proj.id) }) {
                                            Icon(AppIcons.Copy, contentDescription = "Duplicate Project")
                                        }
                                        IconButton(onClick = { onDeleteProject(proj.id) }) {
                                            Icon(AppIcons.Delete, contentDescription = "Delete Project")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SavedHubTab.RECORDINGS -> {
                        if (recordings.isEmpty()) {
                            item {
                                EmptySavedStateCard(
                                    title = "No camera takes recorded yet",
                                    subtitle = "Capture video takes in the Create camera studio — every take appears here offline."
                                )
                            }
                        } else {
                            items(recordings, key = { it.id }) { take ->
                                StudioSurfaceCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("saved_take_${take.id}")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        val thumbFile = take.thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
                                        Box(
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (thumbFile != null) {
                                                AsyncImage(
                                                    model = thumbFile,
                                                    contentDescription = "Recorded take",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Icon(CameraIcons.VideoCamera, contentDescription = null)
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            val sec = (take.durationMs / 1000.0)
                                            Text(
                                                text = String.format(Locale.US, "Take • %.1fs (%dx%d)", sec, take.width, take.height),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = "${take.fps}fps • ${take.speedMultiplier}x • ${formatFileSize(take.fileSizeBytes)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                        StudioPrimaryPillButton(
                                            text = "Edit",
                                            onClick = { onOpenTakeInEditor(take) },
                                            hapticsEnabled = hapticsEnabled,
                                            testTag = "edit_saved_take_${take.id}"
                                        )
                                        IconButton(onClick = {
                                            scope.launch {
                                                runCatching { File(take.filePath).delete() }
                                                take.thumbnailPath?.let { runCatching { File(it).delete() } }
                                                cameraRepository.deleteRecording(take.id)
                                            }
                                        }) {
                                            Icon(AppIcons.Delete, contentDescription = "Delete Take")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SavedHubTab.SCRIPTS -> {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Teleprompter Scripts",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                OutlinedButton(
                                    onClick = {
                                        newTitle = ""
                                        newBody = ""
                                        showAddScriptDialog = true
                                    },
                                    modifier = Modifier.testTag("saved_new_script_btn")
                                ) {
                                    Icon(AppIcons.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("New Script")
                                }
                            }
                        }
                        if (scripts.isEmpty()) {
                            item {
                                EmptySavedStateCard(
                                    title = "No saved scripts yet",
                                    subtitle = "Write scripts here or inside the camera Teleprompter overlay."
                                )
                            }
                        } else {
                            items(scripts, key = { it.id }) { script ->
                                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(
                                            CameraIcons.Teleprompter,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = script.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = script.body.replace('\n', ' '),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        TextButton(
                                            onClick = { onLaunchCameraWithScript(script.id) },
                                            modifier = Modifier.testTag("use_script_${script.id}")
                                        ) {
                                            Text("Read")
                                        }
                                        IconButton(onClick = {
                                            scope.launch { cameraRepository.deleteScript(script.id) }
                                        }) {
                                            Icon(AppIcons.Delete, contentDescription = "Delete Script")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SavedHubTab.IDEAS -> {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Creator Ideas & Hook Notes",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                OutlinedButton(
                                    onClick = {
                                        newTitle = ""
                                        newBody = ""
                                        showAddIdeaDialog = true
                                    },
                                    modifier = Modifier.testTag("saved_new_idea_btn")
                                ) {
                                    Icon(AppIcons.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Add Idea")
                                }
                            }
                        }
                        if (ideas.isEmpty()) {
                            item {
                                EmptySavedStateCard(
                                    title = "Capture your next hook",
                                    subtitle = "Jot down video hooks, shot lists, or draft lines — stored 100% offline."
                                )
                            }
                        } else {
                            items(ideas, key = { it.id }) { idea ->
                                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(CameraIcons.IdeaNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = idea.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                            if (idea.body.isNotBlank()) {
                                                Text(
                                                    text = idea.body,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        IconButton(onClick = {
                                            scope.launch {
                                                cameraRepository.upsertIdea(idea.copy(isFavorite = !idea.isFavorite))
                                            }
                                        }) {
                                            Icon(
                                                imageVector = if (idea.isFavorite) AppIcons.StarFilled else AppIcons.Star,
                                                contentDescription = "Favorite Idea",
                                                tint = if (idea.isFavorite) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = {
                                            scope.launch { cameraRepository.deleteIdea(idea.id) }
                                        }) {
                                            Icon(AppIcons.Delete, contentDescription = "Delete Idea")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SavedHubTab.FAVORITES -> {
                        if (favoriteFilters.isEmpty() && favoriteTemplates.isEmpty()) {
                            item {
                                EmptySavedStateCard(
                                    title = "No favorite filters or templates yet",
                                    subtitle = "Star filters in the Camera Studio or save templates to pin them here."
                                )
                            }
                        } else {
                            if (favoriteFilters.isNotEmpty()) {
                                item {
                                    Text(
                                        text = "Favorite Camera Looks",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                items(favoriteFilters, key = { it.id }) { filter ->
                                    StudioSurfaceCard(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onLaunchCameraWithFilter(filter.id) }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(filter.previewSwatchHex))
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(filter.name, style = MaterialTheme.typography.titleSmall)
                                                Text(
                                                    filter.category.label,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text(
                                                text = "Open Camera",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                            if (favoriteTemplates.isNotEmpty()) {
                                item {
                                    Text(
                                        text = "Saved Templates",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                items(favoriteTemplates, key = { it.id }) { tpl ->
                                    StudioSurfaceCard(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onUseTemplate(tpl) }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(tpl.name, style = MaterialTheme.typography.titleSmall)
                                                Text(
                                                    tpl.category,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text("Use", color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddIdeaDialog) {
        AlertDialog(
            onDismissRequest = { showAddIdeaDialog = false },
            title = { Text("New Creator Idea") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        label = { Text("Hook / Idea Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newBody,
                        onValueChange = { newBody = it },
                        label = { Text("Notes or Shot List") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        cameraRepository.upsertIdea(
                            CreatorIdea(
                                id = "idea_${UUID.randomUUID().toString().take(8)}",
                                title = newTitle.ifBlank { "New Video Idea" },
                                body = newBody
                            )
                        )
                    }
                    showAddIdeaDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddIdeaDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showAddScriptDialog) {
        AlertDialog(
            onDismissRequest = { showAddScriptDialog = false },
            title = { Text("New Teleprompter Script") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        label = { Text("Script Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newBody,
                        onValueChange = { newBody = it },
                        label = { Text("Script Body") },
                        minLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        cameraRepository.upsertScript(
                            TeleprompterScript(
                                id = "scr_${UUID.randomUUID().toString().take(8)}",
                                title = newTitle.ifBlank { "Untitled Script" },
                                body = newBody.ifBlank { "Write your talking points here." }
                            )
                        )
                    }
                    showAddScriptDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddScriptDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun EmptySavedStateCard(title: String, subtitle: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatSavedDate(epochMs: Long): String {
    if (epochMs <= 0L) return "Recent"
    return SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(epochMs))
}

private fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb) else "${bytes / 1024L} KB"
}
