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


@Composable
internal fun CaptionsMainPage(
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
internal fun CaptionsLanguagePage(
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
internal fun CaptionsStylesPage(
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
