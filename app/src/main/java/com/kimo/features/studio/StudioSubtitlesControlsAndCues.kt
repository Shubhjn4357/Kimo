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


@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CaptionsControlsPage(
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
internal fun CaptionsCuesAndTranslatePage(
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

