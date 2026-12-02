package com.kimo.features.studio
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.kimo.core.storage.BrandKitRepository
import com.kimo.core.subtitles.SubtitleStyleEngine
import com.kimo.core.subtitles.SubtitleTemplatePreset
import com.kimo.core.subtitles.SubtitleVerticalPlacement
import com.kimo.core.translation.SubtitleDisplayMode
import com.kimo.core.translation.TranslationEngineMode
import com.kimo.core.translation.TranslationLanguage
import com.kimo.core.translation.TranslationUiState
import com.kimo.design.components.StudioAlertDialog
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioNotificationBanner
import com.kimo.design.components.StudioNotificationType
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSegmentedCapsule
import com.kimo.design.components.StudioSettingSwitchRow
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoSpacing
import java.util.Locale
import kotlin.math.roundToInt

private enum class SubtitlesDrawerTab(val label: String) {
    CAPTIONS("Captions"),
    TRANSLATE("Translate"),
    STYLE("Style")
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
    translationModelInstalled: Boolean = false,
    onOpenAsrModelDownload: () -> Unit = {},
    onOpenTranslationModelDownload: () -> Unit = {},
    onImportSubtitles: (List<SubtitleCue>) -> Unit = {},
    captionConfig: CaptionGenerationConfig = CaptionGenerationConfig(),
    onCaptionConfigChange: (CaptionGenerationConfig) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var activeTab by rememberSaveable { mutableStateOf(SubtitlesDrawerTab.CAPTIONS) }
    var editingCue by remember { mutableStateOf<SubtitleCue?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var editTextInput by rememberSaveable { mutableStateOf("") }
    var editTranslationInput by rememberSaveable { mutableStateOf("") }
    var editStartSecInput by rememberSaveable { mutableStateOf("0.0") }
    var editEndSecInput by rememberSaveable { mutableStateOf("2.5") }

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

    StudioBottomDrawer(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = KimoSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = when (activeTab) {
                            SubtitlesDrawerTab.CAPTIONS -> EditorIcons.Subtitles
                            SubtitlesDrawerTab.TRANSLATE -> EditorIcons.Translate
                            SubtitlesDrawerTab.STYLE -> EditorIcons.ColorPalette
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.studio_subtitles_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioBorderlessButton(
                    text = "Import .SRT / .VTT",
                    leadingIcon = AppIcons.Add,
                    onClick = { importSubtitleLauncher.launch(arrayOf("text/*", "application/x-subrip", "application/octet-stream")) },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "subtitles_import_file_button"
                )
                if (subtitles.isNotEmpty()) {
                    StudioBorderlessButton(
                        text = "Export .SRT",
                        leadingIcon = MediaIcons.Download,
                        onClick = { srtSaveLauncher.launch("$safeBaseName.srt") },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "subtitles_export_srt_button"
                    )
                    StudioBorderlessButton(
                        text = stringResource(R.string.studio_subtitles_export_vtt),
                        leadingIcon = MediaIcons.Download,
                        onClick = { vttSaveLauncher.launch("$safeBaseName.vtt") },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "subtitles_export_vtt_button"
                    )
                }
            }

            Text(
                text = stringResource(R.string.studio_subtitles_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Reusable 3-Tab Switcher: Captions (M6) | Translate (M7) | Style (M8)
            StudioSegmentedCapsule(
                items = SubtitlesDrawerTab.entries,
                selectedItem = activeTab,
                labelFor = { tab ->
                    if (tab == SubtitlesDrawerTab.TRANSLATE && hasAnyTranslation) {
                        "${tab.label} •"
                    } else {
                        tab.label
                    }
                },
                onSelect = { activeTab = it },
                hapticsEnabled = hapticsEnabled,
                testTagFor = { "subtitles_tab_${it.name.lowercase()}" }
            )

            when (activeTab) {
                SubtitlesDrawerTab.CAPTIONS -> {
                    StudioSegmentedCapsule(
                        items = AsrEngineMode.entries,
                        selectedItem = asrMode,
                        labelFor = { it.label },
                        onSelect = onModeChange,
                        hapticsEnabled = hapticsEnabled,
                        testTagFor = { "asr_mode_${it.name.lowercase()}" }
                    )

                    StudioExpressiveButtonGroup(
                        items = AsrLanguage.entries,
                        selectedItem = asrLanguage,
                        labelFor = { it.label },
                        onSelect = onLanguageChange,
                        hapticsEnabled = hapticsEnabled,
                        testTagPrefix = "asr_lang"
                    )

                    // Phase 8.1 Explicit Transcription Source Selector (never silently overrides user choice)
                    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                            StudioExpressiveButtonGroup(
                                items = CaptionSourceTarget.entries,
                                selectedItem = captionConfig.sourceTarget,
                                labelFor = { it.label },
                                onSelect = { target ->
                                    onCaptionConfigChange(captionConfig.copy(sourceTarget = target))
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTagPrefix = "caption_source"
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StudioBorderlessButton(
                                    text = if (captionConfig.wordLevelCaptions) "Word-Level ON" else "Sentence-Level",
                                    selected = captionConfig.wordLevelCaptions,
                                    onClick = {
                                        onCaptionConfigChange(
                                            captionConfig.copy(wordLevelCaptions = !captionConfig.wordLevelCaptions)
                                        )
                                    },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "caption_word_level_toggle"
                                )
                                StudioBorderlessButton(
                                    text = "Speakers",
                                    selected = captionConfig.includeSpeakerLabels,
                                    onClick = {
                                        onCaptionConfigChange(
                                            captionConfig.copy(includeSpeakerLabels = !captionConfig.includeSpeakerLabels)
                                        )
                                    },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "caption_speaker_labels_toggle"
                                )
                                StudioBorderlessButton(
                                    text = "Punctuation",
                                    selected = captionConfig.autoPunctuation,
                                    onClick = {
                                        onCaptionConfigChange(
                                            captionConfig.copy(autoPunctuation = !captionConfig.autoPunctuation)
                                        )
                                    },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "caption_punctuation_toggle"
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StudioPrimaryPillButton(
                            text = if (subtitles.isEmpty()) {
                                stringResource(R.string.studio_subtitles_generate)
                            } else {
                                "Regenerate Cues"
                            },
                            leadingIcon = AppIcons.Sparkle,
                            enabled = asrState !is AsrUiState.Transcribing,
                            onClick = { onGenerateSubtitles(subtitles.isNotEmpty()) },
                            hapticsEnabled = hapticsEnabled,
                            modifier = Modifier.weight(1f),
                            testTag = "subtitles_generate_button"
                        )
                        StudioBorderlessButton(
                            text = "+ Cue",
                            leadingIcon = AppIcons.Add,
                            onClick = {
                                val startSec = playheadUs.coerceAtLeast(0L) / 1_000_000.0
                                editTextInput = ""
                                editTranslationInput = ""
                                editStartSecInput = String.format(Locale.US, "%.1f", startSec)
                                editEndSecInput = String.format(Locale.US, "%.1f", startSec + 2.5)
                                showAddDialog = true
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "subtitles_add_manual_button"
                        )
                    }

                    if (asrMode == AsrEngineMode.LOCAL_OFFLINE) {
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
                                            text = if (shrutiModelInstalled) "Speech Ready" else "Speech Models",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        Text(
                                            text = "Whisper • Indic Packs",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                ) {
                                    Text(
                                        text = if (shrutiModelInstalled) "Models" else "Get Pack",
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

                    when (asrState) {
                        is AsrUiState.Transcribing -> {
                            StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
                                ) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.primary,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(22.dp)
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
                                onAction = { onGenerateSubtitles(true) },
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

                SubtitlesDrawerTab.TRANSLATE -> {
                    StudioSegmentedCapsule(
                        items = TranslationEngineMode.entries,
                        selectedItem = translationMode,
                        labelFor = { it.label },
                        onSelect = onTranslationModeChange,
                        hapticsEnabled = hapticsEnabled,
                        testTagFor = { "translate_mode_${it.name.lowercase()}" }
                    )

                    StudioExpressiveButtonGroup(
                        items = TranslationLanguage.entries,
                        selectedItem = targetTranslationLanguage,
                        labelFor = { it.label },
                        onSelect = onTargetTranslationLanguageChange,
                        hapticsEnabled = hapticsEnabled,
                        testTagPrefix = "translate_lang"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StudioPrimaryPillButton(
                            text = stringResource(R.string.studio_translate_cta),
                            leadingIcon = EditorIcons.Translate,
                            enabled = subtitles.isNotEmpty() && translationState !is TranslationUiState.Translating,
                            onClick = { onTranslateSubtitles(hasAnyTranslation) },
                            hapticsEnabled = hapticsEnabled,
                            modifier = Modifier.weight(1f),
                            testTag = "subtitles_translate_all_button"
                        )
                        if (hasAnyTranslation) {
                            StudioBorderlessButton(
                                text = "Clear",
                                leadingIcon = AppIcons.Delete,
                                tint = KimoDesign.colors.destructive,
                                onClick = onClearTranslations,
                                hapticsEnabled = hapticsEnabled,
                                testTag = "subtitles_clear_translations_button"
                            )
                        }
                    }

                    if (translationMode == TranslationEngineMode.LOCAL_OFFLINE && !translationModelInstalled) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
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
                                StudioBorderlessButton(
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
                    StudioSegmentedCapsule(
                        items = SubtitleDisplayMode.entries,
                        selectedItem = subtitleDisplayMode,
                        labelFor = { it.label },
                        onSelect = onSubtitleDisplayModeChange,
                        hapticsEnabled = hapticsEnabled,
                        testTagFor = { "subtitle_display_mode_${it.name.lowercase()}" }
                    )

                    when (translationState) {
                        is TranslationUiState.Translating -> {
                            StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
                                ) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.primary,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(22.dp)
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
                                onAction = { onTranslateSubtitles(true) },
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
                }

                SubtitlesDrawerTab.STYLE -> {
                    SubtitleStylePreviewCard(
                        sampleCue = subtitles.firstOrNull(),
                        style = subtitleStyle,
                        displayMode = subtitleDisplayMode
                    )

                    Text(
                        text = "Live Animated Caption Templates",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AnimatedSubtitleTemplateCarousel(
                        selectedTemplateId = subtitleStyle.templateId,
                        brandKit = brandKit,
                        sampleText = subtitles.firstOrNull()?.originalText ?: "Clean cuts flow fast",
                        onSelectPreset = onApplySubtitlePreset
                    )

                    Text(
                        text = "Animation",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StudioSegmentedCapsule(
                        items = SubtitleAnimationStyle.entries,
                        selectedItem = subtitleStyle.animationStyle,
                        labelFor = { it.label },
                        onSelect = { anim ->
                            onUpdateSubtitleStyle(subtitleStyle.copy(animationStyle = anim))
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTagFor = { "subtitle_anim_${it.name.lowercase()}" }
                    )

                    Text(
                        text = "Typography",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StudioExpressiveButtonGroup(
                        items = BrandKitRepository.fontOptions,
                        selectedItem = BrandKitRepository.fontOptions.firstOrNull { it.first == subtitleStyle.fontKey }
                            ?: BrandKitRepository.fontOptions.first(),
                        labelFor = { it.second },
                        onSelect = { (key, _) ->
                            onUpdateSubtitleStyle(subtitleStyle.copy(fontKey = key))
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTagPrefix = "subtitle_font"
                    )

                    Text(
                        text = "Canvas Placement",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StudioSegmentedCapsule(
                        items = SubtitleVerticalPlacement.entries,
                        selectedItem = SubtitleStyleEngine.resolvePlacement(subtitleStyle.verticalPosition),
                        labelFor = { it.label },
                        onSelect = { placement ->
                            onUpdateSubtitleStyle(subtitleStyle.copy(verticalPosition = placement.normalizedY))
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTagFor = { "subtitle_pos_${it.name.lowercase()}" }
                    )

                    // Font Size & Pill Opacity Sliders
                    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Size",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = "${subtitleStyle.fontSizeSp.roundToInt()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Slider(
                            value = subtitleStyle.fontSizeSp.coerceIn(10f, 34f),
                            onValueChange = { size ->
                                onUpdateSubtitleStyle(subtitleStyle.copy(fontSizeSp = size))
                            },
                            valueRange = 10f..34f,
                            modifier = Modifier.testTag("subtitle_size_slider")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Backdrop",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = "${(subtitleStyle.backgroundAlpha * 100f).roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Slider(
                            value = subtitleStyle.backgroundAlpha.coerceIn(0f, 1f),
                            onValueChange = { alpha ->
                                onUpdateSubtitleStyle(subtitleStyle.copy(backgroundAlpha = alpha))
                            },
                            valueRange = 0f..1f,
                            modifier = Modifier.testTag("subtitle_bg_alpha_slider")
                        )
                    }

                    // Accent & Highlight Color Swatches
                    Text(
                        text = "Highlight & Bilingual Accent",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val swatches = remember(brandKit) {
                            BrandKitRepository.colorSwatches
                        }
                        swatches.forEach { swatch ->
                            val selected = subtitleStyle.accentColorHex == swatch.colorHex
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(swatch.colorHex))
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.25f),
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        onUpdateSubtitleStyle(subtitleStyle.copy(accentColorHex = swatch.colorHex))
                                    }
                                    .testTag("subtitle_accent_${swatch.id}")
                            )
                        }
                    }

                    StudioSettingSwitchRow(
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

                    StudioSettingSwitchRow(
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

                    StudioSettingSwitchRow(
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

                    StudioSettingSwitchRow(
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

                    StudioSettingSwitchRow(
                        title = stringResource(R.string.studio_subtitles_burn_in_label),
                        leadingIcon = MediaIcons.FilmSlate,
                        leadingIconTint = KimoDesign.colors.trackAudio,
                        checked = subtitleStyle.burnInOnExport,
                        onCheckedChange = { enabled ->
                            onUpdateSubtitleStyle(subtitleStyle.copy(burnInOnExport = enabled))
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "subtitle_burn_in_switch"
                    )
                }
            }

            // Shared Editable Cue List (shown on Captions & Translate tabs)
            if (activeTab != SubtitlesDrawerTab.STYLE) {
                if (subtitles.isEmpty()) {
                    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No subtitles on timeline yet. Tap Auto Subtitles to detect speech windows offline or add a manual caption at the playhead.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Text(
                        text = "Timeline Captions (${subtitles.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    subtitles.sortedBy { it.startUs }.forEach { cue ->
                        StudioSurfaceCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("subtitle_cue_card_${cue.id}"),
                            onClick = { onSeekToUs(cue.startUs) }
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
                                        onClick = {
                                            editingCue = cue
                                            editTextInput = cue.originalText
                                            editTranslationInput = cue.translatedText.orEmpty()
                                            editStartSecInput = String.format(Locale.US, "%.2f", cue.startUs / 1_000_000.0)
                                            editEndSecInput = String.format(Locale.US, "%.2f", cue.endUs / 1_000_000.0)
                                        },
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

    // Continuous 30fps live animated playhead cycling through Karaoke word highlights, Fade Pop, and Slide Up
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
    val fontFamily = remember(style.fontKey) { SubtitleStyleEngine.resolveComposeFontFamily(style.fontKey) }
    val accentColor = Color(style.accentColorHex)
    val textColor = Color(style.textColorHex)
    val pillBg = Color(style.backgroundColorHex).copy(alpha = style.backgroundAlpha.coerceIn(0f, 1f))
    val shadow = if (style.strokeEnabled) {
        Shadow(color = Color.Black, offset = Offset(0f, 2f), blurRadius = 6f)
    } else {
        null
    }
    val placement = SubtitleStyleEngine.resolvePlacement(style.verticalPosition)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("subtitle_live_preview_card"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Live preview metadata strip (Animation + Font + Brand/Accent Swatch + Placement)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(KimoDesign.colors.success)
                )
                Text(
                    text = "LIVE PREVIEW • ${style.animationStyle.label} • ${placement.name.lowercase().replaceFirstChar { it.uppercase() }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = KimoDesign.colors.info
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(textColor)
                        .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                )
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                        .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                )
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(Color(style.backgroundColorHex))
                        .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                )
            }
        }

        // Clean cinematic live subtitle stage powered by KimoAnimatedSubtitleOverlay
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF0C1018))
                .border(1.dp, accentColor.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                .padding(horizontal = KimoSpacing.sm, vertical = 12.dp)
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
                        translationY = frame.translateYFraction * 96f
                    }
            )
        }
    }
}

private fun formatCueSec(us: Long): String {
    return String.format(Locale.US, "%.1fs", us.coerceAtLeast(0L) / 1_000_000.0)
}
