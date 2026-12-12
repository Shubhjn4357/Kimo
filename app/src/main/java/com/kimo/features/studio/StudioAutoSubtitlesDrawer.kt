package com.kimo.features.studio

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.R
import com.kimo.core.asr.AsrEngineMode
import com.kimo.core.asr.AsrLanguage
import com.kimo.core.asr.AsrUiState
import com.kimo.core.asr.CaptionGenerationConfig
import com.kimo.core.asr.CaptionSourceTarget
import com.kimo.core.asr.SubtitleFormatter
import com.kimo.core.model.BrandKitSpec
import com.kimo.core.model.SubtitleAnimationStyle
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.SubtitleStyleSpec
import com.kimo.core.subtitles.SubtitleStyleEngine
import com.kimo.core.subtitles.SubtitleTemplatePreset
import com.kimo.core.subtitles.SubtitleVerticalPlacement
import com.kimo.core.translation.SubtitleDisplayMode
import com.kimo.core.translation.TranslationEngineMode
import com.kimo.core.translation.TranslationLanguage
import com.kimo.core.translation.TranslationUiState
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.EditsCustomActionPill
import com.kimo.design.components.EditsCustomCategoryRow
import com.kimo.design.components.EditsCustomDivider
import com.kimo.design.components.EditsCustomDrawerHeader
import com.kimo.design.components.EditsCustomPrimaryCta
import com.kimo.design.components.EditsCustomSectionContainer
import com.kimo.design.components.EditsCustomSegmentedBar
import com.kimo.design.components.EditsCustomSlider
import com.kimo.design.components.EditsCustomToggleRow
import com.kimo.design.components.KimoEditsColorPanel
import com.kimo.design.components.StudioAlertDialog
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioLoadingSpinner
import com.kimo.design.components.StudioNotificationBanner
import com.kimo.design.components.StudioNotificationType
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

private enum class SubtitlesSheetPage(val title: String) {
    MAIN("Captions"),
    LANGUAGE("Spoken language"),
    STYLES("Styles"),
    CONTROLS("Transcription controls"),
    CUES_TRANSLATE("Cues & translate"),
    TEXT_DOC_EDIT("Edit Video by Text")
}

