package com.kimo.features.projects

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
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
    stagedMediaCount: Int,
    onDismiss: () -> Unit,
    onOpenUploadDrawer: (
        title: String,
        notes: String,
        mode: CreationMode,
        aspect: AspectRatioPreset,
        resolution: ExportResolution
    ) -> Unit,
    onSubmitPromptProject: (
        title: String,
        notes: String,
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
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your video brief or script")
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
                        text = stringResource(R.string.projects_prompt_drawer_subtitle),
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
                            text = stringResource(R.string.home_script_hint),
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val derivedTitle = promptNotes.lineSequence()
                    .firstOrNull { it.isNotBlank() }
                    ?.trim()
                    ?.take(36)
                    .orEmpty()
                StudioSecondaryButton(
                    text = if (stagedMediaCount > 0) "Media ($stagedMediaCount)" else "Add Media",
                    leadingIcon = MediaIcons.Gallery,
                    onClick = {
                        onOpenUploadDrawer(
                            derivedTitle,
                            promptNotes,
                            selectedMode,
                            selectedAspect,
                            selectedResolution
                        )
                    },
                    hapticsEnabled = settings.hapticsEnabled,
                    modifier = Modifier.weight(1f),
                    testTag = "projects_prompt_upload_button"
                )
                StudioPrimaryPillButton(
                    text = if (stagedMediaCount > 0) "Create ($stagedMediaCount)" else "Next: Add Media",
                    leadingIcon = AppIcons.Forward,
                    onClick = {
                        onSubmitPromptProject(
                            derivedTitle,
                            promptNotes,
                            selectedMode,
                            selectedAspect,
                            selectedResolution,
                            noiseCleanEnabled
                        )
                    },
                    hapticsEnabled = settings.hapticsEnabled,
                    modifier = Modifier.weight(1.2f),
                    testTag = "projects_prompt_submit_button"
                )
            }
        }
    }

    if (showVoiceFallbackDialog) {
        StudioAlertDialog(
            title = "Dictate Brief",
            body = "Enter or paste spoken script notes for your new project.",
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
