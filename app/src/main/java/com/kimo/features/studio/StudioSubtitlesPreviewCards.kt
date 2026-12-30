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
internal fun OfflineSpeechModelBanner(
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
internal fun AsrStateStatusCard(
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
internal fun SubtitleStylePreviewCard(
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

internal fun formatCueSec(us: Long): String {
    return String.format(Locale.US, "%.1fs", us.coerceAtLeast(0L) / 1_000_000.0)
}