@Composable
fun StudioAutoSubtitlesDrawer(
    projectName: String,
    subtitles: List<SubtitleCue>,
    subtitleStyle: SubtitleStyleSpec,
    brandKit: BrandKitSpec,
    playheadUs: Long,
    asrMode: AsrEngineMode,
    asrLanguage: AsrLanguage,
    asrState: AsrUiState,
    translationMode: TranslationEngineMode,
    targetTranslationLanguage: TranslationLanguage,
    subtitleDisplayMode: SubtitleDisplayMode,
    translationState: TranslationUiState,
    hapticsEnabled: Boolean,
    onModeChange: (AsrEngineMode) -> Unit,
    onLanguageChange: (AsrLanguage) -> Unit,
    onGenerateSubtitles: (Boolean) -> Unit,
    onAddManualCue: (Long, Long, String) -> Unit,
    onUpdateCue: (String, String, Long, Long) -> Unit,
    onDeleteCue: (String) -> Unit,
    onTranslationModeChange: (TranslationEngineMode) -> Unit,
    onTargetTranslationLanguageChange: (TranslationLanguage) -> Unit,
    onSubtitleDisplayModeChange: (SubtitleDisplayMode) -> Unit,
    onTranslateSubtitles: (Boolean) -> Unit,
    onUpdateCueTranslation: (String, String?) -> Unit,
    onClearTranslations: () -> Unit,
    onUpdateSubtitleStyle: (SubtitleStyleSpec) -> Unit,
    onApplySubtitlePreset: (SubtitleTemplatePreset) -> Unit,
    onSeekToUs: (Long) -> Unit,
    onExportFeedback: (String, StudioNotificationType) -> Unit,
    shrutiModelInstalled: Boolean = false,
    selectedAsrModelName: String? = null,
    translationModelInstalled: Boolean = false,
    onOpenAsrModelDownload: () -> Unit = {},
    onOpenTranslationModelDownload: () -> Unit = {},
    onImportSubtitles: (List<SubtitleCue>) -> Unit = {},
    captionConfig: CaptionGenerationConfig = CaptionGenerationConfig(),
    onCaptionConfigChange: (CaptionGenerationConfig) -> Unit = {},
    onAutoEmojiSubtitles: (Boolean) -> Unit = {},
    onCutVideoBySubtitleCue: (String) -> Unit = {},
    onReorderVideoBySubtitleCue: (String, Boolean) -> Unit = { _, _ -> },
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var currentPage by rememberSaveable { mutableStateOf(SubtitlesSheetPage.MAIN) }
    var showMoreStyleOptions by rememberSaveable { mutableStateOf(false) }
    var editingCue by remember { mutableStateOf<SubtitleCue?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var editTextInput by rememberSaveable { mutableStateOf("") }
    var editTranslationInput by rememberSaveable { mutableStateOf("") }
    var editStartSecInput by rememberSaveable { mutableStateOf("0.0") }
    var editEndSecInput by rememberSaveable { mutableStateOf("2.5") }

    BackHandler(enabled = currentPage != SubtitlesSheetPage.MAIN) {
        currentPage = SubtitlesSheetPage.MAIN
    }

    val hasAnyTranslation = remember(subtitles) {
        subtitles.any { !it.translatedText.isNullOrBlank() }
    }

    val safeBaseName = remember(projectName, subtitleDisplayMode, targetTranslationLanguage) {
        val clean = projectName.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "kimo_subtitles" }
        val suffix = when (subtitleDisplayMode) {
            SubtitleDisplayMode.ORIGINAL -> ""
            SubtitleDisplayMode.TRANSLATED -> "_${targetTranslationLanguage.code}"
            SubtitleDisplayMode.BILINGUAL -> "_bilingual"
        }
        "$clean$suffix"
    }

    val srtSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-subrip")
    ) { uri ->
        if (uri != null) {
            val written = runCatching {
                val srt = SubtitleFormatter.toSrt(
                    cues = subtitles,
                    displayMode = subtitleDisplayMode
                )
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(srt.toByteArray(Charsets.UTF_8))
                }
                true
            }.getOrDefault(false)
            if (written) {
                onExportFeedback(
                    "Exported ${subtitles.size} ${subtitleDisplayMode.label.lowercase()} cues (.srt).",
                    StudioNotificationType.SUCCESS
                )
            } else {
                onExportFeedback("Could not write .srt file.", StudioNotificationType.WARNING)
            }
        }
    }

    val vttSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/vtt")
    ) { uri ->
        if (uri != null) {
            val written = runCatching {
                val vtt = SubtitleFormatter.toVtt(
                    cues = subtitles,
                    displayMode = subtitleDisplayMode
                )
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(vtt.toByteArray(Charsets.UTF_8))
                }
                true
            }.getOrDefault(false)
            if (written) {
                onExportFeedback(
                    "Exported ${subtitles.size} ${subtitleDisplayMode.label.lowercase()} cues (.vtt).",
                    StudioNotificationType.SUCCESS
                )
            } else {
                onExportFeedback("Could not write .vtt file.", StudioNotificationType.WARNING)
            }
        }
    }

    val importSubtitleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val imported = runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    .orEmpty()
                SubtitleFormatter.parseSubtitleFile(
                    content = raw,
                    sourceLanguage = if (asrLanguage == AsrLanguage.AUTO) "en" else asrLanguage.code
                )
            }.getOrDefault(emptyList())
            if (imported.isNotEmpty()) {
                onImportSubtitles(imported)
            } else {
                onExportFeedback("No readable captions found in that file.", StudioNotificationType.WARNING)
            }
        }
    }

    val openAddCueDialog = {
        val startSec = playheadUs.coerceAtLeast(0L) / 1_000_000.0
        editTextInput = ""
        editTranslationInput = ""
        editStartSecInput = String.format(Locale.US, "%.1f", startSec)
        editEndSecInput = String.format(Locale.US, "%.1f", startSec + 2.5)
        showAddDialog = true
    }

    StudioBottomDrawer(onDismiss = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            EditsCustomDrawerHeader(
                title = currentPage.title,
                isSubPage = currentPage != SubtitlesSheetPage.MAIN,
                onBack = { currentPage = SubtitlesSheetPage.MAIN },
                onClose = onDismiss,
                hapticsEnabled = hapticsEnabled,
                backTestTag = "subtitles_subpage_back",
                closeTestTag = "subtitles_drawer_close"
            )

            AnimatedContent(
                targetState = currentPage,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "captions_sheet_page"
            ) { page ->
                when (page) {
                    SubtitlesSheetPage.MAIN -> {
                        CaptionsMainPage(
                            subtitles = subtitles,
                            subtitleStyle = subtitleStyle,
                            asrMode = asrMode,
                            asrLanguage = asrLanguage,
                            asrState = asrState,
                            hasAnyTranslation = hasAnyTranslation,
                            captionConfig = captionConfig,
                            hapticsEnabled = hapticsEnabled,
                            onCycleSourceTarget = {
                                val entries = CaptionSourceTarget.entries
                                val nextIndex = (entries.indexOf(captionConfig.sourceTarget) + 1) % entries.size
                                onCaptionConfigChange(captionConfig.copy(sourceTarget = entries[nextIndex]))
                            },
                            onOpenLanguage = { currentPage = SubtitlesSheetPage.LANGUAGE },
                            onOpenStyles = { currentPage = SubtitlesSheetPage.STYLES },
                            onOpenControls = { currentPage = SubtitlesSheetPage.CONTROLS },
                            onOpenCuesAndTranslate = { currentPage = SubtitlesSheetPage.CUES_TRANSLATE },
                            onOpenTextDocEdit = { currentPage = SubtitlesSheetPage.TEXT_DOC_EDIT },
                            onAutoEmojiSubtitles = onAutoEmojiSubtitles,
                            onOpenAsrModelDownload = onOpenAsrModelDownload,
                            onGenerateSubtitles = { onGenerateSubtitles(subtitles.isNotEmpty()) }
                        )
                    }

                    SubtitlesSheetPage.LANGUAGE -> {
                        CaptionsLanguagePage(
                            asrMode = asrMode,
                            asrLanguage = asrLanguage,
                            shrutiModelInstalled = shrutiModelInstalled,
                            selectedAsrModelName = selectedAsrModelName,
                            hapticsEnabled = hapticsEnabled,
                            onLanguageChange = { selected ->
                                onLanguageChange(selected)
                                currentPage = SubtitlesSheetPage.MAIN
                            },
                            onOpenAsrModelDownload = onOpenAsrModelDownload
                        )
                    }

                    SubtitlesSheetPage.STYLES -> {
                        CaptionsStylesPage(
                            subtitles = subtitles,
                            subtitleStyle = subtitleStyle,
                            subtitleDisplayMode = subtitleDisplayMode,
                            brandKit = brandKit,
                            hapticsEnabled = hapticsEnabled,
                            showMoreOptions = showMoreStyleOptions,
                            onToggleMoreOptions = { showMoreStyleOptions = !showMoreStyleOptions },
                            onUpdateSubtitleStyle = onUpdateSubtitleStyle,
                            onApplySubtitlePreset = onApplySubtitlePreset
                        )
                    }

                    SubtitlesSheetPage.CONTROLS -> {
                        CaptionsControlsPage(
                            subtitles = subtitles,
                            asrMode = asrMode,
                            captionConfig = captionConfig,
                            shrutiModelInstalled = shrutiModelInstalled,
                            selectedAsrModelName = selectedAsrModelName,
                            hapticsEnabled = hapticsEnabled,
                            onModeChange = onModeChange,
                            onCaptionConfigChange = onCaptionConfigChange,
                            onOpenAsrModelDownload = onOpenAsrModelDownload,
                            onOpenAddCue = openAddCueDialog,
                            onImportFile = {
                                importSubtitleLauncher.launch(
                                    arrayOf("text/*", "application/x-subrip", "application/octet-stream")
                                )
                            },
                            onExportSrt = { srtSaveLauncher.launch("$safeBaseName.srt") },
                            onExportVtt = { vttSaveLauncher.launch("$safeBaseName.vtt") }
                        )
                    }

                    SubtitlesSheetPage.CUES_TRANSLATE -> {
                        CaptionsCuesAndTranslatePage(
                            subtitles = subtitles,
                            hasAnyTranslation = hasAnyTranslation,
                            translationMode = translationMode,
                            targetTranslationLanguage = targetTranslationLanguage,
                            subtitleDisplayMode = subtitleDisplayMode,
                            translationState = translationState,
                            translationModelInstalled = translationModelInstalled,
                            hapticsEnabled = hapticsEnabled,
                            onTranslationModeChange = onTranslationModeChange,
                            onTargetTranslationLanguageChange = onTargetTranslationLanguageChange,
                            onSubtitleDisplayModeChange = onSubtitleDisplayModeChange,
                            onTranslateSubtitles = { onTranslateSubtitles(hasAnyTranslation) },
                            onClearTranslations = onClearTranslations,
                            onOpenTranslationModelDownload = onOpenTranslationModelDownload,
                            onOpenAddCue = openAddCueDialog,
                            onExportSrt = { srtSaveLauncher.launch("$safeBaseName.srt") },
                            onExportVtt = { vttSaveLauncher.launch("$safeBaseName.vtt") },
                            onSeekToUs = onSeekToUs,
                            onEditCue = { cue ->
                                editingCue = cue
                                editTextInput = cue.originalText
                                editTranslationInput = cue.translatedText.orEmpty()
                                editStartSecInput = String.format(Locale.US, "%.2f", cue.startUs / 1_000_000.0)
                                editEndSecInput = String.format(Locale.US, "%.2f", cue.endUs / 1_000_000.0)
                            },
                            onDeleteCue = onDeleteCue
                        )
                    }

                    SubtitlesSheetPage.TEXT_DOC_EDIT -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(bottom = KimoSpacing.lg)
                        ) {
                            StudioTranscriptDocEditor(
                                cues = subtitles,
                                playheadUs = playheadUs,
                                hapticsEnabled = hapticsEnabled,
                                onSeekToUs = onSeekToUs,
                                onCutVideoByCue = onCutVideoBySubtitleCue,
                                onReorderVideoByCue = onReorderVideoBySubtitleCue,
                                onGenerateCaptions = {
                                    currentPage = SubtitlesSheetPage.MAIN
                                    onGenerateSubtitles(subtitles.isNotEmpty())
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Edit Existing Cue Dialog (supports both Original & Translated text + timing)
    val cueToEdit = editingCue
    if (cueToEdit != null) {
        StudioAlertDialog(
            title = "Edit Subtitle Cue",
            body = "Adjust caption wording, bilingual translation, and start/end timing in seconds.",
            confirmLabel = stringResource(R.string.action_save),
            dismissLabel = stringResource(R.string.action_cancel),
            onConfirm = {
                val startUs = ((editStartSecInput.toDoubleOrNull() ?: (cueToEdit.startUs / 1_000_000.0)) * 1_000_000.0)
                    .toLong().coerceAtLeast(0L)
                val endUs = ((editEndSecInput.toDoubleOrNull() ?: (cueToEdit.endUs / 1_000_000.0)) * 1_000_000.0)
                    .toLong().coerceAtLeast(startUs + 350_000L)
                onUpdateCue(cueToEdit.id, editTextInput.trim(), startUs, endUs)
                val trimmedTranslation = editTranslationInput.trim()
                if (trimmedTranslation != cueToEdit.translatedText.orEmpty().trim()) {
                    onUpdateCueTranslation(cueToEdit.id, trimmedTranslation.ifBlank { null })
                }
                editingCue = null
            },
            onDismiss = { editingCue = null },
            hapticsEnabled = hapticsEnabled
        ) {
            OutlinedTextField(
                value = editTextInput,
                onValueChange = { editTextInput = it },
                label = { Text("Original caption") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("subtitle_edit_original_input")
            )
            OutlinedTextField(
                value = editTranslationInput,
                onValueChange = { editTranslationInput = it },
                label = { Text("Translation (${targetTranslationLanguage.label})") },
                placeholder = { Text("Optional bilingual second line…") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("subtitle_edit_translation_input")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = editStartSecInput,
                    onValueChange = { editStartSecInput = it },
                    label = { Text("Start (s)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = editEndSecInput,
                    onValueChange = { editEndSecInput = it },
                    label = { Text("End (s)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    // Add Manual Cue Dialog
    if (showAddDialog) {
        StudioAlertDialog(
            title = "Add Subtitle Cue",
            body = "Create a timed caption block on the Subtitle track.",
            confirmLabel = "Add Cue",
            dismissLabel = stringResource(R.string.action_cancel),
            onConfirm = {
                val startUs = ((editStartSecInput.toDoubleOrNull() ?: 0.0) * 1_000_000.0)
                    .toLong().coerceAtLeast(0L)
                val endUs = ((editEndSecInput.toDoubleOrNull() ?: 2.5) * 1_000_000.0)
                    .toLong().coerceAtLeast(startUs + 450_000L)
                if (editTextInput.isNotBlank()) {
                    onAddManualCue(startUs, endUs, editTextInput.trim())
                }
                showAddDialog = false
            },
            onDismiss = { showAddDialog = false },
            hapticsEnabled = hapticsEnabled
        ) {
            OutlinedTextField(
                value = editTextInput,
                onValueChange = { editTextInput = it },
                placeholder = { Text("Enter Hindi or English caption…") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = editStartSecInput,
                    onValueChange = { editStartSecInput = it },
                    label = { Text("Start (s)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = editEndSecInput,
                    onValueChange = { editEndSecInput = it },
                    label = { Text("End (s)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun CaptionsMainPage(
    subtitles: List<SubtitleCue>,
    subtitleStyle: SubtitleStyleSpec,
    asrMode: AsrEngineMode,
    asrLanguage: AsrLanguage,
    asrState: AsrUiState,
    hasAnyTranslation: Boolean,
    captionConfig: CaptionGenerationConfig,
    hapticsEnabled: Boolean,
    onCycleSourceTarget: () -> Unit,
    onOpenLanguage: () -> Unit,
    onOpenStyles: () -> Unit,
    onOpenControls: () -> Unit,
    onOpenCuesAndTranslate: () -> Unit,
    onOpenTextDocEdit: () -> Unit,
    onAutoEmojiSubtitles: (Boolean) -> Unit,
    onOpenAsrModelDownload: () -> Unit,
    onGenerateSubtitles: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
        ) {
            EditsCustomCategoryRow(
                title = "Generate from",
                valueText = captionConfig.sourceTarget.label,
                leadingIcon = EditorIcons.CaptionTrack,
                showChevron = false,
                hapticsEnabled = hapticsEnabled,
                onClick = onCycleSourceTarget,
                testTag = "subtitles_source_row"
            )

            EditsCustomCategoryRow(
                title = "Spoken language",
                valueText = asrLanguage.label,
                leadingIcon = AudioIcons.Waveform,
                showChevron = true,
                hapticsEnabled = hapticsEnabled,
                onClick = onOpenLanguage,
                testTag = "subtitles_open_language_row"
            )

            EditsCustomCategoryRow(
                title = "Styles",
                swatchColorHex = subtitleStyle.accentColorHex,
                leadingIcon = EditorIcons.TextStyle,
                showChevron = true,
                hapticsEnabled = hapticsEnabled,
                onClick = onOpenStyles,
                testTag = "subtitles_open_styles_row"
            )

            EditsCustomCategoryRow(
                title = "Edit Video by Text",
                valueText = if (subtitles.isEmpty()) "Generate first" else "Delete / reorder lines",
                leadingIcon = EditorIcons.Split,
                showChevron = true,
                hapticsEnabled = hapticsEnabled,
                onClick = onOpenTextDocEdit,
                testTag = "subtitles_open_text_doc_row"
            )

            EditsCustomToggleRow(
                title = "Auto-Emoji Captions",
                subtitle = "Automatically insert matching emojis into captions",
                leadingIcon = AppIcons.Sparkle,
                leadingIconTint = KimoDesign.colors.warning,
                checked = subtitleStyle.autoEmojiEnabled,
                onCheckedChange = onAutoEmojiSubtitles,
                hapticsEnabled = hapticsEnabled,
                testTag = "subtitles_auto_emoji_switch"
            )

            EditsCustomCategoryRow(
                title = "Transcription controls",
                valueText = if (asrMode == AsrEngineMode.LOCAL_OFFLINE) null else asrMode.label,
                leadingIcon = EditorIcons.Tune,
                showChevron = true,
                showBottomDivider = subtitles.isNotEmpty(),
                hapticsEnabled = hapticsEnabled,
                onClick = onOpenControls,
                testTag = "subtitles_open_controls_row"
            )

            if (subtitles.isNotEmpty()) {
                EditsCustomCategoryRow(
                    title = if (hasAnyTranslation) "Cues & translate •" else "Cues & translate",
                    valueText = "${subtitles.size} cues",
                    leadingIcon = EditorIcons.Translate,
                    showChevron = true,
                    showBottomDivider = false,
                    hapticsEnabled = hapticsEnabled,
                    onClick = onOpenCuesAndTranslate,
                    testTag = "subtitles_open_cues_row"
                )
            }

            if (asrState !is AsrUiState.Idle) {
                Spacer(modifier = Modifier.height(6.dp))
                AsrStateStatusCard(
                    asrState = asrState,
                    onOpenAsrModelDownload = onOpenAsrModelDownload,
                    onRetry = onGenerateSubtitles
                )
            }
        }

        val ctaEnabled = asrState !is AsrUiState.Transcribing
        val ctaLabel = when {
            asrState is AsrUiState.Transcribing -> "Generating captions…"
            subtitles.isEmpty() -> "Generate captions"
            else -> "Regenerate captions"
        }
        EditsCustomPrimaryCta(
            text = ctaLabel,
            enabled = ctaEnabled,
            hapticsEnabled = hapticsEnabled,
            onClick = onGenerateSubtitles,
            testTag = "subtitles_generate_button"
        )
    }
}

@Composable
private fun CaptionsLanguagePage(
    asrMode: AsrEngineMode,
    asrLanguage: AsrLanguage,
    shrutiModelInstalled: Boolean,
    selectedAsrModelName: String?,
    hapticsEnabled: Boolean,
    onLanguageChange: (AsrLanguage) -> Unit,
    onOpenAsrModelDownload: () -> Unit
) {
    val view = LocalView.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = KimoSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (asrMode == AsrEngineMode.LOCAL_OFFLINE) {
            OfflineSpeechModelBanner(
                shrutiModelInstalled = shrutiModelInstalled,
                selectedAsrModelName = selectedAsrModelName,
                onOpenAsrModelDownload = onOpenAsrModelDownload
            )
            Spacer(modifier = Modifier.height(2.dp))
        }

        AsrLanguage.entries.forEachIndexed { index, lang ->
            val selected = lang == asrLanguage
            Surface(
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onLanguageChange(lang)
                },
                shape = RoundedCornerShape(14.dp),
                color = if (selected) {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                } else {
                    Color.Transparent
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 50.dp)
                    .testTag("asr_lang_$index")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = lang.label,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (selected) {
                        Icon(
                            imageVector = AppIcons.Check,
                            contentDescription = "Selected language",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CaptionsStylesPage(
    subtitles: List<SubtitleCue>,
    subtitleStyle: SubtitleStyleSpec,
    subtitleDisplayMode: SubtitleDisplayMode,
    brandKit: BrandKitSpec,
    hapticsEnabled: Boolean,
    showMoreOptions: Boolean,
    onToggleMoreOptions: () -> Unit,
    onUpdateSubtitleStyle: (SubtitleStyleSpec) -> Unit,
    onApplySubtitlePreset: (SubtitleTemplatePreset) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = KimoSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
    ) {
        SubtitleStylePreviewCard(
            sampleCue = subtitles.firstOrNull(),
            style = subtitleStyle,
            displayMode = subtitleDisplayMode
        )

        Text(
            text = "Caption Styles",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        AnimatedSubtitleTemplateCarousel(
            selectedTemplateId = subtitleStyle.templateId,
            brandKit = brandKit,
            sampleText = subtitles.firstOrNull()?.originalText ?: "Clean cuts flow fast",
            onSelectPreset = onApplySubtitlePreset
        )

        EditsCustomSectionContainer {
            EditsCustomSlider(
                label = "Size",
                valueText = "${subtitleStyle.fontSizeSp.roundToInt()}",
                value = subtitleStyle.fontSizeSp.coerceIn(10f, 34f),
                onValueChange = { size ->
                    onUpdateSubtitleStyle(subtitleStyle.copy(fontSizeSp = size))
                },
                valueRange = 10f..34f,
                compact = true,
                hapticsEnabled = hapticsEnabled,
                testTag = "subtitle_size_slider"
            )
            EditsCustomSegmentedBar(
                items = SubtitleVerticalPlacement.entries,
                selectedItem = SubtitleStyleEngine.resolvePlacement(subtitleStyle.verticalPosition),
                labelFor = { it.label },
                onSelect = { placement ->
                    onUpdateSubtitleStyle(subtitleStyle.copy(verticalPosition = placement.normalizedY))
                },
                hapticsEnabled = hapticsEnabled,
                testTagPrefix = "subtitle_pos"
            )
            EditsCustomToggleRow(
                title = "Kinetic Word Pop",
                subtitle = "Pulse active karaoke word as it is spoken",
                leadingIcon = AppIcons.Sparkle,
                leadingIconTint = KimoDesign.colors.info,
                checked = subtitleStyle.karaokeWordPopEnabled,
                onCheckedChange = { enabled ->
                    onUpdateSubtitleStyle(
                        subtitleStyle.copy(
                            karaokeWordPopEnabled = enabled,
                            animationStyle = if (enabled && subtitleStyle.animationStyle == SubtitleAnimationStyle.NONE) {
                                SubtitleAnimationStyle.KARAOKE_WORD
                            } else {
                                subtitleStyle.animationStyle
                            }
                        )
                    )
                },
                hapticsEnabled = hapticsEnabled,
                testTag = "subtitle_karaoke_word_pop_switch"
            )
        }

        var subColorTargetIdx by rememberSaveable { mutableStateOf(1) }
        val subActiveHex = when (subColorTargetIdx) {
            0 -> subtitleStyle.textColorHex
            1 -> subtitleStyle.accentColorHex
            else -> subtitleStyle.backgroundColorHex
        }
        KimoEditsColorPanel(
            selectedHex = subActiveHex,
            onSelectHex = { hex ->
                when (subColorTargetIdx) {
                    0 -> onUpdateSubtitleStyle(subtitleStyle.copy(textColorHex = hex))
                    1 -> onUpdateSubtitleStyle(subtitleStyle.copy(accentColorHex = hex))
                    else -> onUpdateSubtitleStyle(
                        subtitleStyle.copy(
                            backgroundColorHex = hex,
                            backgroundAlpha = if (subtitleStyle.backgroundAlpha < 0.08f) 0.72f else subtitleStyle.backgroundAlpha
                        )
                    )
                }
            },
            targets = listOf("Text", "Accent", "Backdrop"),
            selectedTargetIndex = subColorTargetIdx,
            onSelectTarget = { subColorTargetIdx = it },
            darkChrome = true,
            hapticsEnabled = hapticsEnabled,
            pickerTitle = "Color",
            testTagPrefix = "subtitle_accent"
        )

        Text(
            text = "Font",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FontSelectorButtonRow(
            selectedFontKey = subtitleStyle.fontKey,
            hapticsEnabled = hapticsEnabled,
            label = "Caption Typography",
            sampleText = subtitles.firstOrNull()?.originalText ?: "Clean cuts flow fast",
            onSelectFontKey = { key ->
                onUpdateSubtitleStyle(subtitleStyle.copy(fontKey = key))
            },
            testTagPrefix = "subtitle_font"
        )

        EditsCustomCategoryRow(
            title = if (showMoreOptions) "Hide advanced options" else "More style options",
            valueText = if (showMoreOptions) "Less" else "Animation & outline",
            leadingIcon = EditorIcons.Tune,
            showChevron = true,
            showBottomDivider = showMoreOptions,
            onClick = onToggleMoreOptions,
            hapticsEnabled = hapticsEnabled,
            testTag = "subtitles_more_style_options_toggle"
        )

        AnimatedVisibility(visible = showMoreOptions) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Animation",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                EditsCustomSegmentedBar(
                    items = SubtitleAnimationStyle.entries,
                    selectedItem = subtitleStyle.animationStyle,
                    labelFor = { it.label },
                    onSelect = { anim ->
                        onUpdateSubtitleStyle(subtitleStyle.copy(animationStyle = anim))
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTagPrefix = "subtitle_anim"
                )

                EditsCustomSectionContainer {
                    EditsCustomSlider(
                        label = "Backdrop",
                        valueText = "${(subtitleStyle.backgroundAlpha * 100f).roundToInt()}%",
                        value = subtitleStyle.backgroundAlpha.coerceIn(0f, 1f),
                        onValueChange = { alpha ->
                            onUpdateSubtitleStyle(subtitleStyle.copy(backgroundAlpha = alpha))
                        },
                        valueRange = 0f..1f,
                        compact = true,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "subtitle_bg_alpha_slider"
                    )
                }

                EditsCustomToggleRow(
                    title = "All Caps Typography",
                    leadingIcon = EditorIcons.TextStyle,
                    leadingIconTint = KimoDesign.colors.warning,
                    checked = subtitleStyle.uppercase,
                    onCheckedChange = { enabled ->
                        onUpdateSubtitleStyle(subtitleStyle.copy(uppercase = enabled))
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "subtitle_uppercase_switch"
                )

                EditsCustomToggleRow(
                    title = "Active Word Highlight Pill",
                    leadingIcon = EditorIcons.ColorPalette,
                    leadingIconTint = KimoDesign.colors.success,
                    checked = subtitleStyle.wordHighlightBoxColorHex != null,
                    onCheckedChange = { enabled ->
                        onUpdateSubtitleStyle(
                            subtitleStyle.copy(
                                wordHighlightBoxColorHex = if (enabled) 0xFF00BF49 else null
                            )
                        )
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "subtitle_word_box_switch"
                )

                EditsCustomToggleRow(
                    title = "Neon Text Glow",
                    leadingIcon = AppIcons.Sparkle,
                    leadingIconTint = KimoDesign.colors.info,
                    checked = subtitleStyle.glowEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateSubtitleStyle(subtitleStyle.copy(glowEnabled = enabled))
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "subtitle_glow_switch"
                )

                EditsCustomToggleRow(
                    title = stringResource(R.string.studio_subtitles_stroke_label),
                    leadingIcon = EditorIcons.TextStyle,
                    leadingIconTint = KimoDesign.colors.info,
                    checked = subtitleStyle.strokeEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateSubtitleStyle(subtitleStyle.copy(strokeEnabled = enabled))
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "subtitle_stroke_switch"
                )

                EditsCustomToggleRow(
                    title = stringResource(R.string.studio_subtitles_burn_in_label),
                    leadingIcon = MediaIcons.FilmSlate,
                    leadingIconTint = KimoDesign.colors.trackAudio,
                    checked = subtitleStyle.burnInOnExport,
                    onCheckedChange = { enabled ->
                        onUpdateSubtitleStyle(subtitleStyle.copy(burnInOnExport = enabled))
                    },
                    hapticsEnabled = hapticsEnabled,
                    showBottomDivider = false,
                    testTag = "subtitle_burn_in_switch"
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CaptionsControlsPage(
    subtitles: List<SubtitleCue>,
    asrMode: AsrEngineMode,
    captionConfig: CaptionGenerationConfig,
    shrutiModelInstalled: Boolean,
    selectedAsrModelName: String?,
    hapticsEnabled: Boolean,
    onModeChange: (AsrEngineMode) -> Unit,
    onCaptionConfigChange: (CaptionGenerationConfig) -> Unit,
    onOpenAsrModelDownload: () -> Unit,
    onOpenAddCue: () -> Unit,
    onImportFile: () -> Unit,
    onExportSrt: () -> Unit,
    onExportVtt: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = KimoSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
    ) {
        Text(
            text = "Speech Engine",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        EditsCustomSegmentedBar(
            items = AsrEngineMode.entries,
            selectedItem = asrMode,
            labelFor = { it.label },
            onSelect = onModeChange,
            hapticsEnabled = hapticsEnabled,
            testTagPrefix = "asr_mode"
        )

        if (asrMode == AsrEngineMode.LOCAL_OFFLINE) {
            OfflineSpeechModelBanner(
                shrutiModelInstalled = shrutiModelInstalled,
                selectedAsrModelName = selectedAsrModelName,
                onOpenAsrModelDownload = onOpenAsrModelDownload
            )
        }

        EditsCustomSectionContainer {
            Text(
                text = "Audio / Video Source",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = captionConfig.sourceTarget.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            EditsCustomSegmentedBar(
                items = CaptionSourceTarget.entries,
                selectedItem = captionConfig.sourceTarget,
                labelFor = { it.label },
                onSelect = { target ->
                    onCaptionConfigChange(captionConfig.copy(sourceTarget = target))
                },
                scrollable = true,
                hapticsEnabled = hapticsEnabled,
                testTagPrefix = "caption_source"
            )
        }

        EditsCustomToggleRow(
            title = "Word-level highlight timing",
            leadingIcon = EditorIcons.CaptionTrack,
            leadingIconTint = MaterialTheme.colorScheme.primary,
            checked = captionConfig.wordLevelCaptions,
            onCheckedChange = { enabled ->
                onCaptionConfigChange(captionConfig.copy(wordLevelCaptions = enabled))
            },
            hapticsEnabled = hapticsEnabled,
            testTag = "caption_word_level_toggle"
        )

        EditsCustomToggleRow(
            title = "Speaker labels",
            leadingIcon = AudioIcons.Waveform,
            leadingIconTint = KimoDesign.colors.info,
            checked = captionConfig.includeSpeakerLabels,
            onCheckedChange = { enabled ->
                onCaptionConfigChange(captionConfig.copy(includeSpeakerLabels = enabled))
            },
            hapticsEnabled = hapticsEnabled,
            testTag = "caption_speaker_labels_toggle"
        )

        EditsCustomToggleRow(
            title = "Auto punctuation",
            leadingIcon = EditorIcons.TextStyle,
            leadingIconTint = KimoDesign.colors.success,
            checked = captionConfig.autoPunctuation,
            onCheckedChange = { enabled ->
                onCaptionConfigChange(captionConfig.copy(autoPunctuation = enabled))
            },
            hapticsEnabled = hapticsEnabled,
            showBottomDivider = false,
            testTag = "caption_punctuation_toggle"
        )

        EditsCustomDivider()

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EditsCustomActionPill(
                text = "+ Add Cue",
                leadingIcon = AppIcons.Add,
                onClick = onOpenAddCue,
                hapticsEnabled = hapticsEnabled,
                testTag = "subtitles_add_manual_button"
            )
            EditsCustomActionPill(
                text = "Import .SRT / .VTT",
                leadingIcon = AppIcons.Add,
                onClick = onImportFile,
                hapticsEnabled = hapticsEnabled,
                testTag = "subtitles_import_file_button"
            )
            if (subtitles.isNotEmpty()) {
                EditsCustomActionPill(
                    text = "Export .SRT",
                    leadingIcon = MediaIcons.Download,
                    onClick = onExportSrt,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "subtitles_export_srt_button"
                )
                EditsCustomActionPill(
                    text = stringResource(R.string.studio_subtitles_export_vtt),
                    leadingIcon = MediaIcons.Download,
                    onClick = onExportVtt,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "subtitles_export_vtt_button"
                )
            }
        }
    }
}

@Composable
private fun CaptionsCuesAndTranslatePage(
    subtitles: List<SubtitleCue>,
    hasAnyTranslation: Boolean,
    translationMode: TranslationEngineMode,
    targetTranslationLanguage: TranslationLanguage,
    subtitleDisplayMode: SubtitleDisplayMode,
    translationState: TranslationUiState,
    translationModelInstalled: Boolean,
    hapticsEnabled: Boolean,
    onTranslationModeChange: (TranslationEngineMode) -> Unit,
    onTargetTranslationLanguageChange: (TranslationLanguage) -> Unit,
    onSubtitleDisplayModeChange: (SubtitleDisplayMode) -> Unit,
    onTranslateSubtitles: () -> Unit,
    onClearTranslations: () -> Unit,
    onOpenTranslationModelDownload: () -> Unit,
    onOpenAddCue: () -> Unit,
    onExportSrt: () -> Unit,
    onExportVtt: () -> Unit,
    onSeekToUs: (Long) -> Unit,
    onEditCue: (SubtitleCue) -> Unit,
    onDeleteCue: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = KimoSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
    ) {
        EditsCustomSegmentedBar(
            items = TranslationEngineMode.entries,
            selectedItem = translationMode,
            labelFor = { it.label },
            onSelect = onTranslationModeChange,
            hapticsEnabled = hapticsEnabled,
            testTagPrefix = "translate_mode"
        )

        EditsCustomSegmentedBar(
            items = TranslationLanguage.entries,
            selectedItem = targetTranslationLanguage,
            labelFor = { it.label },
            onSelect = onTargetTranslationLanguageChange,
            scrollable = true,
            hapticsEnabled = hapticsEnabled,
            testTagPrefix = "translate_lang"
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EditsCustomPrimaryCta(
                text = stringResource(R.string.studio_translate_cta),
                leadingIcon = EditorIcons.Translate,
                enabled = subtitles.isNotEmpty() && translationState !is TranslationUiState.Translating,
                onClick = onTranslateSubtitles,
                hapticsEnabled = hapticsEnabled,
                modifier = Modifier.weight(1f),
                testTag = "subtitles_translate_all_button"
            )
            if (hasAnyTranslation) {
                EditsCustomActionPill(
                    text = "Clear",
                    leadingIcon = AppIcons.Delete,
                    destructive = true,
                    onClick = onClearTranslations,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "subtitles_clear_translations_button"
                )
            }
        }

        if (translationMode == TranslationEngineMode.LOCAL_OFFLINE && !translationModelInstalled) {
            EditsCustomSectionContainer {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "OPUS-MT Pack Recommended",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Download offline translation pack (48 MB) for accurate bilingual captions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    EditsCustomActionPill(
                        text = "Download",
                        leadingIcon = MediaIcons.Download,
                        onClick = onOpenTranslationModelDownload,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "subtitles_download_translation_model"
                    )
                }
            }
        }

        Text(
            text = stringResource(R.string.studio_bilingual_display_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        EditsCustomSegmentedBar(
            items = SubtitleDisplayMode.entries,
            selectedItem = subtitleDisplayMode,
            labelFor = { it.label },
            onSelect = onSubtitleDisplayModeChange,
            hapticsEnabled = hapticsEnabled,
            testTagPrefix = "subtitle_display_mode"
        )

        when (translationState) {
            is TranslationUiState.Translating -> {
                EditsCustomSectionContainer {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
                    ) {
                        StudioLoadingSpinner(
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.5.dp,
                            size = 22.dp
                        )
                        Text(
                            text = translationState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            is TranslationUiState.Error -> {
                StudioNotificationBanner(
                    visible = true,
                    message = translationState.message,
                    type = StudioNotificationType.WARNING,
                    actionLabel = if (subtitles.isNotEmpty()) "Retry" else null,
                    onAction = onTranslateSubtitles,
                    onDismiss = {}
                )
            }
            is TranslationUiState.Ready -> {
                val res = translationState.result
                if (!res.notice.isNullOrBlank()) {
                    StudioNotificationBanner(
                        visible = true,
                        message = res.notice,
                        type = StudioNotificationType.INFO,
                        onDismiss = {}
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (res.usedCloudGemini) MediaIcons.CloudDone else MediaIcons.OfflineBolt,
                        contentDescription = null,
                        tint = if (res.usedCloudGemini) KimoDesign.colors.info else KimoDesign.colors.success,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${res.engineLabel} • ${res.translatedCues.size} cues → ${res.targetLanguage.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            TranslationUiState.Idle -> Unit
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EditsCustomActionPill(
                text = "+ Cue",
                leadingIcon = AppIcons.Add,
                onClick = onOpenAddCue,
                hapticsEnabled = hapticsEnabled,
                testTag = "subtitles_add_manual_button"
            )
            if (subtitles.isNotEmpty()) {
                EditsCustomActionPill(
                    text = "Export .SRT",
                    leadingIcon = MediaIcons.Download,
                    onClick = onExportSrt,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "subtitles_export_srt_button"
                )
                EditsCustomActionPill(
                    text = stringResource(R.string.studio_subtitles_export_vtt),
                    leadingIcon = MediaIcons.Download,
                    onClick = onExportVtt,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "subtitles_export_vtt_button"
                )
            }
        }

        if (subtitles.isNotEmpty()) {
            Text(
                text = "Timeline Captions (${subtitles.size})",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            subtitles.sortedBy { it.startUs }.forEach { cue ->
                EditsCustomSectionContainer(
                    modifier = Modifier
                        .clickable { onSeekToUs(cue.startUs) }
                        .testTag("subtitle_cue_card_${cue.id}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val langTag = if (!cue.targetLanguage.isNullOrBlank()) {
                                "${cue.sourceLanguage} → ${cue.targetLanguage}"
                            } else {
                                cue.sourceLanguage
                            }
                            Text(
                                text = "${formatCueSec(cue.startUs)} – ${formatCueSec(cue.endUs)} • $langTag",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = cue.originalText,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!cue.translatedText.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = cue.translatedText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = KimoDesign.colors.trackAudio,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            StudioIconButton(
                                icon = AppIcons.Edit,
                                contentDescription = "Edit subtitle cue",
                                onClick = { onEditCue(cue) },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "subtitle_edit_${cue.id}"
                            )
                            StudioIconButton(
                                icon = AppIcons.Delete,
                                contentDescription = "Delete subtitle cue",
                                tint = KimoDesign.colors.destructive,
                                onClick = { onDeleteCue(cue.id) },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "subtitle_delete_${cue.id}"
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineSpeechModelBanner(
    shrutiModelInstalled: Boolean,
    selectedAsrModelName: String?,
    onOpenAsrModelDownload: () -> Unit
) {
    Surface(
        onClick = onOpenAsrModelDownload,
        color = if (shrutiModelInstalled) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("subtitles_download_asr_model")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (shrutiModelInstalled) AppIcons.CheckCircleFilled else MediaIcons.Download,
                    contentDescription = "Speech models",
                    tint = if (shrutiModelInstalled) KimoDesign.colors.success else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        text = when {
                            selectedAsrModelName == null -> "No Speech Model Selected"
                            shrutiModelInstalled -> "Speech Ready"
                            else -> "Download Selected Model"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = selectedAsrModelName ?: "Oriserve Hinglish • Whisper • Indic Packs",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
            ) {
                Text(
                    text = when {
                        selectedAsrModelName == null -> "Choose"
                        shrutiModelInstalled -> "Change"
                        else -> "Get Pack"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun AsrStateStatusCard(
    asrState: AsrUiState,
    onOpenAsrModelDownload: () -> Unit,
    onRetry: () -> Unit
) {
    when (asrState) {
        is AsrUiState.Transcribing -> {
            EditsCustomSectionContainer(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
                ) {
                    StudioLoadingSpinner(
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 2.5.dp,
                        size = 22.dp
                    )
                    Text(
                        text = asrState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
        is AsrUiState.ModelRequired -> {
            StudioNotificationBanner(
                visible = true,
                message = asrState.message,
                type = StudioNotificationType.WARNING,
                actionLabel = "Download Model",
                onAction = onOpenAsrModelDownload,
                onDismiss = {}
            )
        }
        is AsrUiState.Error -> {
            StudioNotificationBanner(
                visible = true,
                message = asrState.message,
                type = StudioNotificationType.WARNING,
                actionLabel = "Retry",
                onAction = onRetry,
                onDismiss = {}
            )
        }
        is AsrUiState.Ready -> {
            val res = asrState.result
            if (!res.notice.isNullOrBlank()) {
                StudioNotificationBanner(
                    visible = true,
                    message = res.notice,
                    type = StudioNotificationType.INFO,
                    onDismiss = {}
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (res.usedCloudGemini) MediaIcons.CloudDone else MediaIcons.OfflineBolt,
                    contentDescription = null,
                    tint = if (res.usedCloudGemini) KimoDesign.colors.info else KimoDesign.colors.success,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "${res.engineLabel} • ${res.cues.size} cues (${res.detectedLanguage})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        AsrUiState.Idle -> Unit
    }
}

@Composable
private fun SubtitleStylePreviewCard(
    sampleCue: SubtitleCue?,
    style: SubtitleStyleSpec,
    displayMode: SubtitleDisplayMode
) {
    val previewCue = remember(sampleCue) {
        sampleCue ?: SubtitleCue(
            id = "preview",
            startUs = 0L,
            endUs = 2_400_000L,
            originalText = "Create your story offline",
            translatedText = "ऑफ़लाइन अपनी कहानी बनाएं"
        )
    }
    val cueDurationUs = remember(previewCue) {
        (previewCue.endUs - previewCue.startUs).coerceIn(1_200_000L, 4_000_000L)
    }

    var liveOffsetUs by remember(previewCue.id, style.animationStyle) { mutableLongStateOf(0L) }
    LaunchedEffect(previewCue.id, style.animationStyle, cueDurationUs) {
        val loopCycleUs = cueDurationUs + 450_000L
        var elapsedUs = 0L
        while (true) {
            liveOffsetUs = elapsedUs.coerceAtMost(cueDurationUs)
            delay(33L)
            elapsedUs = (elapsedUs + 33_000L) % loopCycleUs
        }
    }

    val frame = SubtitleStyleEngine.evaluateRenderFrame(
        cue = previewCue,
        playheadUs = previewCue.startUs + liveOffsetUs,
        style = style,
        displayMode = displayMode
    )
    val accentColor = Color(style.accentColorHex)
    val placement = SubtitleStyleEngine.resolvePlacement(style.verticalPosition)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(118.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(KimoDesign.colors.mediaStageBackground)
            .border(1.dp, accentColor.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
            .padding(horizontal = KimoSpacing.sm, vertical = 10.dp)
            .testTag("subtitle_live_preview_card")
    ) {
        KimoAnimatedSubtitleOverlay(
            frame = frame,
            style = style,
            fontScaleFactor = 0.92f,
            modifier = Modifier
                .align(
                    when (placement) {
                        SubtitleVerticalPlacement.TOP -> Alignment.TopCenter
                        SubtitleVerticalPlacement.MIDDLE -> Alignment.Center
                        SubtitleVerticalPlacement.BOTTOM -> Alignment.BottomCenter
                    }
                )
                .graphicsLayer {
                    translationY = frame.translateYFraction * 84f
                }
        )
    }
}

private fun formatCueSec(us: Long): String {
    return String.format(Locale.US, "%.1fs", us.coerceAtLeast(0L) / 1_000_000.0)
}
