package com.kimo.features.projects

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.kimo.R
import com.kimo.core.database.AppSettings
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.CreationMode
import com.kimo.core.model.ExportResolution
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.StudioAlertDialog
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioDottedCanvasBox
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSecondaryButton
import com.kimo.design.components.StudioSegmentedCapsule
import com.kimo.design.components.StudioSettingSwitchRow
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoSpacing

@Composable
fun DedicatedPromptCreationDrawer(
    settings: AppSettings,
    onDismiss: () -> Unit,
    onSubmitAiPromptProject: (
        title: String,
        prompt: String,
        referenceUri: Uri?,
        referenceName: String?,
        mode: CreationMode,
        aspect: AspectRatioPreset,
        resolution: ExportResolution,
        noiseClean: Boolean
    ) -> Unit
) {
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
    var showFormatOptions by rememberSaveable { mutableStateOf(false) }
    var showVoiceFallbackDialog by rememberSaveable { mutableStateOf(false) }
    var voiceDraftInput by rememberSaveable { mutableStateOf("") }
    var referenceUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var referenceDisplayName by rememberSaveable { mutableStateOf<String?>(null) }
    var referenceIsImage by rememberSaveable { mutableStateOf(true) }

    fun resolveDisplayName(uri: Uri): String {
        val queried = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
        return queried?.take(42) ?: uri.lastPathSegment?.substringAfterLast('/')?.take(42) ?: "Reference file"
    }

    val refImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            referenceUriString = uri.toString()
            referenceDisplayName = resolveDisplayName(uri)
            referenceIsImage = true
        }
    }

    val refFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val mime = context.contentResolver.getType(uri).orEmpty()
            referenceUriString = uri.toString()
            referenceDisplayName = resolveDisplayName(uri)
            referenceIsImage = mime.startsWith("image/")
        }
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

    fun launchSpeechRecognition() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your AI video direction or script")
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

    val audioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchSpeechRecognition()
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

    StudioBottomDrawer(
        onDismiss = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag("projects_prompt_drawer")
    ) {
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.projects_prompt_drawer_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Describe your edit direction for AI. Optionally add a visual reference for style & pacing analysis.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StudioIconButton(
                    icon = AppIcons.Close,
                    contentDescription = stringResource(R.string.action_cancel),
                    onClick = onDismiss,
                    hapticsEnabled = settings.hapticsEnabled,
                    testTag = "projects_prompt_close"
                )
            }

            val imageLabel = stringResource(R.string.home_mode_image_short)
            val videoLabel = stringResource(R.string.home_mode_video)
            StudioSegmentedCapsule(
                items = listOf(CreationMode.IMAGE_MOTION, CreationMode.VIDEO_EDIT),
                selectedItem = selectedMode,
                labelFor = { if (it == CreationMode.IMAGE_MOTION) imageLabel else videoLabel },
                onSelect = { selectedMode = it },
                hapticsEnabled = settings.hapticsEnabled,
                testTagFor = { mode ->
                    if (mode == CreationMode.IMAGE_MOTION) "prompt_mode_image" else "prompt_mode_video"
                }
            )

            StudioDottedCanvasBox {
                OutlinedTextField(
                    value = promptNotes,
                    onValueChange = { promptNotes = it },
                    placeholder = {
                        Text(
                            text = "Tell AI how to direct, grade, pace, and subtitle your video…",
                            style = MaterialTheme.typography.bodyLarge,
                            color = KimoDesign.colors.dottedCanvasPlaceholder
                        )
                    },
                    minLines = 3,
                    maxLines = 5,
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
                        .testTag("projects_prompt_input")
                )
            }

            // Optional Reference Card (analyzed by AI for mood/color/composition — never blindly dropped on timeline)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.24f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("projects_prompt_reference_card")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Reference Style (Optional)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "AI analyzes palette, mood & framing from your reference without placing it directly as a clip.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (referenceUriString != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (referenceIsImage) {
                                AsyncImage(
                                    model = Uri.parse(referenceUriString),
                                    contentDescription = "Selected reference preview",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Sparkle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = referenceDisplayName ?: "Reference attached",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Ready for AI look & style analysis",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            StudioIconButton(
                                icon = AppIcons.Close,
                                contentDescription = "Remove reference",
                                onClick = {
                                    referenceUriString = null
                                    referenceDisplayName = null
                                },
                                hapticsEnabled = settings.hapticsEnabled,
                                testTag = "projects_prompt_clear_ref"
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StudioSecondaryButton(
                                text = "Ref Image",
                                leadingIcon = MediaIcons.Image,
                                onClick = {
                                    refImagePicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                hapticsEnabled = settings.hapticsEnabled,
                                modifier = Modifier.weight(1f),
                                testTag = "projects_prompt_ref_image_button"
                            )
                            StudioSecondaryButton(
                                text = "Ref File",
                                leadingIcon = AppIcons.Sparkle,
                                onClick = {
                                    refFilePicker.launch(arrayOf("image/*", "video/*", "text/*", "application/pdf"))
                                },
                                hapticsEnabled = settings.hapticsEnabled,
                                modifier = Modifier.weight(1f),
                                testTag = "projects_prompt_ref_file_button"
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioBorderlessButton(
                    text = "${selectedAspect.label} • ${selectedResolution.label}",
                    leadingIcon = AppIcons.ExpandMore,
                    selected = showFormatOptions,
                    onClick = { showFormatOptions = !showFormatOptions },
                    hapticsEnabled = settings.hapticsEnabled,
                    testTag = "projects_prompt_format_toggle"
                )
                StudioIconButton(
                    icon = AudioIcons.Microphone,
                    contentDescription = stringResource(R.string.home_voice_script_cd),
                    onClick = {
                        val hasAudio = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasAudio) {
                            launchSpeechRecognition()
                        } else {
                            audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    hapticsEnabled = settings.hapticsEnabled,
                    testTag = "projects_prompt_mic_button"
                )
            }

            AnimatedVisibility(visible = showFormatOptions) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioExpressiveButtonGroup(
                        items = formatOptions,
                        selectedItem = selectedAspect,
                        labelFor = { it.label },
                        onSelect = { selectedAspect = it },
                        hapticsEnabled = settings.hapticsEnabled,
                        testTagPrefix = "prompt_aspect"
                    )
                    StudioExpressiveButtonGroup(
                        items = ExportResolution.entries,
                        selectedItem = selectedResolution,
                        labelFor = { it.label },
                        onSelect = { selectedResolution = it },
                        hapticsEnabled = settings.hapticsEnabled,
                        testTagPrefix = "prompt_res"
                    )
                    StudioSettingSwitchRow(
                        title = stringResource(R.string.home_noise_clean_chip),
                        checked = noiseCleanEnabled,
                        onCheckedChange = { noiseCleanEnabled = it },
                        hapticsEnabled = settings.hapticsEnabled,
                        testTag = "projects_prompt_noise_switch"
                    )
                }
            }

            val derivedTitle = promptNotes.lineSequence()
                .firstOrNull { it.isNotBlank() }
                ?.trim()
                ?.take(36)
                ?.ifBlank { "AI Studio Edit" }
                ?: "AI Studio Edit"

            StudioPrimaryPillButton(
                text = if (referenceUriString != null) "Create with AI + Ref" else "Create with AI",
                leadingIcon = AppIcons.Sparkle,
                enabled = promptNotes.isNotBlank() || referenceUriString != null,
                onClick = {
                    onSubmitAiPromptProject(
                        derivedTitle,
                        promptNotes.trim(),
                        referenceUriString?.let { Uri.parse(it) },
                        referenceDisplayName,
                        selectedMode,
                        selectedAspect,
                        selectedResolution,
                        noiseCleanEnabled
                    )
                },
                hapticsEnabled = settings.hapticsEnabled,
                modifier = Modifier.fillMaxWidth(),
                testTag = "projects_prompt_submit_button"
            )
        }
    }

    if (showVoiceFallbackDialog) {
        StudioAlertDialog(
            title = "Dictate Brief",
            body = "Enter or paste spoken script notes for your AI project.",
            confirmLabel = stringResource(R.string.action_save),
            dismissLabel = stringResource(R.string.action_cancel),
            onConfirm = {
                val trimmed = voiceDraftInput.trim()
                if (trimmed.isNotBlank()) {
                    promptNotes = if (promptNotes.isBlank()) trimmed else "$promptNotes\n$trimmed"
                }
                showVoiceFallbackDialog = false
            },
            onDismiss = { showVoiceFallbackDialog = false },
            hapticsEnabled = settings.hapticsEnabled
        ) {
            OutlinedTextField(
                value = voiceDraftInput,
                onValueChange = { voiceDraftInput = it },
                placeholder = { Text(stringResource(R.string.home_script_hint)) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
