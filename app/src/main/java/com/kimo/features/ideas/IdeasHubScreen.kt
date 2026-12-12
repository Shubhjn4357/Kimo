package com.kimo.features.ideas

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.kimo.R
import com.kimo.core.database.ProjectEntity
import com.kimo.core.model.MotionTemplatePreset
import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import com.kimo.core.ui.icons.AppIconSize
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.core.ui.icons.NavigationIcons
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSecondaryButton
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.components.kimoPressScale
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
import com.kimo.design.tokens.KimoStickySwatches
import com.kimo.feature.camera.data.repository.CameraStudioRepository
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CreatorIdea
import com.kimo.feature.camera.domain.model.RecordedTake
import com.kimo.feature.camera.domain.model.TeleprompterScript
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.UUID

enum class IdeasHubCategory {
    STICKIES,
    SAVED,
    COLLECTIONS
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun IdeasHubScreen(
    projects: List<ProjectEntity>,
    templatePresets: List<MotionTemplatePreset>,
    cameraRepository: CameraStudioRepository,
    hapticsEnabled: Boolean,
    onOpenCamera: () -> Unit,
    onOpenImportMedia: () -> Unit,
    onOpenProject: (String) -> Unit,
    onOpenTakeInEditor: (RecordedTake) -> Unit,
    onLaunchCameraWithScript: (String) -> Unit,
    onLaunchCameraWithFilter: (String) -> Unit,
    onUseTemplate: (MotionTemplatePreset) -> Unit,
    onOpenSavedVault: () -> Unit,
    onOpenClipStudio: () -> Unit,
    onOpenSettings: () -> Unit,
    onSyncShotListToStoryboard: (title: String, lines: List<String>) -> Unit = { _, _ -> },
    onGenerateAiScriptFromNotes: (notes: List<String>, onDone: (String?) -> Unit) -> Unit = { notes, onDone ->
        onDone(notes.joinToString("\n\n"))
    },
    onRefresh: suspend () -> Unit = { kotlinx.coroutines.delay(280L) },
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    val ideas by cameraRepository.ideasFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val recordings by cameraRepository.recordingsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val scripts by cameraRepository.scriptsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val prefs by cameraRepository.preferencesFlow.collectAsStateWithLifecycle(initialValue = null)

    var activeCategory by rememberSaveable { mutableStateOf(IdeasHubCategory.STICKIES) }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCollection by rememberSaveable { mutableStateOf("All") }
    var editingIdea by remember { mutableStateOf<CreatorIdea?>(null) }
    var isEditorDrawerOpen by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var multiSelectMode by rememberSaveable { mutableStateOf(false) }
    var selectedIdeaIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedTakeIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBatchDeleteDialog by remember { mutableStateOf(false) }
    var showMoveCollectionDrawer by remember { mutableStateOf(false) }
    var isGeneratingAiScript by remember { mutableStateOf(false) }

    fun exitMultiSelect() {
        multiSelectMode = false
        selectedIdeaIds = emptySet()
        selectedTakeIds = emptySet()
    }

    BackHandler(enabled = multiSelectMode || activeCategory != IdeasHubCategory.STICKIES || searchExpanded) {
        if (multiSelectMode) {
            exitMultiSelect()
        } else if (searchExpanded) {
            searchExpanded = false
            searchQuery = ""
        } else {
            activeCategory = IdeasHubCategory.STICKIES
        }
    }

    val collections = remember(ideas) {
        val dynamic = ideas.map { it.collectionName.ifBlank { "General" } }.distinct().sorted()
        listOf("All") + dynamic
    }

    val filteredIdeas = remember(ideas, searchQuery, activeCategory, selectedCollection) {
        val query = searchQuery.trim()
        ideas.filter { idea ->
            val matchesCollection = activeCategory != IdeasHubCategory.COLLECTIONS ||
                selectedCollection == "All" ||
                idea.collectionName.equals(selectedCollection, ignoreCase = true)
            val matchesSearch = query.isBlank() ||
                idea.title.contains(query, ignoreCase = true) ||
                idea.body.contains(query, ignoreCase = true) ||
                idea.stickyOverlayNote.contains(query, ignoreCase = true) ||
                idea.collectionName.contains(query, ignoreCase = true)
            matchesCollection && matchesSearch
        }
    }

    val favoriteFilters = remember(prefs?.favoriteFilterIds) {
        val ids = prefs?.favoriteFilterIds.orEmpty()
        CameraFilterCatalog.presets.filter { it.id in ids }
    }
    val favoriteTemplates = remember(prefs?.favoriteTemplateIds, templatePresets) {
        val ids = prefs?.favoriteTemplateIds.orEmpty()
        templatePresets.filter { it.id in ids }
    }

    fun openNewIdeaDrawer(attachUri: String? = null) {
        val nextColor = KimoStickySwatches.presets[ideas.size % KimoStickySwatches.presets.size].paperHex
        editingIdea = CreatorIdea(
            id = "",
            title = "",
            body = "",
            linkedAssetPath = attachUri,
            stickyColorHex = nextColor,
            collectionName = if (selectedCollection != "All") selectedCollection else "General"
        )
        isEditorDrawerOpen = true
    }

    val attachVisualPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            openNewIdeaDrawer(attachUri = uri.toString())
        }
    }

    val context = LocalContext.current
    val quickVoiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrBlank()) {
                val nextColor = KimoStickySwatches.presets[ideas.size % KimoStickySwatches.presets.size].paperHex
                editingIdea = CreatorIdea(
                    id = "",
                    title = spoken.take(42),
                    body = spoken,
                    stickyColorHex = nextColor,
                    collectionName = "Voice Memos"
                )
                isEditorDrawerOpen = true
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
            .testTag("ideas_hub_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        val masonryColumns = when {
            maxWidth >= 900.dp -> 4
            maxWidth >= 600.dp -> 3
            else -> 2
        }

        Column(
            modifier = Modifier
                .widthIn(max = 980.dp)
                .fillMaxSize()
                .padding(horizontal = KimoSpacing.md)
        ) {
            Spacer(modifier = Modifier.height(KimoSpacing.sm))

            // Top Header (switches to Multi-Select Batch Action Bar on long-press or Select tap)
            val totalSelected = selectedIdeaIds.size + selectedTakeIds.size
            if (multiSelectMode) {
                val selectedIdeasList = ideas.filter { it.id in selectedIdeaIds }
                val allIdeasSelected = filteredIdeas.isNotEmpty() && filteredIdeas.all { it.id in selectedIdeaIds }
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ideas_multiselect_header")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                StudioIconButton(
                                    icon = AppIcons.Close,
                                    contentDescription = "Exit multi-select",
                                    onClick = { exitMultiSelect() },
                                    containerColor = Color.Transparent,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "ideas_multiselect_close"
                                )
                                Text(
                                    text = "$totalSelected selected",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            com.kimo.design.components.StudioBorderlessButton(
                                text = if (allIdeasSelected) "Clear" else "Select All",
                                onClick = {
                                    selectedIdeaIds = if (allIdeasSelected) {
                                        emptySet()
                                    } else {
                                        filteredIdeas.map { it.id }.toSet()
                                    }
                                    if (allIdeasSelected) selectedTakeIds = emptySet()
                                },
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                hapticsEnabled = hapticsEnabled,
                                testTag = "ideas_multiselect_select_all"
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (selectedIdeasList.isNotEmpty()) {
                                com.kimo.design.components.StudioBorderlessButton(
                                    text = if (isGeneratingAiScript) "Writing…" else "AI Script",
                                    selected = true,
                                    enabled = !isGeneratingAiScript,
                                    onClick = {
                                        isGeneratingAiScript = true
                                        val texts = selectedIdeasList.map { idea ->
                                            listOf(idea.title, idea.body, idea.stickyOverlayNote)
                                                .filter { it.isNotBlank() }
                                                .joinToString(" — ")
                                        }
                                        onGenerateAiScriptFromNotes(texts) { generated ->
                                            isGeneratingAiScript = false
                                            if (!generated.isNullOrBlank()) {
                                                onLaunchCameraWithScript(generated)
                                            }
                                            exitMultiSelect()
                                        }
                                    },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "ideas_multiselect_ai_script"
                                )
                                com.kimo.design.components.StudioBorderlessButton(
                                    text = if (selectedIdeasList.all { it.isPinned }) "Unpin" else "Pin",
                                    onClick = {
                                        val targetPinned = !selectedIdeasList.all { it.isPinned }
                                        scope.launch {
                                            selectedIdeasList.forEach { idea ->
                                                cameraRepository.upsertIdea(idea.copy(isPinned = targetPinned))
                                            }
                                        }
                                        exitMultiSelect()
                                    },
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "ideas_multiselect_pin"
                                )
                                com.kimo.design.components.StudioBorderlessButton(
                                    text = "Move",
                                    onClick = { showMoveCollectionDrawer = true },
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "ideas_multiselect_move"
                                )
                            }
                            if (selectedTakeIds.size == 1 && selectedIdeaIds.isEmpty()) {
                                val singleTake = recordings.firstOrNull { it.id in selectedTakeIds }
                                if (singleTake != null) {
                                    com.kimo.design.components.StudioBorderlessButton(
                                        text = "Edit",
                                        onClick = {
                                            onOpenTakeInEditor(singleTake)
                                            exitMultiSelect()
                                        },
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        hapticsEnabled = hapticsEnabled
                                    )
                                }
                            }
                            com.kimo.design.components.StudioBorderlessButton(
                                text = "Delete",
                                enabled = totalSelected > 0,
                                onClick = { showBatchDeleteDialog = true },
                                tint = MaterialTheme.colorScheme.error,
                                hapticsEnabled = hapticsEnabled,
                                testTag = "ideas_multiselect_delete"
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.ideas_title),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (filteredIdeas.isNotEmpty() || recordings.isNotEmpty()) {
                            com.kimo.design.components.StudioBorderlessButton(
                                text = "Select",
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    multiSelectMode = true
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "ideas_multiselect_toggle_btn"
                            )
                        }
                        StudioIconButton(
                            icon = AppIcons.Search,
                            contentDescription = "Search ideas",
                            onClick = {
                                searchExpanded = !searchExpanded
                                if (!searchExpanded) searchQuery = ""
                            },
                            tint = if (searchExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            containerColor = if (searchExpanded) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "ideas_search_btn"
                        )
                        StudioIconButton(
                            icon = AudioIcons.Microphone,
                            contentDescription = "Quick voice memo note",
                            onClick = {
                                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak a hook, script line, or shot idea")
                                }
                                if (intent.resolveActivity(context.packageManager) != null) {
                                    runCatching { quickVoiceLauncher.launch(intent) }.onFailure { openNewIdeaDrawer() }
                                } else {
                                    openNewIdeaDrawer()
                                }
                            },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            tint = MaterialTheme.colorScheme.primary,
                            hapticsEnabled = hapticsEnabled,
                            testTag = "ideas_quick_voice_btn"
                        )
                        StudioIconButton(
                            icon = AppIcons.Add,
                            contentDescription = stringResource(R.string.ideas_new_sticky),
                            onClick = { openNewIdeaDrawer() },
                            tint = MaterialTheme.colorScheme.onPrimary,
                            containerColor = MaterialTheme.colorScheme.primary,
                            hapticsEnabled = hapticsEnabled,
                            testTag = "ideas_new_btn"
                        )
                        StudioIconButton(
                            icon = NavigationIcons.Settings,
                            contentDescription = stringResource(R.string.nav_settings),
                            onClick = onOpenSettings,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            tint = MaterialTheme.colorScheme.onSurface,
                            hapticsEnabled = hapticsEnabled,
                            testTag = "ideas_settings_btn"
                        )
                    }
                }
            }

            AnimatedVisibility(visible = searchExpanded) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search stickies, hooks, collections…") },
                    leadingIcon = {
                        Icon(AppIcons.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            StudioIconButton(
                                icon = AppIcons.Close,
                                contentDescription = "Clear search",
                                onClick = { searchQuery = "" },
                                hapticsEnabled = hapticsEnabled
                            )
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = KimoSpacing.xs)
                        .testTag("ideas_search_input")
                )
            }

            Spacer(modifier = Modifier.height(KimoSpacing.md))

            // 3 Top Category Action Tiles: Stickies | Saved | Collections
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(KimoSpacing.md)
            ) {
                IdeasCategoryTile(
                    title = stringResource(R.string.ideas_tile_stickies),
                    icon = if (activeCategory == IdeasHubCategory.STICKIES) NavigationIcons.IdeasSelected else NavigationIcons.Ideas,
                    selected = activeCategory == IdeasHubCategory.STICKIES,
                    badgeCount = ideas.size.takeIf { it > 0 },
                    onClick = {
                        KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                        activeCategory = IdeasHubCategory.STICKIES
                    },
                    testTag = "ideas_tile_stickies",
                    modifier = Modifier.weight(1f)
                )
                IdeasCategoryTile(
                    title = stringResource(R.string.ideas_tile_saved),
                    icon = if (activeCategory == IdeasHubCategory.SAVED) NavigationIcons.InspirationSelected else NavigationIcons.Inspiration,
                    selected = activeCategory == IdeasHubCategory.SAVED,
                    badgeCount = (recordings.size + scripts.size).takeIf { it > 0 },
                    onClick = {
                        KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                        activeCategory = IdeasHubCategory.SAVED
                    },
                    testTag = "ideas_tile_saved",
                    modifier = Modifier.weight(1f)
                )
                IdeasCategoryTile(
                    title = stringResource(R.string.ideas_tile_collections),
                    icon = if (activeCategory == IdeasHubCategory.COLLECTIONS) NavigationIcons.CollectionsSelected else NavigationIcons.Collections,
                    selected = activeCategory == IdeasHubCategory.COLLECTIONS,
                    badgeCount = (collections.size - 1).takeIf { it > 0 },
                    onClick = {
                        KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                        activeCategory = IdeasHubCategory.COLLECTIONS
                    },
                    testTag = "ideas_tile_collections",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(KimoSpacing.md))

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
                    .testTag("ideas_pull_refresh")
            ) {
                when (activeCategory) {
                    IdeasHubCategory.STICKIES, IdeasHubCategory.COLLECTIONS -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            if (activeCategory == IdeasHubCategory.COLLECTIONS) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = KimoSpacing.sm)
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    collections.forEach { col ->
                                        StudioSelectableChip(
                                            label = col,
                                            selected = selectedCollection.equals(col, ignoreCase = true),
                                            onClick = { selectedCollection = col },
                                            hapticsEnabled = hapticsEnabled,
                                            testTag = "ideas_collection_${col.lowercase().replace(" ", "_")}"
                                        )
                                    }
                                }
                            }

                            if (filteredIdeas.isEmpty() && recordings.isEmpty()) {
                                IdeasEmptyHubSection(
                                    hapticsEnabled = hapticsEnabled,
                                    onNewSticky = { openNewIdeaDrawer() },
                                    onAttachVisual = {
                                        attachVisualPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                        )
                                    },
                                    onOpenCamera = onOpenCamera
                                )
                            } else {
                                LazyVerticalStaggeredGrid(
                                    columns = StaggeredGridCells.Fixed(masonryColumns),
                                    verticalItemSpacing = 12.dp,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    contentPadding = PaddingValues(bottom = 112.dp),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .testTag("ideas_masonry_grid")
                                ) {
                                    items(filteredIdeas, key = { it.id }) { idea ->
                                        val isSelectedIdea = idea.id in selectedIdeaIds
                                        fun toggleIdeaSelection() {
                                            selectedIdeaIds = if (isSelectedIdea) {
                                                selectedIdeaIds - idea.id
                                            } else {
                                                selectedIdeaIds + idea.id
                                            }
                                            if (selectedIdeaIds.isEmpty() && selectedTakeIds.isEmpty()) {
                                                multiSelectMode = false
                                            }
                                        }
                                        if (!idea.linkedAssetPath.isNullOrBlank()) {
                                            MediaIdeaMasonryCard(
                                                idea = idea,
                                                selected = isSelectedIdea,
                                                onClick = {
                                                    if (multiSelectMode) {
                                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                        toggleIdeaSelection()
                                                    } else {
                                                        editingIdea = idea
                                                        isEditorDrawerOpen = true
                                                    }
                                                },
                                                onLongPress = {
                                                    KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                                                    multiSelectMode = true
                                                    selectedIdeaIds = selectedIdeaIds + idea.id
                                                }
                                            )
                                        } else {
                                            StickyNoteMasonryCard(
                                                idea = idea,
                                                selected = isSelectedIdea,
                                                onClick = {
                                                    if (multiSelectMode) {
                                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                        toggleIdeaSelection()
                                                    } else {
                                                        editingIdea = idea
                                                        isEditorDrawerOpen = true
                                                    }
                                                },
                                                onLongPress = {
                                                    KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                                                    multiSelectMode = true
                                                    selectedIdeaIds = selectedIdeaIds + idea.id
                                                }
                                            )
                                        }
                                    }

                                    if (activeCategory == IdeasHubCategory.STICKIES && searchQuery.isBlank()) {
                                        items(recordings.take(6), key = { "take_${it.id}" }) { take ->
                                            val isSelectedTake = take.id in selectedTakeIds
                                            TakeReferenceMasonryCard(
                                                take = take,
                                                selected = isSelectedTake,
                                                onEditInStudio = {
                                                    if (multiSelectMode) {
                                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                        selectedTakeIds = if (isSelectedTake) {
                                                            selectedTakeIds - take.id
                                                        } else {
                                                            selectedTakeIds + take.id
                                                        }
                                                        if (selectedIdeaIds.isEmpty() && selectedTakeIds.isEmpty()) {
                                                            multiSelectMode = false
                                                        }
                                                    } else {
                                                        onOpenTakeInEditor(take)
                                                    }
                                                },
                                                onLongPress = {
                                                    KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                                                    multiSelectMode = true
                                                    selectedTakeIds = selectedTakeIds + take.id
                                                },
                                                onPinAsIdea = {
                                                    openNewIdeaDrawer(attachUri = take.filePath)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    IdeasHubCategory.SAVED -> {
                        SavedVaultHubSection(
                            projects = projects,
                            recordings = recordings,
                            scripts = scripts,
                            favoriteFiltersCount = favoriteFilters.size,
                            favoriteTemplates = favoriteTemplates,
                            hapticsEnabled = hapticsEnabled,
                            onOpenProject = onOpenProject,
                            onOpenTakeInEditor = onOpenTakeInEditor,
                            onLaunchCameraWithScript = onLaunchCameraWithScript,
                            onLaunchCameraWithFilter = {
                                val first = favoriteFilters.firstOrNull()
                                if (first != null) onLaunchCameraWithFilter(first.id) else onOpenCamera()
                            },
                            onUseTemplate = onUseTemplate,
                            onOpenFullSavedLibrary = onOpenSavedVault,
                            onOpenClipStudio = onOpenClipStudio,
                            onOpenImportMedia = onOpenImportMedia
                        )
                    }
                }
            }
        }
    }

    if (showBatchDeleteDialog && (selectedIdeaIds.isNotEmpty() || selectedTakeIds.isNotEmpty())) {
        val count = selectedIdeaIds.size + selectedTakeIds.size
        com.kimo.design.components.StudioAlertDialog(
            title = "Delete $count selected item${if (count == 1) "" else "s"}?",
            body = "Selected sticky notes and takes will be permanently removed.",
            confirmLabel = "Delete",
            dismissLabel = stringResource(R.string.action_cancel),
            isDestructive = true,
            onConfirm = {
                val delIdeas = selectedIdeaIds.toSet()
                val delTakes = recordings.filter { it.id in selectedTakeIds }
                scope.launch {
                    delIdeas.forEach { id -> cameraRepository.deleteIdea(id) }
                    delTakes.forEach { take ->
                        runCatching { File(take.filePath).delete() }
                        take.thumbnailPath?.let { runCatching { File(it).delete() } }
                        cameraRepository.deleteRecording(take.id)
                    }
                }
                showBatchDeleteDialog = false
                exitMultiSelect()
            },
            onDismiss = { showBatchDeleteDialog = false },
            hapticsEnabled = hapticsEnabled
        )
    }

    if (showMoveCollectionDrawer && selectedIdeaIds.isNotEmpty()) {
        val targetCollections = remember(collections) {
            (collections.filter { it != "All" } + listOf("General", "Hooks", "Reels", "Scripts", "Voice Memos"))
                .distinct()
        }
        StudioBottomDrawer(onDismiss = { showMoveCollectionDrawer = false }) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
            ) {
                Text(
                    text = "Move ${selectedIdeaIds.size} notes to collection",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    targetCollections.forEach { target ->
                        StudioSelectableChip(
                            label = target,
                            selected = false,
                            onClick = {
                                val moving = ideas.filter { it.id in selectedIdeaIds }
                                scope.launch {
                                    moving.forEach { idea ->
                                        cameraRepository.upsertIdea(idea.copy(collectionName = target))
                                    }
                                }
                                showMoveCollectionDrawer = false
                                exitMultiSelect()
                            },
                            hapticsEnabled = hapticsEnabled
                        )
                    }
                }
            }
        }
    }

    val activeEditIdea = editingIdea
    if (isEditorDrawerOpen && activeEditIdea != null) {
        IdeaEditorBottomDrawer(
            initialIdea = activeEditIdea,
            existingCollections = collections.filter { it != "All" },
            projects = projects,
            hapticsEnabled = hapticsEnabled,
            onDismiss = {
                isEditorDrawerOpen = false
                editingIdea = null
            },
            onSave = { updated ->
                scope.launch {
                    cameraRepository.upsertIdea(
                        updated.copy(
                            id = updated.id.ifBlank { "idea_${UUID.randomUUID().toString().take(8)}" }
                        )
                    )
                }
                isEditorDrawerOpen = false
                editingIdea = null
            },
            onDelete = if (activeEditIdea.id.isNotBlank()) {
                {
                    scope.launch { cameraRepository.deleteIdea(activeEditIdea.id) }
                    isEditorDrawerOpen = false
                    editingIdea = null
                }
            } else {
                null
            },
            onSendToTeleprompter = { title, body ->
                scope.launch {
                    val saved = cameraRepository.upsertScript(
                        TeleprompterScript(
                            id = "scr_${UUID.randomUUID().toString().take(8)}",
                            title = title.ifBlank { "Idea Script" },
                            body = body.ifBlank { title }
                        )
                    )
                    isEditorDrawerOpen = false
                    editingIdea = null
                    onLaunchCameraWithScript(saved.id)
                }
            },
            onSyncToStoryboard = { title, body ->
                val lines = body.lines()
                    .map { it.removePrefix("[ ]").removePrefix("[x]").removePrefix("[X]").removePrefix("-").trim() }
                    .filter { it.isNotBlank() }
                if (lines.isNotEmpty()) {
                    isEditorDrawerOpen = false
                    editingIdea = null
                    onSyncShotListToStoryboard(title.ifBlank { "Shot List" }, lines)
                }
            },
            onOpenLinkedProject = { projectId ->
                isEditorDrawerOpen = false
                editingIdea = null
                onOpenProject(projectId)
            }
        )
    }
}

