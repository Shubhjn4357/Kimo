package com.kimo.features.home

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.geometry.Offset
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
import com.kimo.core.database.ProjectEntity
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.CreationMode
import com.kimo.core.model.ExportResolution
import com.kimo.design.components.StudioAlertDialog
import com.kimo.design.components.StudioDottedCanvasBox
import com.kimo.design.components.StudioDropdownPill
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSegmentedCapsule
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing

private enum class StudioEnginePreset(val label: String, val presetId: String?, val autoNoiseClean: Boolean) {
    OFFLINE_12("1.2 Studio Offline", null, true),
    CINEMA_MOTION("Cinema Motion", "preset_ken_burns_story", true),
    SPEECH_PRO("Speech Clean Pro", "preset_doc_interview", true)
}

@Composable
fun HomeCreationScreen(
    settings: AppSettings,
    recentProjects: List<ProjectEntity>,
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
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val context = LocalContext.current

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
    var selectedEngine by remember { mutableStateOf(StudioEnginePreset.OFFLINE_12) }
    var showEngineDropdown by remember { mutableStateOf(false) }
    var showVoiceFallbackDialog by remember { mutableStateOf(false) }
    var voiceDraftInput by rememberSaveable { mutableStateOf("") }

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

    val formatOptions = listOf(
        AspectRatioPreset.PORTRAIT_9_16,
        AspectRatioPreset.PORTRAIT_3_4,
        AspectRatioPreset.SQUARE_1_1,
        AspectRatioPreset.LANDSCAPE_4_3,
        AspectRatioPreset.LANDSCAPE_16_9
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = KimoSpacing.md, vertical = KimoSpacing.md),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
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
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground
            )

            Spacer(modifier = Modifier.height(KimoSpacing.md))

            // Mode segmented capsule matching Screen 2 ("Image | ✓ Make a Video | Multi-Clip")
            val modeOptions = listOf(
                CreationMode.IMAGE_MOTION,
                CreationMode.VIDEO_EDIT,
                CreationMode.MULTI_CLIP
            )
            val imageShortLabel = stringResource(R.string.home_mode_image_short)
            val videoModeLabel = stringResource(R.string.home_mode_video)
            val multiClipLabel = stringResource(R.string.home_mode_multiclip)
            StudioSegmentedCapsule(
                items = modeOptions,
                selectedItem = selectedMode,
                labelFor = { mode ->
                    when (mode) {
                        CreationMode.IMAGE_MOTION -> imageShortLabel
                        CreationMode.VIDEO_EDIT -> videoModeLabel
                        CreationMode.MULTI_CLIP -> multiClipLabel
                        else -> mode.name
                    }
                },
                weightFor = { if (it == CreationMode.VIDEO_EDIT) 1.25f else 1f },
                onSelect = { selectedMode = it },
                hapticsEnabled = settings.hapticsEnabled,
                testTagFor = { mode ->
                    when (mode) {
                        CreationMode.IMAGE_MOTION -> "home_mode_image_motion"
                        CreationMode.VIDEO_EDIT -> "home_mode_video"
                        CreationMode.MULTI_CLIP -> "home_mode_multiclip"
                        else -> "home_mode_${mode.name.lowercase()}"
                    }
                }
            )

            Spacer(modifier = Modifier.height(KimoSpacing.md))

            // Dark studio container housing the Light Dotted Script Canvas + (+), Mic, and Model Pill
            StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                StudioDottedCanvasBox {
                    OutlinedTextField(
                        value = promptNotes,
                        onValueChange = { promptNotes = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.home_script_hint),
                                style = MaterialTheme.typography.bodyLarge,
                                color = Color(0xFF5D6B7E)
                            )
                        },
                        minLines = 3,
                        maxLines = 4,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color(0xFF0E1420),
                            unfocusedTextColor = Color(0xFF0E1420),
                            cursorColor = Color(0xFF0D6494),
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

                // Bottom row inside card: (+) Bulk Media, (Mic) Voice Script, and (1.2 Studio Offline v) dropdown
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
                                icon = Icons.Default.Add,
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
                            icon = Icons.Default.Mic,
                            contentDescription = stringResource(R.string.home_voice_script_cd),
                            onClick = {
                                KimoHaptics.performSnapTick(view, settings.hapticsEnabled)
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
                            },
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            tint = MaterialTheme.colorScheme.onSurface,
                            hapticsEnabled = settings.hapticsEnabled,
                            testTag = "home_voice_script_button"
                        )
                    }

                    StudioDropdownPill(
                        items = StudioEnginePreset.entries,
                        selectedItem = selectedEngine,
                        labelFor = { it.label },
                        expanded = showEngineDropdown,
                        onExpandedChange = { showEngineDropdown = it },
                        onSelect = { preset ->
                            selectedEngine = preset
                            noiseCleanEnabled = preset.autoNoiseClean
                        },
                        contentDescription = "Choose studio engine preset",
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
                        leadingIcon = Icons.Default.GraphicEq,
                        onClick = { noiseCleanEnabled = !noiseCleanEnabled },
                        hapticsEnabled = settings.hapticsEnabled,
                        testTag = "home_noise_clean_toggle"
                    )
                    StudioSelectableChip(
                        label = if (stagedMediaCount > 0) "$stagedMediaCount Media Ready" else "Bulk Upload",
                        selected = stagedMediaCount > 0,
                        leadingIcon = Icons.Default.PhotoLibrary,
                        onClick = onOpenBulkUpload,
                        hapticsEnabled = settings.hapticsEnabled,
                        testTag = "home_upload_media_chip"
                    )
                }
            }

            Spacer(modifier = Modifier.height(KimoSpacing.md))

            // Format Aspect Ratio Row (visual boxes matching Screen 2)
            Text(
                text = stringResource(R.string.home_format_label),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(KimoSpacing.xs))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(KimoSpacing.xs),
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

            Spacer(modifier = Modifier.height(KimoSpacing.md))

            // Quality segmented capsule matching Screen 2 ("720p | 1080p | ✓ 4K • Advanced")
            Text(
                text = stringResource(R.string.home_quality_label),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(KimoSpacing.xs))
            StudioSegmentedCapsule(
                items = ExportResolution.entries,
                selectedItem = selectedResolution,
                labelFor = { if (it == ExportResolution.UHD_4K) "4K • Advanced" else it.label },
                weightFor = { if (it == ExportResolution.UHD_4K) 1.45f else 1f },
                onSelect = { selectedResolution = it },
                hapticsEnabled = settings.hapticsEnabled,
                testTagFor = { "home_quality_${it.label}" }
            )

            Spacer(modifier = Modifier.height(KimoSpacing.lg))

            // Bottom Full-Width Gradient Pill CTA — strictly disabled until at least 1 media file is uploaded
            val canCreateVideo = stagedMediaCount > 0
            val ctaLabel = when {
                stagedMediaCount > 0 -> "Create Video ($stagedMediaCount ${if (stagedMediaCount == 1) "file" else "files"})"
                selectedMode == CreationMode.IMAGE_MOTION -> stringResource(R.string.home_cta_create_image)
                else -> stringResource(R.string.home_cta_create_video)
            }
            StudioPrimaryPillButton(
                text = ctaLabel,
                leadingIcon = Icons.Default.AutoAwesome,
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
                        selectedEngine.presetId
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
                    horizontalArrangement = Arrangement.SpaceBetween,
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
                    TextButton(
                        onClick = onOpenBulkUpload,
                        modifier = Modifier.testTag("home_upload_required_cta")
                    ) {
                        Text(
                            text = "Upload",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(KimoSpacing.lg))

            // Recent Projects Section
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.home_recent_projects),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                TextButton(
                    onClick = onViewAllProjects,
                    modifier = Modifier.testTag("home_view_all_projects")
                ) {
                    Text(
                        text = stringResource(R.string.home_view_all),
                        color = MaterialTheme.colorScheme.primary
                    )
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
                        RecentProjectCard(
                            project = project,
                            onClick = { onOpenProject(project.id) }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(KimoSpacing.md))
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
}


@Composable
private fun AspectPresetTile(
    preset: AspectRatioPreset,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = if (selected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
        ),
        modifier = Modifier
            .width(78.dp)
            .height(84.dp)
            .testTag("home_aspect_${preset.label}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(KimoSpacing.xs),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            val boxW = when (preset) {
                AspectRatioPreset.PORTRAIT_9_16 -> 16.dp
                AspectRatioPreset.PORTRAIT_3_4 -> 20.dp
                AspectRatioPreset.SQUARE_1_1 -> 24.dp
                AspectRatioPreset.LANDSCAPE_4_3 -> 30.dp
                AspectRatioPreset.LANDSCAPE_16_9 -> 34.dp
                AspectRatioPreset.SOCIAL_4_5 -> 20.dp
                AspectRatioPreset.CUSTOM -> 22.dp
            }
            val boxH = when (preset) {
                AspectRatioPreset.PORTRAIT_9_16 -> 30.dp
                AspectRatioPreset.PORTRAIT_3_4 -> 26.dp
                AspectRatioPreset.SQUARE_1_1 -> 24.dp
                AspectRatioPreset.LANDSCAPE_4_3 -> 22.dp
                AspectRatioPreset.LANDSCAPE_16_9 -> 20.dp
                AspectRatioPreset.SOCIAL_4_5 -> 25.dp
                AspectRatioPreset.CUSTOM -> 28.dp
            }
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(width = boxW, height = boxH)
                        .clip(RoundedCornerShape(5.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                            else MaterialTheme.colorScheme.surfaceVariant
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
            Text(
                text = preset.label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun RecentProjectCard(
    project: ProjectEntity,
    onClick: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
        modifier = Modifier
            .width(196.dp)
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag("recent_project_${project.id}")
    ) {
        Column(modifier = Modifier.padding(KimoSpacing.md)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(KimoSpacing.xs)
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
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = project.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
