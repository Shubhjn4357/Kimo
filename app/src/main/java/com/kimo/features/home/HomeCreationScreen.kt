package com.kimo.features.home

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.kimo.R
import com.kimo.core.database.AppSettings
import com.kimo.core.database.ModelRegistryEntity
import com.kimo.core.database.ProjectEntity
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.CreationMode
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.LocalModelSpec
import com.kimo.core.model.ModelCategory
import com.kimo.core.model.ModelInstallStatus
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.core.ui.icons.NavigationIcons
import com.kimo.design.components.StudioAlertDialog
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioDropdownPill
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSegmentedCapsule
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
import com.kimo.feature.camera.domain.model.RecordedTake
import java.io.File
import java.util.Locale

private data class HomeModelChoice(
    val id: String?,
    val category: ModelCategory?,
    val displayLabel: String
)

/**
 * Simple, calm, creator-first Home screen:
 * - Clean header + 2 primary actions (New Project & Pro Camera)
 * - Compact secondary shortcuts (Teleprompter, Templates)
 * - Continue Editing card (when a recent project exists)
 * - Recent Projects strip with visual covers & multi-select
 * - Recent Camera Takes strip (when takes exist)
 * - Quiet collapsible Script & Project Options accordion (collapsed by default)
 */
@Composable
fun HomeCreationScreen(
    settings: AppSettings,
    recentProjects: List<ProjectEntity>,
    modelCatalog: List<LocalModelSpec>,
    modelStates: List<ModelRegistryEntity>,
    stagedMediaCount: Int,
    onOpenBulkUpload: () -> Unit,
    onCreateProject: (
        title: String,
        notes: String,
        mode: CreationMode,
        aspect: AspectRatioPreset,
        resolution: ExportResolution,
        noiseClean: Boolean,
        presetId: String?
    ) -> Unit,
    onOpenProject: (String) -> Unit,
    onViewAllProjects: () -> Unit,
    onSelectAsrModel: (String?) -> Unit = {},
    onSelectVisionModel: (String?) -> Unit = {},
    recentTakes: List<RecordedTake> = emptyList(),
    onLaunchProCamera: () -> Unit = {},
    onLaunchTeleprompter: () -> Unit = {},
    onSendToTeleprompter: (String) -> Unit = {},
    onOpenTemplates: () -> Unit = {},
    onLaunchScreenRecorder: () -> Unit = {},
    onOpenTakeInEditor: (RecordedTake) -> Unit = {},
    onDeleteProjects: (Set<String>) -> Unit = {},
    onDuplicateProjects: (Set<String>) -> Unit = {},
    onToggleFavoriteProjects: (Set<String>) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme

    var homeMultiSelectMode by rememberSaveable { mutableStateOf(false) }
    var selectedProjectIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }

    BackHandler(enabled = homeMultiSelectMode) {
        homeMultiSelectMode = false
        selectedProjectIds = emptySet()
    }

    var selectedMode by rememberSaveable { mutableStateOf(CreationMode.VIDEO_EDIT) }
    var promptNotes by rememberSaveable { mutableStateOf("") }
    var selectedAspect by rememberSaveable(settings.defaultAspectRatio) {
        mutableStateOf(settings.defaultAspectRatio)
    }
    var selectedResolution by rememberSaveable(settings.defaultResolution) {
        mutableStateOf(settings.defaultResolution)
    }
    var noiseCleanEnabled by rememberSaveable(settings.defaultNoiseCleanEnabled) {
        mutableStateOf(settings.defaultNoiseCleanEnabled)
    }
    var showProjectOptions by rememberSaveable { mutableStateOf(false) }
    var showModelDropdown by remember { mutableStateOf(false) }
    var showVoiceFallbackDialog by remember { mutableStateOf(false) }
    var voiceDraftInput by rememberSaveable { mutableStateOf("") }

    val modelChoices = remember(modelCatalog, modelStates) {
        val statusById = modelStates.associateBy { it.id }
        val noneChoice = HomeModelChoice(
            id = null,
            category = null,
            displayLabel = "None — Ask per task"
        )
        val catalogItems = modelCatalog.map { spec ->
            val installed = statusById[spec.id]?.installStatus == ModelInstallStatus.INSTALLED.name
            val compactName = spec.name.substringBefore("(").trim()
            val badge = if (installed) "Installed" else spec.version
            HomeModelChoice(
                id = spec.id,
                category = spec.category,
                displayLabel = "$compactName ($badge)"
            )
        }
        listOf(noneChoice) + catalogItems
    }

    val persistedModelId = settings.selectedAsrModelId ?: settings.selectedVisionModelId
    var selectedModelId by rememberSaveable(persistedModelId) { mutableStateOf(persistedModelId) }
    val selectedModel = remember(modelChoices, selectedModelId) {
        modelChoices.firstOrNull { it.id == selectedModelId } ?: modelChoices.first()
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrBlank()) {
                promptNotes = if (promptNotes.isBlank()) spoken else "$promptNotes\n$spoken"
            }
        }
    }

    fun launchVoiceScriptCapture() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your video script or scene idea")
        }
        if (intent.resolveActivity(context.packageManager) != null) {
            runCatching { speechLauncher.launch(intent) }
                .onFailure {
                    voiceDraftInput = ""
                    showVoiceFallbackDialog = true
                }
        } else {
            voiceDraftInput = ""
            showVoiceFallbackDialog = true
        }
    }

    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchVoiceScriptCapture()
        } else {
            voiceDraftInput = ""
            showVoiceFallbackDialog = true
        }
    }

    val formatOptions = listOf(
        AspectRatioPreset.PORTRAIT_9_16,
        AspectRatioPreset.PORTRAIT_3_4,
        AspectRatioPreset.SQUARE_1_1,
        AspectRatioPreset.LANDSCAPE_4_3,
        AspectRatioPreset.LANDSCAPE_16_9
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_creation_list"),
        contentPadding = PaddingValues(horizontal = KimoSpacing.md, vertical = KimoSpacing.md),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. Clean Minimal Header
        item(key = "home_simple_header") {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
            ) {
                Text(
                    text = "Kimo Studio",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onBackground
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Start a new edit or jump back into a project.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant
                )
            }
        }

        // 2. Primary 2-Action Hero Row (New Project + Pro Camera) & 2 Quiet Secondary Shortcuts
        item(key = "home_primary_actions") {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PrimaryActionTile(
                        title = if (stagedMediaCount > 0) "Open ($stagedMediaCount)" else "New Project",
                        subtitle = if (stagedMediaCount > 0) "Media ready" else "Import clips",
                        icon = if (stagedMediaCount > 0) AppIcons.Sparkle else AppIcons.Add,
                        isPrimary = true,
                        testTag = "home_shortcut_import_takes",
                        onClick = {
                            KimoHaptics.performPrimaryAction(view, settings.hapticsEnabled)
                            if (stagedMediaCount > 0) {
                                val derivedTitle = promptNotes.lineSequence().firstOrNull()?.trim()?.take(32).orEmpty()
                                onCreateProject(
                                    derivedTitle,
                                    promptNotes,
                                    selectedMode,
                                    selectedAspect,
                                    selectedResolution,
                                    noiseCleanEnabled,
                                    null
                                )
                            } else {
                                onOpenBulkUpload()
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    PrimaryActionTile(
                        title = "Pro Camera",
                        subtitle = "Record video",
                        icon = CameraIcons.VideoCamera,
                        isPrimary = false,
                        testTag = "home_shortcut_pro_camera",
                        onClick = {
                            KimoHaptics.performSnapTick(view, settings.hapticsEnabled)
                            onLaunchProCamera()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Compact secondary row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_creator_shortcuts_row"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactToolButton(
                        label = "Teleprompter",
                        icon = CameraIcons.Teleprompter,
                        testTag = "home_shortcut_teleprompter",
                        onClick = {
                            KimoHaptics.performSnapTick(view, settings.hapticsEnabled)
                            onLaunchTeleprompter()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    CompactToolButton(
                        label = "Templates",
                        icon = NavigationIcons.Inspiration,
                        testTag = "home_shortcut_templates",
                        onClick = {
                            KimoHaptics.performSnapTick(view, settings.hapticsEnabled)
                            onOpenTemplates()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    CompactToolButton(
                        label = "Screen Demo",
                        icon = MediaIcons.Monitor,
                        testTag = "home_shortcut_screen_record",
                        onClick = {
                            KimoHaptics.performSnapTick(view, settings.hapticsEnabled)
                            onLaunchScreenRecorder()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 3. Continue Editing Card (most recent project)
        val heroProject = recentProjects.maxByOrNull { it.updatedAt }
        if (heroProject != null) {
            item(key = "home_continue_editing_${heroProject.id}") {
                Box(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                ) {
                    ContinueEditingHeroCard(
                        project = heroProject,
                        hapticsEnabled = settings.hapticsEnabled,
                        onResume = { onOpenProject(heroProject.id) }
                    )
                }
            }
        }

        // 4. Recent Projects Section (front and center)
        item(key = "home_recent_projects_section") {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (homeMultiSelectMode) {
                            "${selectedProjectIds.size} selected"
                        } else {
                            stringResource(R.string.home_recent_projects)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onBackground
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (recentProjects.isNotEmpty()) {
                            StudioBorderlessButton(
                                text = if (homeMultiSelectMode) "Done" else "Select",
                                selected = homeMultiSelectMode,
                                onClick = {
                                    KimoHaptics.performSnapTick(view, settings.hapticsEnabled)
                                    homeMultiSelectMode = !homeMultiSelectMode
                                    if (!homeMultiSelectMode) selectedProjectIds = emptySet()
                                },
                                hapticsEnabled = settings.hapticsEnabled,
                                testTag = "home_projects_multiselect_toggle"
                            )
                        }
                        if (!homeMultiSelectMode) {
                            StudioBorderlessButton(
                                text = stringResource(R.string.home_view_all),
                                onClick = onViewAllProjects,
                                tint = scheme.primary,
                                testTag = "home_view_all_projects"
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = homeMultiSelectMode && recentProjects.isNotEmpty()) {
                    val visibleRecent = recentProjects.take(8)
                    val allVisibleSelected = visibleRecent.isNotEmpty() && visibleRecent.all { it.id in selectedProjectIds }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = scheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_multiselect_action_bar")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StudioBorderlessButton(
                                text = if (allVisibleSelected) "Clear" else "Select All",
                                onClick = {
                                    selectedProjectIds = if (allVisibleSelected) emptySet()
                                    else visibleRecent.map { it.id }.toSet()
                                },
                                hapticsEnabled = settings.hapticsEnabled,
                                testTag = "home_multiselect_select_all"
                            )
                            StudioBorderlessButton(
                                text = "Pin",
                                onClick = {
                                    if (selectedProjectIds.isNotEmpty()) {
                                        onToggleFavoriteProjects(selectedProjectIds)
                                        homeMultiSelectMode = false
                                        selectedProjectIds = emptySet()
                                    }
                                },
                                enabled = selectedProjectIds.isNotEmpty(),
                                hapticsEnabled = settings.hapticsEnabled,
                                testTag = "home_multiselect_pin"
                            )
                            StudioBorderlessButton(
                                text = "Duplicate",
                                onClick = {
                                    if (selectedProjectIds.isNotEmpty()) {
                                        onDuplicateProjects(selectedProjectIds)
                                        homeMultiSelectMode = false
                                        selectedProjectIds = emptySet()
                                    }
                                },
                                enabled = selectedProjectIds.isNotEmpty(),
                                hapticsEnabled = settings.hapticsEnabled,
                                testTag = "home_multiselect_duplicate"
                            )
                            StudioBorderlessButton(
                                text = "Delete",
                                tint = scheme.error,
                                onClick = {
                                    if (selectedProjectIds.isNotEmpty()) {
                                        showBatchDeleteConfirm = true
                                    }
                                },
                                enabled = selectedProjectIds.isNotEmpty(),
                                hapticsEnabled = settings.hapticsEnabled,
                                testTag = "home_multiselect_delete"
                            )
                        }
                    }
                }

                if (recentProjects.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = scheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = MediaIcons.FilmSlate,
                                contentDescription = null,
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = stringResource(R.string.home_empty_recent),
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(recentProjects.take(8), key = { it.id }) { project ->
                            val isSelected = project.id in selectedProjectIds
                            SimpleRecentProjectCard(
                                project = project,
                                selected = isSelected,
                                multiSelectMode = homeMultiSelectMode,
                                onClick = {
                                    if (homeMultiSelectMode) {
                                        KimoHaptics.performSnapTick(view, settings.hapticsEnabled)
                                        selectedProjectIds = if (isSelected) {
                                            selectedProjectIds - project.id
                                        } else {
                                            selectedProjectIds + project.id
                                        }
                                    } else {
                                        onOpenProject(project.id)
                                    }
                                },
                                onLongClick = {
                                    KimoHaptics.performPrimaryAction(view, settings.hapticsEnabled)
                                    homeMultiSelectMode = true
                                    selectedProjectIds = selectedProjectIds + project.id
                                }
                            )
                        }
                    }
                }
            }
        }

        // 5. Recent Camera Takes Strip (only when takes exist)
        if (recentTakes.isNotEmpty()) {
            item(key = "home_recent_takes_section") {
                Column(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Recent Camera Takes",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onBackground
                        )
                        Text(
                            text = "${recentTakes.size} clips",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant
                        )
                    }
                    LazyRow(
                        modifier = Modifier.testTag("home_recent_takes_strip"),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(recentTakes.take(10), key = { it.id }) { take ->
                            RecentTakeCard(
                                take = take,
                                onClick = {
                                    KimoHaptics.performSnapTick(view, settings.hapticsEnabled)
                                    onOpenTakeInEditor(take)
                                }
                            )
                        }
                    }
                }
            }
        }

        // 6. Quiet Collapsible Script & Project Setup (collapsed by default for clean simplicity)
        item(key = "home_project_options") {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = scheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showProjectOptions = !showProjectOptions }
                                .testTag("home_format_quality_toggle"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Script & Project Options",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onSurface
                                )
                                Text(
                                    text = "${selectedAspect.label} • ${selectedResolution.label}" +
                                        if (noiseCleanEnabled) " • Noise Clean" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = if (showProjectOptions) AppIcons.ExpandLess else AppIcons.ExpandMore,
                                contentDescription = if (showProjectOptions) "Hide options" else "Show options",
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        AnimatedVisibility(visible = showProjectOptions) {
                            Column(
                                modifier = Modifier.padding(top = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Script / Notes input
                                OutlinedTextField(
                                    value = promptNotes,
                                    onValueChange = { promptNotes = it },
                                    placeholder = { Text(stringResource(R.string.home_script_hint)) },
                                    minLines = 2,
                                    maxLines = 4,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("home_project_notes_input")
                                )

                                // Quick script & media actions
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StudioIconButton(
                                            icon = AppIcons.Add,
                                            contentDescription = stringResource(R.string.home_upload_media_cta),
                                            onClick = onOpenBulkUpload,
                                            containerColor = scheme.surfaceContainerHigh,
                                            hapticsEnabled = settings.hapticsEnabled,
                                            testTag = "home_upload_media_button"
                                        )
                                        StudioIconButton(
                                            icon = AudioIcons.Microphone,
                                            contentDescription = stringResource(R.string.home_voice_script_cd),
                                            onClick = {
                                                val hasMic = ContextCompat.checkSelfPermission(
                                                    context,
                                                    Manifest.permission.RECORD_AUDIO
                                                ) == PackageManager.PERMISSION_GRANTED
                                                if (hasMic) launchVoiceScriptCapture()
                                                else recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            },
                                            containerColor = scheme.surfaceContainerHigh,
                                            hapticsEnabled = settings.hapticsEnabled,
                                            testTag = "home_voice_script_button"
                                        )
                                        StudioIconButton(
                                            icon = CameraIcons.Teleprompter,
                                            contentDescription = "Send script draft to Teleprompter",
                                            onClick = { onSendToTeleprompter(promptNotes.trim()) },
                                            containerColor = scheme.surfaceContainerHigh,
                                            tint = if (promptNotes.isNotBlank()) scheme.primary else scheme.onSurface,
                                            hapticsEnabled = settings.hapticsEnabled,
                                            testTag = "home_send_to_teleprompter_button"
                                        )
                                    }

                                    StudioDropdownPill(
                                        items = modelChoices,
                                        selectedItem = selectedModel,
                                        labelFor = { it.displayLabel },
                                        expanded = showModelDropdown,
                                        onExpandedChange = { showModelDropdown = it },
                                        onSelect = { choice ->
                                            selectedModelId = choice.id
                                            when (choice.category) {
                                                ModelCategory.SPEECH_TO_TEXT -> onSelectAsrModel(choice.id)
                                                ModelCategory.VISION -> onSelectVisionModel(choice.id)
                                                null -> {
                                                    onSelectAsrModel(null)
                                                    onSelectVisionModel(null)
                                                }
                                                else -> Unit
                                            }
                                        },
                                        contentDescription = "Choose active studio AI model",
                                        hapticsEnabled = settings.hapticsEnabled,
                                        testTag = "home_engine_selector"
                                    )
                                }

                                // Mode + Noise Clean
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    StudioSelectableChip(
                                        label = stringResource(R.string.home_mode_video),
                                        selected = selectedMode != CreationMode.IMAGE_MOTION,
                                        onClick = { selectedMode = CreationMode.VIDEO_EDIT },
                                        hapticsEnabled = settings.hapticsEnabled,
                                        testTag = "home_mode_video"
                                    )
                                    StudioSelectableChip(
                                        label = stringResource(R.string.home_mode_image_short),
                                        selected = selectedMode == CreationMode.IMAGE_MOTION,
                                        onClick = { selectedMode = CreationMode.IMAGE_MOTION },
                                        hapticsEnabled = settings.hapticsEnabled,
                                        testTag = "home_mode_image_motion"
                                    )
                                    StudioSelectableChip(
                                        label = stringResource(R.string.home_noise_clean_chip),
                                        selected = noiseCleanEnabled,
                                        leadingIcon = AudioIcons.Waveform,
                                        onClick = { noiseCleanEnabled = !noiseCleanEnabled },
                                        hapticsEnabled = settings.hapticsEnabled,
                                        testTag = "home_noise_clean_toggle"
                                    )
                                }

                                // Aspect Ratio chips
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    formatOptions.forEach { preset ->
                                        StudioSelectableChip(
                                            label = preset.label,
                                            selected = selectedAspect == preset,
                                            onClick = { selectedAspect = preset },
                                            hapticsEnabled = settings.hapticsEnabled,
                                            testTag = "home_aspect_${preset.label}"
                                        )
                                    }
                                }

                                // Export Resolution
                                StudioSegmentedCapsule(
                                    items = ExportResolution.entries,
                                    selectedItem = selectedResolution,
                                    labelFor = { if (it == ExportResolution.UHD_4K) "4K" else it.label },
                                    weightFor = { 1f },
                                    onSelect = { selectedResolution = it },
                                    hapticsEnabled = settings.hapticsEnabled,
                                    testTagFor = { "home_quality_${it.label}" }
                                )

                                if (stagedMediaCount > 0) {
                                    StudioPrimaryPillButton(
                                        text = "Create Project ($stagedMediaCount ${if (stagedMediaCount == 1) "file" else "files"})",
                                        leadingIcon = AppIcons.Sparkle,
                                        onClick = {
                                            val derivedTitle = promptNotes.lineSequence().firstOrNull()?.trim()?.take(32).orEmpty()
                                            onCreateProject(
                                                derivedTitle,
                                                promptNotes,
                                                selectedMode,
                                                selectedAspect,
                                                selectedResolution,
                                                noiseCleanEnabled,
                                                null
                                            )
                                        },
                                        hapticsEnabled = settings.hapticsEnabled,
                                        modifier = Modifier.fillMaxWidth(),
                                        testTag = "home_create_project_button"
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showVoiceFallbackDialog) {
        StudioAlertDialog(
            title = "Offline Script Cue",
            body = "Device voice recognition is unavailable right now. Enter a quick voiceover cue or scene script below.",
            confirmLabel = "Add Script",
            dismissLabel = stringResource(R.string.action_cancel),
            onConfirm = {
                val clean = voiceDraftInput.trim()
                if (clean.isNotEmpty()) {
                    promptNotes = if (promptNotes.isBlank()) clean else "$promptNotes\n$clean"
                }
                showVoiceFallbackDialog = false
            },
            onDismiss = { showVoiceFallbackDialog = false },
            hapticsEnabled = settings.hapticsEnabled
        ) {
            OutlinedTextField(
                value = voiceDraftInput,
                onValueChange = { voiceDraftInput = it },
                placeholder = { Text("Narrate product reveal with crisp speech audio…") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showBatchDeleteConfirm && selectedProjectIds.isNotEmpty()) {
        StudioAlertDialog(
            title = "Delete ${selectedProjectIds.size} project${if (selectedProjectIds.size == 1) "" else "s"}?",
            body = "Selected projects will be removed from your recent workspace.",
            confirmLabel = "Delete",
            dismissLabel = stringResource(R.string.action_cancel),
            isDestructive = true,
            onConfirm = {
                onDeleteProjects(selectedProjectIds)
                selectedProjectIds = emptySet()
                homeMultiSelectMode = false
                showBatchDeleteConfirm = false
            },
            onDismiss = { showBatchDeleteConfirm = false },
            hapticsEnabled = settings.hapticsEnabled
        )
    }
}

@Composable
private fun PrimaryActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isPrimary: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val containerColor = if (isPrimary) scheme.primary else scheme.surfaceContainerHigh
    val contentColor = if (isPrimary) scheme.onPrimary else scheme.onSurface
    val subColor = if (isPrimary) scheme.onPrimary.copy(alpha = 0.82f) else scheme.onSurfaceVariant

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        modifier = modifier
            .height(104.dp)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = contentColor,
                modifier = Modifier.size(24.dp)
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = subColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CompactToolButton(
    label: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = scheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun SimpleRecentProjectCard(
    project: ProjectEntity,
    selected: Boolean,
    multiSelectMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val thumbFile = remember(project.thumbnailUri) {
        project.thumbnailUri?.takeIf { it.startsWith("/") }?.let { File(it) }?.takeIf { it.exists() }
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) scheme.primaryContainer.copy(alpha = 0.3f) else scheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) scheme.primary else scheme.outlineVariant.copy(alpha = 0.45f)
        ),
        modifier = Modifier
            .width(172.dp)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .testTag("recent_project_${project.id}")
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(scheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (thumbFile != null) {
                    val context = LocalContext.current
                    val thumbRequest = remember(thumbFile, context) {
                        ImageRequest.Builder(context)
                            .data(thumbFile)
                            .size(340, 220)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = thumbRequest,
                        contentDescription = project.name,
                        contentScale = ContentScale.Crop,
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
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                }
                if (multiSelectMode) {
                    Surface(
                        shape = CircleShape,
                        color = if (selected) scheme.primary else Color.Black.copy(alpha = 0.55f),
                        border = BorderStroke(1.5.dp, Color.White),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(20.dp)
                    ) {
                        if (selected) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = AppIcons.Check,
                                    contentDescription = "Selected project",
                                    tint = scheme.onPrimary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = project.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${project.aspectRatioLabel} • ${project.resolutionLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ContinueEditingHeroCard(
    project: ProjectEntity,
    hapticsEnabled: Boolean,
    onResume: () -> Unit
) {
    val thumbFile = remember(project.thumbnailUri) {
        project.thumbnailUri?.takeIf { it.startsWith("/") }?.let { File(it) }?.takeIf { it.exists() }
    }
    val durationSec = (project.durationUs / 1_000_000L).coerceAtLeast(0L)
    val durationLabel = String.format(Locale.US, "%d:%02d", durationSec / 60L, durationSec % 60L)

    StudioSurfaceCard(
        onClick = onResume,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_continue_editing_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(width = 68.dp, height = 50.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (thumbFile != null) {
                    val context = LocalContext.current
                    val thumbRequest = remember(thumbFile, context) {
                        ImageRequest.Builder(context)
                            .data(thumbFile)
                            .size(300, 220)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = thumbRequest,
                        contentDescription = project.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = MediaIcons.FilmSlate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "CONTINUE EDITING",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = project.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${project.resolutionLabel} • ${project.frameRate}fps • $durationLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StudioBorderlessButton(
                text = "Resume",
                leadingIcon = EditorIcons.Play,
                selected = true,
                onClick = onResume,
                hapticsEnabled = hapticsEnabled,
                testTag = "home_continue_editing_resume"
            )
        }
    }
}

@Composable
private fun RecentTakeCard(
    take: RecordedTake,
    onClick: () -> Unit
) {
    val thumbFile = remember(take.thumbnailPath) {
        take.thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier
            .width(138.dp)
            .testTag("home_recent_take_${take.id}")
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(78.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (thumbFile != null) {
                    val context = LocalContext.current
                    val thumbRequest = remember(thumbFile, context) {
                        ImageRequest.Builder(context)
                            .data(thumbFile)
                            .size(300, 220)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = thumbRequest,
                        contentDescription = "Recorded take",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = CameraIcons.VideoCamera,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Text(
                text = String.format(Locale.US, "%.1fs • %dfps", take.durationMs / 1000.0, take.fps),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
