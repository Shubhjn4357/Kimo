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
import com.kimo.design.components.EditsCustomPrimaryCta
import com.kimo.design.components.EditsCustomSectionContainer
import com.kimo.design.components.EditsCustomSegmentedBar
import com.kimo.design.components.EditsCustomSlider
import com.kimo.design.components.EditsCustomToggleRow
import com.kimo.design.components.KimoEditsColorPanel
import com.kimo.design.components.StudioAlertDialog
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

internal enum class SubtitlesSheetPage(val title: String) {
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

    val subtitleModeTabs = remember {
        listOf(
            EditsIconTabItem(SubtitlesSheetPage.MAIN, "Captions", "subtitles_tab_main", icon = EditorIcons.CaptionTrack),
            EditsIconTabItem(SubtitlesSheetPage.LANGUAGE, "Spoken language", "subtitles_tab_language", icon = AudioIcons.Waveform),
            EditsIconTabItem(SubtitlesSheetPage.STYLES, "Styles", "subtitles_tab_styles", isColorWheel = true),
            EditsIconTabItem(SubtitlesSheetPage.CONTROLS, "Controls", "subtitles_tab_controls", icon = EditorIcons.Tune),
            EditsIconTabItem(SubtitlesSheetPage.CUES_TRANSLATE, "Cues & translate", "subtitles_tab_cues", icon = EditorIcons.Translate),
            EditsIconTabItem(SubtitlesSheetPage.TEXT_DOC_EDIT, "Edit by text", "subtitles_tab_doc", textGlyph = "Aa")
        )
    }

    KimoToolDrawer(
        title = currentPage.title,
        headerMetaText = if (subtitles.isEmpty()) null else "${subtitles.size} cues",
        tabs = subtitleModeTabs,
        selectedTab = currentPage,
        onSelectTab = { currentPage = it },
        onDismiss = onDismiss,
        hapticsEnabled = hapticsEnabled,
        isSubPage = currentPage != SubtitlesSheetPage.MAIN,
        onBack = { currentPage = SubtitlesSheetPage.MAIN },
        useCustomSubPageHeader = true,
        showTabs = true,
        animateTabChanges = true,
        backTestTag = "subtitles_subpage_back",
        confirmTestTag = "subtitles_drawer_close",
        bottomPadding = 0.dp,
        verticalSpacing = 6.dp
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

