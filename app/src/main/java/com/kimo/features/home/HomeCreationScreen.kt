package com.kimo.features.home
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.core.ui.icons.NavigationIcons

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.kimo.R
import com.kimo.core.database.AppSettings
import com.kimo.core.database.ModelRegistryEntity
import com.kimo.core.database.ProjectEntity
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.CreationMode
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.LocalModelSpec
import com.kimo.core.model.ModelInstallStatus
import com.kimo.design.components.StudioAlertDialog
import com.kimo.design.components.StudioDottedCanvasBox
import com.kimo.design.components.StudioDropdownPill
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSegmentedCapsule
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.components.StudioSurfaceCard
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
import com.kimo.feature.camera.domain.model.RecordedTake
import java.io.File
import java.util.Locale

private data class HomeModelChoice(
    val id: String?,
    val category: com.kimo.core.model.ModelCategory?,
    val displayLabel: String,
    val badge: String,
    val isInstalled: Boolean
)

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
    onOpenTakeInEditor: (RecordedTake) -> Unit = {},
    onDeleteProjects: (Set<String>) -> Unit = {},
    onDuplicateProjects: (Set<String>) -> Unit = {},
    onToggleFavoriteProjects: (Set<String>) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val context = LocalContext.current
    var homeMultiSelectMode by rememberSaveable { mutableStateOf(false) }
    var selectedProjectIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }

    androidx.activity.compose.BackHandler(enabled = homeMultiSelectMode) {
        homeMultiSelectMode = false
        selectedProjectIds = emptySet()
    }

    // Reference Screen 2 strictly exposes 2 top creation modes: Image | Make a Video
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

    // Populate real models directly from the app's ModelRegistry catalog + live install status.
    // Strictly zero-default: "None — Ask per task" is first and selected whenever settings has no explicit choice.
    val modelChoices = remember(modelCatalog, modelStates) {
        val statusById = modelStates.associateBy { it.id }
        val noneChoice = HomeModelChoice(
            id = null,
            category = null,
            displayLabel = "None — Ask per task",
            badge = "No Default",
            isInstalled = false
        )
        val catalogItems = modelCatalog.map { spec ->
            val installed = statusById[spec.id]?.installStatus == ModelInstallStatus.INSTALLED.name
            val compactName = spec.name.substringBefore("(").trim()
            val badge = if (installed) "Installed" else spec.version
            HomeModelChoice(
                id = spec.id,
                category = spec.category,
                displayLabel = "$compactName ($badge)",
                badge = badge,
                isInstalled = installed
            )
        }
        listOf(noneChoice) + catalogItems
    }

    val persistedModelId = settings.selectedAsrModelId ?: settings.selectedVisionModelId
    var selectedModelId by rememberSaveable(persistedModelId) {
        mutableStateOf(persistedModelId)
    }
    val selectedModel = remember(modelChoices, selectedModelId) {
        modelChoices.firstOrNull { it.id == selectedModelId } ?: modelChoices.first()
    }
    var showModelDropdown by remember { mutableStateOf(false) }
    var showVoiceFallbackDialog by remember { mutableStateOf(false) }
    var voiceDraftInput by rememberSaveable { mutableStateOf("") }
    var showFormatQualityOptions by rememberSaveable { mutableStateOf(false) }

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

    // Reference Screen 2 format options with proportional preview boxes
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
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item(key = "home_hero_headline") {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
            ) {
                // Hero prompt headline matching Screen 2 of reference
                Text(
                    text = buildAnnotatedString {
                        append(stringResource(R.string.home_title_prefix))
                        withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                            append(stringResource(R.string.home_title_highlight))
                        }
                        append(stringResource(R.string.home_title_suffix))
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        // 1. Continue Editing Hero Card (most recent project + 1-tap Resume)
        val heroProject = recentProjects.maxByOrNull { it.updatedAt }
        if (heroProject != null) {
            item(key = "home_continue_editing_${heroProject.id}") {
                Column(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                ) {
                    ContinueEditingHeroCard(
                        project = heroProject,
                        hapticsEnabled = settings.hapticsEnabled,
                        onResume = { onOpenProject(heroProject.id) }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }

        // 2. One-Tap Creator Shortcuts Row + Mode Selector
        item(key = "home_shortcuts_and_mode") {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
            ) {

            // 2. One-Tap Creator Shortcuts Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("home_creator_shortcuts_row"),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DashboardShortcutTile(
                    label = "Pro Camera",
                    icon = CameraIcons.VideoCamera,
                    accent = MaterialTheme.colorScheme.primary,
                    testTag = "home_shortcut_pro_camera",
                    onClick = {
                        KimoHaptics.performSnapTick(view, settings.hapticsEnabled)
                        onLaunchProCamera()
                    }
                )
                DashboardShortcutTile(
                    label = "Teleprompter",
                    icon = CameraIcons.Teleprompter,
                    accent = MaterialTheme.colorScheme.secondary,
                    testTag = "home_shortcut_teleprompter",
                    onClick = {
                        KimoHaptics.performSnapTick(view, settings.hapticsEnabled)
                        onLaunchTeleprompter()
                    }
                )
                DashboardShortcutTile(
                    label = "Import Takes",
                    icon = MediaIcons.Upload,
                    accent = MaterialTheme.colorScheme.tertiary,
                    testTag = "home_shortcut_import_takes",
                    onClick = {
                        KimoHaptics.performSnapTick(view, settings.hapticsEnabled)
                        onOpenBulkUpload()
                    }
                )
                DashboardShortcutTile(
                    label = "Templates",
                    icon = NavigationIcons.Inspiration,
                    accent = MaterialTheme.colorScheme.primary,
                    testTag = "home_shortcut_templates",
                    onClick = {
                        KimoHaptics.performSnapTick(view, settings.hapticsEnabled)
                        onOpenTemplates()
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Reference Screen 2: strictly 2 mode options ("Image | ✓ Make a Video")
            val modeOptions = listOf(
                CreationMode.IMAGE_MOTION,
                CreationMode.VIDEO_EDIT
            )
            val imageShortLabel = stringResource(R.string.home_mode_image_short)
            val videoModeLabel = stringResource(R.string.home_mode_video)
            StudioSegmentedCapsule(
                items = modeOptions,
                selectedItem = if (selectedMode == CreationMode.IMAGE_MOTION) {
                    CreationMode.IMAGE_MOTION
                } else {
                    CreationMode.VIDEO_EDIT
                },
                labelFor = { mode ->
                    if (mode == CreationMode.IMAGE_MOTION) imageShortLabel else videoModeLabel
                },
                weightFor = { if (it == CreationMode.VIDEO_EDIT) 1.15f else 1f },
                onSelect = { selectedMode = it },
                hapticsEnabled = settings.hapticsEnabled,
                testTagFor = { mode ->
                    if (mode == CreationMode.IMAGE_MOTION) "home_mode_image_motion" else "home_mode_video"
                }
            )

            Spacer(modifier = Modifier.height(KimoSpacing.md))
            }
        }

        // 3. Dark studio container housing the Light Dotted Script Canvas + (+), Mic, Send-to-Teleprompter, and Model Pill
        item(key = "home_script_canvas") {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
            ) {

            // Dark studio container housing the Light Dotted Script Canvas + (+), Mic, and Real Model Pill
            StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                StudioDottedCanvasBox {
                    OutlinedTextField(
                        value = promptNotes,
                        onValueChange = { promptNotes = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.home_script_hint),
                                style = MaterialTheme.typography.bodyLarge,
                                color = KimoDesign.colors.dottedCanvasPlaceholder
                            )
                        },
                        minLines = 3,
                        maxLines = 4,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = KimoDesign.colors.dottedCanvasText,
                            unfocusedTextColor = KimoDesign.colors.dottedCanvasText,
                            cursorColor = MaterialTheme.colorScheme.primary,
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                            unfocusedBorderColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_project_notes_input")
                    )
                }

                Spacer(modifier = Modifier.height(KimoSpacing.sm))

                // Bottom row inside card: (+) Upload Media, (Mic) Voice Script, and real Model Catalog Dropdown
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(KimoSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            StudioIconButton(
                                icon = AppIcons.Add,
                                contentDescription = stringResource(R.string.home_upload_media_cta),
                                onClick = {
                                    KimoHaptics.performPrimaryAction(view, settings.hapticsEnabled)
                                    onOpenBulkUpload()
                                },
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                tint = if (stagedMediaCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                hapticsEnabled = settings.hapticsEnabled,
                                testTag = "home_upload_media_button"
                            )
                            if (stagedMediaCount > 0) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(18.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = stagedMediaCount.toString(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        StudioIconButton(
                            icon = AudioIcons.Microphone,
                            contentDescription = stringResource(R.string.home_voice_script_cd),
                            onClick = {
                                KimoHaptics.performSnapTick(view, settings.hapticsEnabled)
                                val hasMicPermission = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasMicPermission) {
                                    launchVoiceScriptCapture()
                                } else {
                                    recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            tint = MaterialTheme.colorScheme.onSurface,
                            hapticsEnabled = settings.hapticsEnabled,
                            testTag = "home_voice_script_button"
                        )

                        StudioIconButton(
                            icon = CameraIcons.Teleprompter,
                            contentDescription = "Send script draft to Teleprompter",
                            onClick = {
                                KimoHaptics.performSnapTick(view, settings.hapticsEnabled)
                                onSendToTeleprompter(promptNotes.trim())
                            },
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            tint = if (promptNotes.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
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
                                com.kimo.core.model.ModelCategory.SPEECH_TO_TEXT -> onSelectAsrModel(choice.id)
                                com.kimo.core.model.ModelCategory.VISION -> onSelectVisionModel(choice.id)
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

                Spacer(modifier = Modifier.height(KimoSpacing.xs))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudioSelectableChip(
                        label = stringResource(R.string.home_noise_clean_chip),
                        selected = noiseCleanEnabled,
                        leadingIcon = AudioIcons.Waveform,
                        onClick = { noiseCleanEnabled = !noiseCleanEnabled },
                        hapticsEnabled = settings.hapticsEnabled,
                        testTag = "home_noise_clean_toggle"
                    )
                    StudioSelectableChip(
                        label = if (stagedMediaCount > 0) "$stagedMediaCount Media Ready" else "Upload Media",
                        selected = stagedMediaCount > 0,
                        leadingIcon = MediaIcons.Gallery,
                        onClick = onOpenBulkUpload,
                        hapticsEnabled = settings.hapticsEnabled,
                        testTag = "home_upload_media_chip"
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            }
        }

        // 4. Collapsible Format & Quality bar + Create CTA
        item(key = "home_format_and_cta") {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
            ) {
            // Collapsible Format & Quality bar (keeps Create screen clean, fast, and uncluttered)
            StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showFormatQualityOptions = !showFormatQualityOptions }
                        .padding(vertical = 2.dp)
                        .testTag("home_format_quality_toggle"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Format & Quality",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${selectedAspect.label} (${selectedAspect.width}×${selectedAspect.height}) • ${selectedResolution.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Icon(
                        imageVector = if (showFormatQualityOptions) AppIcons.ExpandLess else AppIcons.ExpandMore,
                        contentDescription = if (showFormatQualityOptions) "Hide format and quality" else "Show format and quality",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                AnimatedVisibility(visible = showFormatQualityOptions) {
                    Column(modifier = Modifier.padding(top = 10.dp)) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(end = KimoSpacing.xs)
                        ) {
                            items(formatOptions, key = { it.name }) { preset ->
                                AspectPresetTile(
                                    preset = preset,
                                    selected = selectedAspect == preset,
                                    onClick = {
                                        KimoHaptics.performSnapTick(view, settings.hapticsEnabled)
                                        selectedAspect = preset
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        StudioSegmentedCapsule(
                            items = ExportResolution.entries,
                            selectedItem = selectedResolution,
                            labelFor = { if (it == ExportResolution.UHD_4K) "4K" else it.label },
                            weightFor = { 1f },
                            onSelect = { selectedResolution = it },
                            hapticsEnabled = settings.hapticsEnabled,
                            testTagFor = { "home_quality_${it.label}" }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Bottom Full-Width Gradient Pill CTA — strictly disabled until at least 1 media file is uploaded
            val canCreateVideo = stagedMediaCount > 0
            val ctaLabel = when {
                stagedMediaCount > 0 && selectedMode == CreationMode.IMAGE_MOTION ->
                    "Create Image Motion ($stagedMediaCount ${if (stagedMediaCount == 1) "file" else "files"})"
                stagedMediaCount > 0 ->
                    "Create Video ($stagedMediaCount ${if (stagedMediaCount == 1) "file" else "files"})"
                selectedMode == CreationMode.IMAGE_MOTION -> stringResource(R.string.home_cta_create_image)
                else -> stringResource(R.string.home_cta_create_video)
            }
            StudioPrimaryPillButton(
                text = ctaLabel,
                leadingIcon = AppIcons.Sparkle,
                enabled = canCreateVideo,
                onClick = {
                    if (!canCreateVideo) return@StudioPrimaryPillButton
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

            if (!canCreateVideo) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (promptNotes.isBlank()) {
                            "Upload at least one media file to open the editor."
                        } else {
                            "Prompt saved — upload a video, photo, or audio file to create."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    com.kimo.design.components.StudioBorderlessButton(
                        text = "Upload",
                        leadingIcon = MediaIcons.Upload,
                        selected = true,
                        onClick = onOpenBulkUpload,
                        hapticsEnabled = settings.hapticsEnabled,
                        modifier = Modifier.defaultMinSize(minWidth = 98.dp, minHeight = 44.dp),
                        testTag = "home_upload_required_cta"
                    )
                }
            }

            Spacer(modifier = Modifier.height(KimoSpacing.lg))
            }
        }

        // 5. Recent Projects Section
        item(key = "home_recent_projects_section") {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
            ) {
            // Recent Projects Section with Multi-Select support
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
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (recentProjects.isNotEmpty()) {
                        com.kimo.design.components.StudioBorderlessButton(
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
                        com.kimo.design.components.StudioBorderlessButton(
                            text = stringResource(R.string.home_view_all),
                            onClick = onViewAllProjects,
                            tint = MaterialTheme.colorScheme.primary,
                            testTag = "home_view_all_projects"
                        )
                    }
                }
            }

            AnimatedVisibility(visible = homeMultiSelectMode && recentProjects.isNotEmpty()) {
                val visibleRecent = recentProjects.take(8)
                val allVisibleSelected = visibleRecent.isNotEmpty() && visibleRecent.all { it.id in selectedProjectIds }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .testTag("home_multiselect_action_bar")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        com.kimo.design.components.StudioBorderlessButton(
                            text = if (allVisibleSelected) "Clear" else "Select All",
                            onClick = {
                                selectedProjectIds = if (allVisibleSelected) {
                                    emptySet()
                                } else {
                                    visibleRecent.map { it.id }.toSet()
                                }
                            },
                            hapticsEnabled = settings.hapticsEnabled,
                            testTag = "home_multiselect_select_all"
                        )
                        com.kimo.design.components.StudioBorderlessButton(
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
                        com.kimo.design.components.StudioBorderlessButton(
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
                        com.kimo.design.components.StudioBorderlessButton(
                            text = "Delete",
                            tint = MaterialTheme.colorScheme.error,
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
                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.home_empty_recent),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
                ) {
                    items(recentProjects.take(8), key = { it.id }) { project ->
                        val isSelected = project.id in selectedProjectIds
                        RecentProjectCard(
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

            // 3. Recent Camera Takes Strip (instant 1-tap open into Editor)
            if (recentTakes.isNotEmpty()) {
                Spacer(modifier = Modifier.height(KimoSpacing.lg))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Recent Camera Takes",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${recentTakes.size} clips",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(
                    modifier = Modifier.testTag("home_recent_takes_strip"),
                    horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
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

            Spacer(modifier = Modifier.height(104.dp))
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

/**
 * Reference-style dynamic proportional aspect-ratio preview tile:
 * both the card width and inner preview rectangle scale genuinely to the aspect ratio
 * (tall skinny 9:16, vertical 3:4, square 1:1, wide 4:3, widescreen 16:9).
 */
@Composable
private fun AspectPresetTile(
    preset: AspectRatioPreset,
    selected: Boolean,
    onClick: () -> Unit
) {
    val ratio = (preset.width.toFloat() / preset.height.toFloat().coerceAtLeast(1f))
        .coerceIn(0.45f, 1.9f)

    // Compute true proportional inner frame inside a 52dp x 46dp preview stage
    val maxPreviewW = 54f
    val maxPreviewH = 44f
    val (previewW, previewH) = if (ratio >= 1f) {
        val w = maxPreviewW
        val h = (w / ratio).coerceIn(20f, maxPreviewH)
        w to h
    } else {
        val h = maxPreviewH
        val w = (h * ratio).coerceIn(18f, maxPreviewW)
        w to h
    }
    // Dynamic outer card width adapts cleanly to the aspect box just like the reference image
    val targetCardWidth = (previewW + 30f).coerceIn(66f, 94f).dp
    val animatedCardWidth by animateDpAsState(
        targetValue = targetCardWidth,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "aspect_card_w"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
        label = "aspect_border"
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,
        border = BorderStroke(width = if (selected) 1.4.dp else 1.dp, color = borderColor),
        modifier = Modifier
            .width(animatedCardWidth)
            .height(90.dp)
            .testTag("home_aspect_${preset.label}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(width = previewW.dp, height = previewH.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Icon(
                            imageVector = AppIcons.CheckCircleFilled,
                            contentDescription = "Selected ${preset.label}",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            Text(
                text = preset.label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun RecentProjectCard(
    project: ProjectEntity,
    selected: Boolean = false,
    multiSelectMode: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
            }
        ),
        modifier = Modifier
            .width(196.dp)
            .clip(MaterialTheme.shapes.large)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("recent_project_${project.id}")
    ) {
        Box {
            Column(modifier = Modifier.padding(KimoSpacing.md)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(KimoSpacing.xs)
                ) {
                    val icon = when (project.creationMode) {
                        CreationMode.IMAGE_MOTION.name -> MediaIcons.Gallery
                        CreationMode.MULTI_CLIP.name -> MediaIcons.FilmSlate
                        else -> MediaIcons.VideoCamera
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = project.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (multiSelectMode) {
                        Surface(
                            shape = CircleShape,
                            color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            border = BorderStroke(
                                1.5.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier.size(20.dp)
                        ) {
                            if (selected) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = AppIcons.Check,
                                        contentDescription = "Selected project",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(KimoSpacing.xs))
                Text(
                    text = "${project.aspectRatioLabel} • ${project.resolutionLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (project.noiseCleanEnabled) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Noise Clean Ready",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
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
                    .size(width = 72.dp, height = 54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (thumbFile != null) {
                    val context = LocalContext.current
                    val thumbRequest = remember(thumbFile, context) {
                        ImageRequest.Builder(context)
                            .data(thumbFile)
                            .size(320, 240)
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
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "CONTINUE EDITING",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = project.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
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
            com.kimo.design.components.StudioBorderlessButton(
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
private fun DashboardShortcutTile(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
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
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
        modifier = Modifier
            .width(142.dp)
            .testTag("home_recent_take_${take.id}")
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (thumbFile != null) {
                    val context = LocalContext.current
                    val thumbRequest = remember(thumbFile, context) {
                        ImageRequest.Builder(context)
                            .data(thumbFile)
                            .size(320, 240)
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
                        modifier = Modifier.size(26.dp)
                    )
                }
                if (take.markersMs.isNotEmpty()) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(5.dp)
                    ) {
                        Text(
                            text = "★${take.markersMs.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFFD54F),
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }
            Text(
                text = String.format(Locale.US, "%.1fs • %dfps", take.durationMs / 1000.0, take.fps),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = "${take.width}×${take.height}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