@Composable
private fun IdeasCategoryTile(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    badgeCount: Int?,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    if (selected) {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                )
                .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    },
                    shape = RoundedCornerShape(18.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(AppIconSize.Lg)
            )
            if (badgeCount != null) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    Text(
                        text = badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StickyNoteMasonryCard(
    idea: CreatorIdea,
    selected: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val paperColor = KimoStickySwatches.paperColorFor(idea.stickyColorHex)
    val inkColor = KimoStickySwatches.DarkInk
    val foldCornerPx = 18.dp
    val cardShape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 148.dp)
            .kimoPressScale(interactionSource, pressedScale = 0.965f)
            .clip(cardShape)
            .background(paperColor)
            .then(
                if (selected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, cardShape) else Modifier
            )
            .drawWithContent {
                drawContent()
                val fold = foldCornerPx.toPx()
                val w = size.width
                val h = size.height
                val creasePath = Path().apply {
                    moveTo(w - fold, h)
                    lineTo(w - fold, h - fold)
                    lineTo(w, h - fold)
                    close()
                }
                drawPath(creasePath, color = KimoStickySwatches.FoldShadow)
                val maskPath = Path().apply {
                    moveTo(w - fold, h)
                    lineTo(w, h - fold)
                    lineTo(w, h)
                    close()
                }
                drawPath(maskPath, color = Color.Black.copy(alpha = 0.35f))
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
                onLongClick = onLongPress
            )
            .padding(16.dp)
            .testTag("idea_sticky_card_${idea.id}")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (idea.collectionName.isNotBlank() && idea.collectionName != "General") {
                    Surface(
                        shape = CircleShape,
                        color = inkColor.copy(alpha = 0.1f)
                    ) {
                        Text(
                            text = idea.collectionName,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = inkColor.copy(alpha = 0.8f),
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                if (idea.isPinned || idea.isFavorite) {
                    Icon(
                        imageVector = if (idea.isPinned) AppIcons.PinFilled else AppIcons.StarFilled,
                        contentDescription = null,
                        tint = inkColor.copy(alpha = 0.72f),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Text(
                text = idea.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = inkColor,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )

            if (idea.body.isNotBlank()) {
                Text(
                    text = idea.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = inkColor.copy(alpha = 0.82f),
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Shot-list progress / Script reading time / Project link footer chips
            val wordCount = remember(idea.body) {
                idea.body.trim().split(Regex("\\s+")).count { it.isNotBlank() }
            }
            val shotLines = remember(idea.body, idea.isShotList) {
                val nonEmpty = idea.body.lines().map { it.trim() }.filter { it.isNotEmpty() }
                if (idea.isShotList || nonEmpty.any { it.startsWith("[ ]") || it.startsWith("[x]") || it.startsWith("[X]") }) {
                    val done = nonEmpty.count { it.startsWith("[x]", ignoreCase = true) }
                    done to nonEmpty.size
                } else null
            }
            if (shotLines != null || wordCount >= 8 || !idea.linkedProjectId.isNullOrBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (shotLines != null) {
                        Surface(
                            shape = CircleShape,
                            color = inkColor.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "☑ ${shotLines.first}/${shotLines.second}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = inkColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    } else if (wordCount >= 8) {
                        val sec = ((wordCount / 140.0) * 60.0).toInt().coerceAtLeast(3)
                        Surface(
                            shape = CircleShape,
                            color = inkColor.copy(alpha = 0.10f)
                        ) {
                            Text(
                                text = "~${sec}s read",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = inkColor.copy(alpha = 0.85f),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (!idea.linkedProjectId.isNullOrBlank()) {
                        Surface(
                            shape = CircleShape,
                            color = inkColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "Linked",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = inkColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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
private fun MediaIdeaMasonryCard(
    idea: CreatorIdea,
    selected: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit
) {
    val context = LocalContext.current
    val interactionSource = remember { MutableInteractionSource() }
    val rawPath = idea.linkedAssetPath.orEmpty().trim()
    val isVideoPath = remember(rawPath) {
        val lower = rawPath.lowercase()
        lower.endsWith(".mp4") || lower.endsWith(".mov") || lower.endsWith(".mkv") || lower.endsWith(".webm")
    }
    val model: Any? = remember(rawPath, isVideoPath) {
        if (rawPath.isEmpty() || isVideoPath) null
        else if (rawPath.startsWith("/")) File(rawPath)
        else runCatching { Uri.parse(rawPath) }.getOrNull()
    }
    val imageRequest = remember(model, context) {
        model?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(360, 480)
                .crossfade(false)
                .build()
        }
    }
    var loadFailed by remember(rawPath) { mutableStateOf(false) }
    val overlayText = idea.stickyOverlayNote.ifBlank { idea.body.take(56) }
    val paperColor = KimoStickySwatches.paperColorFor(idea.stickyColorHex)
    val cardShape = RoundedCornerShape(18.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.72f)
            .kimoPressScale(interactionSource, pressedScale = 0.965f)
            .clip(cardShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .then(if (selected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, cardShape) else Modifier)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
                onLongClick = onLongPress
            )
            .testTag("idea_media_card_${idea.id}")
    ) {
        if (imageRequest != null && !loadFailed) {
            AsyncImage(
                model = imageRequest,
                contentDescription = idea.title,
                contentScale = ContentScale.Crop,
                onError = { loadFailed = true },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(paperColor.copy(alpha = 0.24f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isVideoPath) MediaIcons.FilmSlate else MediaIcons.Gallery,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(34.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.24f))
        )

        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (idea.isPinned) {
                Icon(
                    imageVector = AppIcons.PinFilled,
                    contentDescription = "Pinned",
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = idea.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (overlayText.isNotBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .widthIn(max = 128.dp)
                    .graphicsLayer { rotationZ = -4f }
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 12.dp, bottomEnd = 3.dp))
                    .background(paperColor)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    text = overlayText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = KimoStickySwatches.DarkInk,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TakeReferenceMasonryCard(
    take: RecordedTake,
    selected: Boolean,
    onEditInStudio: () -> Unit,
    onLongPress: () -> Unit,
    onPinAsIdea: () -> Unit
) {
    val context = LocalContext.current
    val interactionSource = remember { MutableInteractionSource() }
    val thumbPath = take.thumbnailPath?.trim()?.takeIf { it.isNotEmpty() }
    val thumbRequest = remember(thumbPath, context) {
        thumbPath?.let { path ->
            val data: Any? = if (path.startsWith("/")) File(path) else runCatching { Uri.parse(path) }.getOrNull()
            data?.let {
                ImageRequest.Builder(context)
                    .data(it)
                    .size(320, 420)
                    .crossfade(false)
                    .build()
            }
        }
    }
    var thumbFailed by remember(thumbPath) { mutableStateOf(false) }
    val secs = take.durationMs / 1000.0
    val cardShape = RoundedCornerShape(18.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.76f)
            .kimoPressScale(interactionSource, pressedScale = 0.965f)
            .clip(cardShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .then(if (selected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, cardShape) else Modifier)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onEditInStudio,
                onLongClick = onLongPress
            )
            .testTag("idea_take_card_${take.id}")
    ) {
        if (thumbRequest != null && !thumbFailed) {
            AsyncImage(
                model = thumbRequest,
                contentDescription = "Recorded take",
                onError = { thumbFailed = true },
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = CameraIcons.VideoCamera,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(32.dp)
                    .align(Alignment.Center)
            )
        }

        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.65f),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        ) {
            Text(
                text = String.format(Locale.US, "%.1fs • %dfps", secs, take.fps),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }

        Surface(
            onClick = onPinAsIdea,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = AppIcons.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Note",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun IdeasEmptyHubSection(
    hapticsEnabled: Boolean,
    onNewSticky: () -> Unit,
    onAttachVisual: () -> Unit,
    onOpenCamera: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(KimoSpacing.md)
    ) {
        StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = KimoSpacing.sm),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = NavigationIcons.Ideas,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(38.dp)
                )
                Text(
                    text = stringResource(R.string.ideas_empty_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.ideas_empty_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudioPrimaryPillButton(
                        text = stringResource(R.string.ideas_new_sticky),
                        leadingIcon = AppIcons.Add,
                        onClick = onNewSticky,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "ideas_empty_new_sticky"
                    )
                    StudioSecondaryButton(
                        text = stringResource(R.string.ideas_attach_media),
                        leadingIcon = MediaIcons.Gallery,
                        onClick = onAttachVisual,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "ideas_empty_attach_visual"
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StudioSurfaceCard(
                onClick = onOpenCamera,
                modifier = Modifier
                    .weight(1f)
                    .testTag("ideas_empty_camera_shortcut")
            ) {
                Icon(
                    imageVector = NavigationIcons.CameraRing,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Shoot a Take",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Use teleprompter or filters",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StudioSurfaceCard(
                onClick = onAttachVisual,
                modifier = Modifier
                    .weight(1f)
                    .testTag("ideas_empty_visual_shortcut")
            ) {
                Icon(
                    imageVector = MediaIcons.Image,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Pin Visual",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Overlay a hook sticky note",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SavedVaultHubSection(
    projects: List<ProjectEntity>,
    recordings: List<RecordedTake>,
    scripts: List<TeleprompterScript>,
    favoriteFiltersCount: Int,
    favoriteTemplates: List<MotionTemplatePreset>,
    hapticsEnabled: Boolean,
    onOpenProject: (String) -> Unit,
    onOpenTakeInEditor: (RecordedTake) -> Unit,
    onLaunchCameraWithScript: (String) -> Unit,
    onLaunchCameraWithFilter: () -> Unit,
    onUseTemplate: (MotionTemplatePreset) -> Unit,
    onOpenFullSavedLibrary: () -> Unit,
    onOpenClipStudio: () -> Unit,
    onOpenImportMedia: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("ideas_saved_vault"),
        contentPadding = PaddingValues(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.ideas_saved_vault_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StudioSecondaryButton(
                            text = "Open Full Vault",
                            leadingIcon = NavigationIcons.Saved,
                            onClick = onOpenFullSavedLibrary,
                            hapticsEnabled = hapticsEnabled,
                            testTag = "ideas_open_full_saved"
                        )
                        StudioSecondaryButton(
                            text = "Smart Clip Studio",
                            leadingIcon = NavigationIcons.ClipStudio,
                            onClick = onOpenClipStudio,
                            hapticsEnabled = hapticsEnabled,
                            testTag = "ideas_open_clip_studio"
                        )
                        StudioSecondaryButton(
                            text = "Import Media",
                            leadingIcon = MediaIcons.Gallery,
                            onClick = onOpenImportMedia,
                            hapticsEnabled = hapticsEnabled,
                            testTag = "ideas_saved_import"
                        )
                    }
                }
            }
        }

        if (recordings.isNotEmpty()) {
            item {
                Text(
                    text = "Recorded Takes (${recordings.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            items(recordings.take(8), key = { "saved_take_${it.id}" }) { take ->
                StudioSurfaceCard(
                    onClick = { onOpenTakeInEditor(take) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val thumb = take.thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center
                        ) {
                            if (thumb != null) {
                                AsyncImage(
                                    model = thumb,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(CameraIcons.VideoCamera, contentDescription = null)
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = String.format(Locale.US, "Take • %.1fs (%dx%d)", take.durationMs / 1000.0, take.width, take.height),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${take.fps}fps • ${take.speedMultiplier}x",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StudioBorderlessButton(
                            text = "Edit",
                            selected = true,
                            onClick = { onOpenTakeInEditor(take) },
                            hapticsEnabled = hapticsEnabled
                        )
                    }
                }
            }
        }

        if (scripts.isNotEmpty()) {
            item {
                Text(
                    text = "Teleprompter Scripts (${scripts.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            items(scripts.take(6), key = { "saved_scr_${it.id}" }) { script ->
                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(CameraIcons.Teleprompter, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(script.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = script.body.replace('\n', ' '),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        StudioBorderlessButton(
                            text = "Read",
                            selected = true,
                            onClick = { onLaunchCameraWithScript(script.id) },
                            hapticsEnabled = hapticsEnabled
                        )
                    }
                }
            }
        }

        if (projects.isNotEmpty()) {
            item {
                Text(
                    text = "Recent Drafts (${projects.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            items(projects.take(4), key = { "saved_proj_${it.id}" }) { project ->
                StudioSurfaceCard(
                    onClick = { onOpenProject(project.id) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(project.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "${project.aspectRatioLabel} • ${project.resolutionLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StudioBorderlessButton(
                            text = "Open",
                            selected = true,
                            onClick = { onOpenProject(project.id) },
                            hapticsEnabled = hapticsEnabled
                        )
                    }
                }
            }
        }

        if (favoriteFiltersCount > 0 || favoriteTemplates.isNotEmpty()) {
            item {
                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Pinned Looks & Templates", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "$favoriteFiltersCount camera looks • ${favoriteTemplates.size} templates",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StudioBorderlessButton(
                            text = "Launch",
                            selected = true,
                            onClick = {
                                val tpl = favoriteTemplates.firstOrNull()
                                if (tpl != null) onUseTemplate(tpl) else onLaunchCameraWithFilter()
                            },
                            hapticsEnabled = hapticsEnabled
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IdeaEditorBottomDrawer(
    initialIdea: CreatorIdea,
    existingCollections: List<String>,
    projects: List<ProjectEntity> = emptyList(),
    hapticsEnabled: Boolean,
    onDismiss: () -> Unit,
    onSave: (CreatorIdea) -> Unit,
    onDelete: (() -> Unit)?,
    onSendToTeleprompter: (String, String) -> Unit,
    onSyncToStoryboard: (String, String) -> Unit = { _, _ -> },
    onOpenLinkedProject: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var title by remember(initialIdea) { mutableStateOf(initialIdea.title) }
    var body by remember(initialIdea) { mutableStateOf(initialIdea.body) }
    var overlayNote by remember(initialIdea) { mutableStateOf(initialIdea.stickyOverlayNote) }
    var collectionName by remember(initialIdea) { mutableStateOf(initialIdea.collectionName.ifBlank { "General" }) }
    var stickyHex by remember(initialIdea) { mutableLongStateOf(initialIdea.stickyColorHex) }
    var isPinned by remember(initialIdea) { mutableStateOf(initialIdea.isPinned) }
    var isFavorite by remember(initialIdea) { mutableStateOf(initialIdea.isFavorite) }
    var linkedAssetPath by remember(initialIdea) { mutableStateOf(initialIdea.linkedAssetPath) }
    var isShotList by remember(initialIdea) { mutableStateOf(initialIdea.isShotList) }
    var linkedProjectId by remember(initialIdea) { mutableStateOf(initialIdea.linkedProjectId) }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            linkedAssetPath = uri.toString()
        }
    }

    val voiceMemoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrBlank()) {
                val formatted = if (isShotList) "[ ] $spoken" else spoken
                body = if (body.isBlank()) formatted else "$body\n$formatted"
                if (title.isBlank()) title = spoken.take(36)
            }
        }
    }

    val wordCount = remember(body) {
        body.trim().split(Regex("\\s+")).count { it.isNotBlank() }
    }
    val estReadSeconds = remember(wordCount) {
        if (wordCount == 0) 0 else ((wordCount / 140.0) * 60.0).toInt().coerceAtLeast(2)
    }

    val suggestedCollections = remember(existingCollections) {
        (listOf("General", "Hooks", "B-Roll", "Scripts", "Shot Lists") + existingCollections).distinct()
    }

    StudioBottomDrawer(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = KimoSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (initialIdea.id.isBlank()) {
                        stringResource(R.string.ideas_editor_title_new)
                    } else {
                        stringResource(R.string.ideas_editor_title_edit)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    StudioIconButton(
                        icon = AudioIcons.Microphone,
                        contentDescription = "Dictate voice memo",
                        onClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Dictate note or shot item")
                            }
                            if (intent.resolveActivity(context.packageManager) != null) {
                                runCatching { voiceMemoLauncher.launch(intent) }
                            }
                        },
                        tint = MaterialTheme.colorScheme.primary,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "idea_editor_voice_memo_btn"
                    )
                    StudioIconButton(
                        icon = if (isPinned) AppIcons.PinFilled else AppIcons.Pin,
                        contentDescription = "Pin idea",
                        onClick = { isPinned = !isPinned },
                        tint = if (isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        hapticsEnabled = hapticsEnabled
                    )
                    StudioIconButton(
                        icon = if (isFavorite) AppIcons.StarFilled else AppIcons.Star,
                        contentDescription = "Favorite idea",
                        onClick = { isFavorite = !isFavorite },
                        tint = if (isFavorite) KimoDesign.colors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                        hapticsEnabled = hapticsEnabled
                    )
                    if (onDelete != null) {
                        StudioIconButton(
                            icon = AppIcons.Delete,
                            contentDescription = "Delete idea",
                            onClick = onDelete,
                            tint = MaterialTheme.colorScheme.error,
                            hapticsEnabled = hapticsEnabled
                        )
                    }
                }
            }

            // Live Script Timing + Shot-List Checklist toggle row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioSelectableChip(
                    label = if (isShotList) "☑ Shot List Mode" else "Shot List",
                    selected = isShotList,
                    onClick = {
                        isShotList = !isShotList
                        if (isShotList && body.isNotBlank()) {
                            body = body.lines().joinToString("\n") { line ->
                                val t = line.trim()
                                if (t.isEmpty() || t.startsWith("[ ]") || t.startsWith("[x]", ignoreCase = true)) line
                                else "[ ] $t"
                            }
                        }
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "idea_editor_shot_list_toggle"
                )
                Text(
                    text = if (wordCount > 0) "~${estReadSeconds}s • $wordCount w @ 140 WPM" else "0 words",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.testTag("idea_editor_script_timing")
                )
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Hook / Title") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("idea_editor_title_input")
            )

            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                label = { Text(if (isShotList) "Shot List (one shot per line)" else "Notes, Dialogue, or Script") },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("idea_editor_body_input")
            )

            // Interactive checklist toggles when Shot-List mode is enabled
            if (isShotList && body.isNotBlank()) {
                val lines = body.lines()
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    lines.forEachIndexed { idx, line ->
                        val trimmed = line.trim()
                        if (trimmed.isNotEmpty()) {
                            val checked = trimmed.startsWith("[x]", ignoreCase = true)
                            val cleanText = trimmed.removePrefix("[ ]").removePrefix("[x]").removePrefix("[X]").trim()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .clickable {
                                        val updated = lines.toMutableList()
                                        updated[idx] = if (checked) "[ ] $cleanText" else "[x] $cleanText"
                                        body = updated.joinToString("\n")
                                    }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (checked) AppIcons.CheckCircleFilled else AppIcons.Check,
                                    contentDescription = if (checked) "Completed shot" else "Pending shot",
                                    tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = cleanText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            if (!linkedAssetPath.isNullOrBlank()) {
                OutlinedTextField(
                    value = overlayNote,
                    onValueChange = { overlayNote = it },
                    label = { Text("Tilted Sticky Badge Note") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Link Note to an Editor Project
            if (projects.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Link to Project",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val activeLinkId = linkedProjectId
                        if (!activeLinkId.isNullOrBlank()) {
                            StudioBorderlessButton(
                                text = "Open Project",
                                selected = true,
                                onClick = { onOpenLinkedProject(activeLinkId) },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "idea_editor_open_linked_project"
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StudioSelectableChip(
                            label = "None",
                            selected = linkedProjectId.isNullOrBlank(),
                            onClick = { linkedProjectId = null },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "idea_editor_project_link_none"
                        )
                        projects.take(10).forEach { proj ->
                            StudioSelectableChip(
                                label = proj.name.take(18),
                                selected = linkedProjectId == proj.id,
                                onClick = { linkedProjectId = proj.id },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "idea_editor_project_link_${proj.id}"
                            )
                        }
                    }
                }
            }

            // Sticky note paper swatch strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                KimoStickySwatches.presets.forEach { swatch ->
                    val isSelected = stickyHex == swatch.paperHex
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(swatch.paperHex))
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.25f),
                                shape = CircleShape
                            )
                            .clickable { stickyHex = swatch.paperHex }
                    )
                }
            }

            // Collection chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                suggestedCollections.forEach { col ->
                    StudioSelectableChip(
                        label = col,
                        selected = collectionName.equals(col, ignoreCase = true),
                        onClick = { collectionName = col },
                        hapticsEnabled = hapticsEnabled
                    )
                }
            }

            // Visual attachment row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioSecondaryButton(
                    text = if (linkedAssetPath.isNullOrBlank()) stringResource(R.string.ideas_attach_media) else "Change Visual",
                    leadingIcon = MediaIcons.Gallery,
                    onClick = {
                        mediaPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    },
                    hapticsEnabled = hapticsEnabled,
                    modifier = Modifier.weight(1f)
                )
                if (isShotList && body.isNotBlank()) {
                    StudioSecondaryButton(
                        text = "Sync Storyboard",
                        leadingIcon = CameraIcons.VideoCamera,
                        onClick = { onSyncToStoryboard(title, body) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "idea_editor_sync_storyboard_btn",
                        modifier = Modifier.weight(1f)
                    )
                } else if (!linkedAssetPath.isNullOrBlank()) {
                    StudioBorderlessButton(
                        text = "Detach",
                        onClick = { linkedAssetPath = null },
                        hapticsEnabled = hapticsEnabled
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioSecondaryButton(
                    text = "Teleprompter",
                    leadingIcon = CameraIcons.Teleprompter,
                    onClick = { onSendToTeleprompter(title, body) },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "idea_editor_teleprompter_btn",
                    modifier = Modifier.weight(1f)
                )
                StudioPrimaryPillButton(
                    text = stringResource(R.string.action_save),
                    onClick = {
                        onSave(
                            initialIdea.copy(
                                title = title.ifBlank { "Untitled Sticky" },
                                body = body,
                                stickyOverlayNote = overlayNote,
                                collectionName = collectionName.ifBlank { "General" },
                                stickyColorHex = stickyHex,
                                isPinned = isPinned,
                                isFavorite = isFavorite,
                                linkedAssetPath = linkedAssetPath,
                                isShotList = isShotList,
                                linkedProjectId = linkedProjectId
                            )
                        )
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "idea_editor_save_btn",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
