package com.kimo.features.studio

import android.content.Intent
import android.net.Uri
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.kimo.R
import com.kimo.core.ai.AiAnalysisMode
import com.kimo.core.ai.AiAnalysisUiState
import com.kimo.core.ai.MediaAnalysisResult
import com.kimo.core.ai.SmartClipSuggestion
import com.kimo.core.asr.AsrEngineMode
import com.kimo.core.asr.AsrLanguage
import com.kimo.core.asr.AsrUiState
import com.kimo.core.asr.CaptionGenerationConfig
import com.kimo.core.asr.CaptionSourceTarget
import com.kimo.core.asr.FillerRemovalMode
import com.kimo.core.audio.SoundLibraryItem
import com.kimo.core.audio.VoiceoverLanguage
import com.kimo.core.audio.VoiceoverRecordingSnapshot
import com.kimo.core.audio.VoiceoverRecordStatus
import com.kimo.core.audio.VoiceoverUiState
import com.kimo.core.export.DeviceCodecProfile
import com.kimo.core.export.ExportRenderProfile
import com.kimo.core.export.ExportState
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.BrandKitSpec
import com.kimo.core.model.ClipTransitionSpec
import com.kimo.core.model.DoodleAnimationType
import com.kimo.core.model.DoodleBrushStyle
import com.kimo.core.model.DoodleLayerSpec
import com.kimo.core.model.DoodlePoint
import com.kimo.core.model.DoodleStrokeSpec
import com.kimo.core.model.EasingSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.KeyframeButtonState
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.TimelineTrimMode
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.SubtitleStyleSpec
import com.kimo.core.model.TrackType
import com.kimo.core.model.TransformSpec
import com.kimo.core.model.VoiceCharacterPreset
import com.kimo.core.motion.MotionCurveEvaluator
import com.kimo.core.playback.TimelinePlaybackSnapshot
import com.kimo.core.storage.ProjectCheckpoint
import com.kimo.core.storage.ProjectRecoveryDraft
import com.kimo.core.subtitles.SubtitleTemplatePreset
import com.kimo.core.timeline.EditHistoryEntry
import com.kimo.core.translation.SubtitleDisplayMode
import com.kimo.core.translation.TranslationEngineMode
import com.kimo.core.translation.TranslationLanguage
import com.kimo.core.translation.TranslationUiState
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.EditsPreviewTileCard
import com.kimo.design.components.StudioAlertDialog
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioNotificationBanner
import com.kimo.design.components.StudioNotificationType
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoDesign
import com.kimo.features.MediaLibraryState
import com.kimo.features.PreviewSelectionState
import com.kimo.features.SelectedMediaState
import com.kimo.features.StudioNotificationMessage
import java.io.File
import kotlin.math.abs

@Composable
internal fun StudioTopHeaderRow(
    project: EditorProject,
    deviceCodecProfile: DeviceCodecProfile,
    optimizeForFasterEditing: Boolean,
    onToggleOptimizeForFasterEditing: ((Boolean) -> Unit)?,
    notification: StudioNotificationMessage?,
    missingAssetIds: Set<String>,
    showProjectDropdown: Boolean,
    showFormatPopover: Boolean,
    hapticsEnabled: Boolean,
    onBack: () -> Unit,
    onShowProjectDropdownChange: (Boolean) -> Unit,
    onShowFormatPopoverChange: (Boolean) -> Unit,
    onOpenRenameDialog: () -> Unit,
    onOpenBrandKitDrawer: () -> Unit,
    onOpenEditHistoryDialog: () -> Unit,
    onOpenCoverOptionsSheet: () -> Unit,
    onOpenSearchSheet: () -> Unit,
    onUpdateProjectVideoFormat: (ExportResolution?, Int?) -> Unit,
    onUpdateAspect: (AspectRatioPreset) -> Unit,
    onOpenExportDrawer: () -> Unit,
    onDismissNotification: () -> Unit,
    onRelinkAssetClick: (String) -> Unit,
    simpleStudioMode: Boolean = false,
    onToggleSimpleStudioMode: (Boolean) -> Unit = {},
    onOpenQuickGuide: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.weight(1f)
        ) {
            StudioIconButton(
                icon = AppIcons.Close,
                contentDescription = stringResource(R.string.cd_back),
                onClick = onBack,
                containerColor = Color.Transparent,
                hapticsEnabled = hapticsEnabled,
                testTag = "studio_back_button"
            )
            Box(modifier = Modifier.weight(1f, fill = false)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .defaultMinSize(minHeight = 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onShowProjectDropdownChange(true) }
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                        .testTag("studio_rename_title_trigger")
                ) {
                    Text(
                        text = project.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(
                        imageVector = AppIcons.ExpandMore,
                        contentDescription = "Project menu",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
                DropdownMenu(
                    expanded = showProjectDropdown,
                    onDismissRequest = { onShowProjectDropdownChange(false) },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(16.dp)
                ) {
                    DropdownMenuItem(
                        text = { Text("Rename project") },
                        leadingIcon = { Icon(AppIcons.Edit, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            onShowProjectDropdownChange(false)
                            onOpenRenameDialog()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Brand Kit") },
                        leadingIcon = { Icon(EditorIcons.ColorPalette, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            onShowProjectDropdownChange(false)
                            onOpenBrandKitDrawer()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Edit history") },
                        leadingIcon = { Icon(AppIcons.History, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            onShowProjectDropdownChange(false)
                            onOpenEditHistoryDialog()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Cover frame") },
                        leadingIcon = { Icon(MediaIcons.Gallery, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            onShowProjectDropdownChange(false)
                            onOpenCoverOptionsSheet()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Quick guide") },
                        leadingIcon = { Icon(AppIcons.Sparkle, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            onShowProjectDropdownChange(false)
                            onOpenQuickGuide()
                        }
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(
                onClick = {
                    onToggleSimpleStudioMode(!simpleStudioMode)
                },
                shape = CircleShape,
                color = if (simpleStudioMode) {
                    Color(0xFF34D399).copy(alpha = 0.18f)
                } else {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                },
                border = androidx.compose.foundation.BorderStroke(
                    width = 1.dp,
                    color = if (simpleStudioMode) {
                        Color(0xFF34D399).copy(alpha = 0.72f)
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                    }
                ),
                modifier = Modifier
                    .defaultMinSize(minHeight = 32.dp)
                    .testTag("studio_workspace_mode_toggle")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (simpleStudioMode) "Simple" else "Pro",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (simpleStudioMode) Color(0xFF34D399) else MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                }
            }
            StudioIconButton(
                icon = AppIcons.Search,
                contentDescription = "Search timeline",
                onClick = onOpenSearchSheet,
                containerColor = Color.Transparent,
                hapticsEnabled = hapticsEnabled,
                testTag = "studio_search_button"
            )
            Box {
                val resShortLabel = when (project.targetResolution) {
                    ExportResolution.HD_720P -> "HD"
                    ExportResolution.FHD_1080P -> "FHD"
                    ExportResolution.QHD_2K -> "2K"
                    ExportResolution.UHD_4K -> "4K"
                    ExportResolution.UHD_8K -> "8K"
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .defaultMinSize(minWidth = 44.dp, minHeight = 40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onShowFormatPopoverChange(true) }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("studio_format_popover_trigger")
                ) {
                    Text(
                        text = resShortLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1
                    )
                }

                DropdownMenu(
                    expanded = showFormatPopover,
                    onDismissRequest = { onShowFormatPopoverChange(false) },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.width(284.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Resolution",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                listOf(
                                    ExportResolution.HD_720P to "HD",
                                    ExportResolution.FHD_1080P to "FHD",
                                    ExportResolution.QHD_2K to "2K",
                                    ExportResolution.UHD_4K to "4K",
                                    ExportResolution.UHD_8K to "8K"
                                ).filter { (res, _) ->
                                    res == ExportResolution.HD_720P ||
                                        res == ExportResolution.FHD_1080P ||
                                        res == project.targetResolution ||
                                        deviceCodecProfile.supportsResolutionAnyCodec(res)
                                }.forEach { (res, badge) ->
                                    val sel = project.targetResolution == res
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surfaceVariant)
                                            .clickable { onUpdateProjectVideoFormat(res, null) }
                                            .padding(vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = badge,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (sel) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Frame rate",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val popoverFps = buildList {
                                    add(24)
                                    add(30)
                                    add(60)
                                    if (deviceCodecProfile.supports120fps || project.frameRateNumerator >= 120) {
                                        add(120)
                                    }
                                }
                                popoverFps.forEach { fps ->
                                    val sel = project.frameRateNumerator == fps
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surfaceVariant)
                                            .clickable { onUpdateProjectVideoFormat(null, fps) }
                                            .padding(vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = "$fps",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (sel) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Aspect ratio",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    AspectRatioPreset.PORTRAIT_9_16,
                                    AspectRatioPreset.PORTRAIT_3_4,
                                    AspectRatioPreset.SQUARE_1_1,
                                    AspectRatioPreset.LANDSCAPE_16_9
                                ).forEach { ratio ->
                                    val sel = project.aspectRatio == ratio
                                    EditsPreviewTileCard(
                                        selected = sel,
                                        onClick = { onUpdateAspect(ratio) },
                                        cornerRadius = 10.dp,
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "popover_aspect_${ratio.name.lowercase()}",
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(50.dp)
                                    ) {
                                        Text(
                                            text = ratio.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                            if (onToggleOptimizeForFasterEditing != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                StudioSelectableChip(
                                    label = if (optimizeForFasterEditing) "Proxy Editing (Fast Scrub): ON" else "Proxy Editing (Fast Scrub): OFF",
                                    selected = optimizeForFasterEditing,
                                    onClick = { onToggleOptimizeForFasterEditing(!optimizeForFasterEditing) },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "studio_proxy_scrub_toggle"
                                )
                            }
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .defaultMinSize(minHeight = 36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.onBackground)
                    .clickable(onClick = onOpenExportDrawer)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("studio_export_button")
            ) {
                Text(
                    text = stringResource(R.string.studio_export),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.background,
                    maxLines = 1
                )
                Icon(
                    imageVector = AppIcons.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.background,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }

    StudioNotificationBanner(
        visible = notification != null,
        message = notification?.message.orEmpty(),
        type = notification?.type ?: StudioNotificationType.INFO,
        onDismiss = onDismissNotification
    )

    if (missingAssetIds.isNotEmpty()) {
        val missingAssets = project.assets.filter { it.id in missingAssetIds }
        StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = AppIcons.Warning,
                    contentDescription = null,
                    tint = KimoDesign.colors.warning,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "${missingAssets.size} file(s) need relinking",
                    style = MaterialTheme.typography.labelLarge,
                    color = KimoDesign.colors.warning,
                    modifier = Modifier.weight(1f)
                )
                missingAssets.firstOrNull()?.let { asset ->
                    StudioBorderlessButton(
                        text = stringResource(R.string.studio_relink),
                        onClick = { onRelinkAssetClick(asset.id) },
                        testTag = "relink_asset_${asset.id}"
                    )
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
internal fun StudioMainWorkspacePane(
    modifier: Modifier,
    project: EditorProject,
    player: ExoPlayer?,
    hardwarePlayerActive: Boolean,
    playheadUs: Long,
    timelineSnapshot: TimelinePlaybackSnapshot,
    selectedTrack: EditorTrack?,
    selectedTrackId: String?,
    selectedClipId: String?,
    selectedClip: EditorClip?,
    selectedTrackType: TrackType?,
    activeSubtitleCue: SubtitleCue?,
    subtitleDisplayMode: SubtitleDisplayMode,
    thumbnailsByAssetId: Map<String, List<String>>,
    waveformsByKey: Map<String, List<Float>>,
    showTimelineWaveforms: Boolean,
    coverPreviewModel: Any?,
    timelineZoom: Float,
    timelineHeightFraction: Float,
    isPlaying: Boolean,
    isScrubbing: Boolean = false,
    canUndo: Boolean,
    canRedo: Boolean,
    isFullscreenPreview: Boolean,
    showMoreMenu: Boolean,
    showSafeZoneOverlay: Boolean,
    snapEnabled: Boolean,
    rippleEnabled: Boolean,
    colorCompareBefore: Boolean,
    activeTool: StudioToolOption?,
    doodleDraftStrokes: List<DoodleStrokeSpec>,
    doodleActivePoints: List<DoodlePoint>,
    doodleColorHex: Long,
    doodleStrokeWidthNorm: Float,
    doodleBrushStyle: DoodleBrushStyle,
    doodleOpacity: Float,
    doodleAnimation: DoodleAnimationType,
    doodleAnimationSpeed: Float,
    doodleLoopAnimation: Boolean,
    doodleReplayEpoch: Int,
    splitPulseNonce: Int,
    lastSplitCutUs: Long,
    isTimelineClipDragging: Boolean,
    isCanvasAssetDragging: Boolean,
    isDistractionFreeDrag: Boolean,
    hapticsEnabled: Boolean,
    onTimelineHeightFractionChange: (Float) -> Unit,
    onCommitTimelineHeightFraction: (Float) -> Unit,
    onPausePlayback: () -> Unit,
    onPauseForScrub: () -> Unit,
    onSeekToUs: (Long, Boolean) -> Unit,
    onScrubStart: () -> Unit = onPauseForScrub,
    onScrubToUs: (Long) -> Unit = { targetUs -> onSeekToUs(targetUs, true) },
    onScrubEnd: (Long) -> Unit = { finalUs -> onSeekToUs(finalUs, true) },
    onTogglePlayPause: () -> Unit,
    onTimelineZoomChange: (Float) -> Unit,
    onSelectClip: (String?, String?) -> Unit,
    onBeginTransformEdit: () -> Unit,
    onUpdateSelectedTransform: (TransformSpec, Boolean) -> Unit,
    onResetSelectedTransform: () -> Unit,
    onDeleteClipById: (String, String) -> Unit,
    onDuplicateSelectedClip: () -> Unit,
    onToggleTrackLock: (String) -> Unit,
    onToggleTrackVisibility: (String) -> Unit,
    onToggleTrackMute: (String) -> Unit,
    onShiftClipLayerOrder: (Boolean) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onSetShowMoreMenu: (Boolean) -> Unit,
    onToggleSafeZoneOverlay: () -> Unit,
    onActiveToolChange: (StudioToolOption?) -> Unit,
    onDoodleDragStart: (Float, Float) -> Unit,
    onDoodleDragMove: (Float, Float) -> Unit,
    onDoodleDragEnd: () -> Unit,
    onCanvasAssetDragActiveChanged: (Boolean) -> Unit,
    onTimelineClipDragActiveChanged: (Boolean) -> Unit,
    onMoveClipAcrossTracks: (String, String, String, Long, Boolean, Long) -> Boolean,
    onMoveClipAcrossTracksPreSnapped: ((String, String, String, Long, Boolean, Long) -> Boolean)? = null,
    onReorderClipInTrack: (String, Int, Int) -> Unit,
    onTrimClipStart: (String, String, Long, Long) -> Unit,
    onTrimClipStartPreSnapped: ((String, String, Long, Long) -> Unit)? = null,
    onTrimClipEnd: (String, String, Long, Long) -> Unit,
    onTrimClipEndPreSnapped: ((String, String, Long, Long) -> Unit)? = null,
    onAddKeyframeAtPlayhead: (Long, KeyframeProperty, Float, EasingSpec) -> Unit,
    onRemoveKeyframesNearPlayhead: (Long) -> Unit,
    onToggleKeyframeAtPlayhead: (Long) -> Unit,
    onToggleSnap: (Boolean) -> Unit,
    onToggleRipple: (Boolean) -> Unit,
    onOpenBulkUploadInline: (String?) -> Unit,
    onOpenBulkUploadStack: (Long) -> Unit,
    onOpenAiAnalyzeDrawer: () -> Unit,
    onOpenCopilotDrawer: () -> Unit = {},
    onOpenSubtitlesDrawer: () -> Unit,
    onOpenFillerRemovalDrawer: () -> Unit,
    onOpenSoundLibraryDrawer: (String?) -> Unit,
    onOpenBrandKitDrawer: () -> Unit,
    onOpenThumbnailStudio: (Long) -> Unit,
    onOpenEditHistoryDialog: () -> Unit,
    onOpenCoverOptionsSheet: () -> Unit,
    onOpenTransitionsDrawer: (String, String) -> Unit,
    onOpenMediaLibraryDrawer: () -> Unit,
    onOpenAudioDrawer: (AudioStudioTab) -> Unit,
    onRequestDeleteClipConfirm: () -> Unit,
    onOpenAddTextDialog: () -> Unit,
    isMaskEditMode: Boolean = false,
    isChromaEyedropperActive: Boolean = false,
    onUpdateVideoMask: ((com.kimo.core.model.VideoMaskSpec, Boolean) -> Unit)? = null,
    onToggleMaskKeyframe: (() -> Unit)? = null,
    onSampleChromaColor: ((Long, Boolean) -> Unit)? = null,
    onDismissChromaEyedropper: (() -> Unit)? = null,
    isAudioEnvelopeEditMode: Boolean = false,
    reversingProgressByClipId: Map<String, Float> = emptyMap(),
    onToggleAudioEnvelopeEditMode: ((Boolean) -> Unit)? = null,
    onAddMarkerAtUs: ((Long) -> Unit)? = null,
    onUpdateMarker: ((String, String, Long, com.kimo.core.model.TimelineMarkerType) -> Unit)? = null,
    onDeleteMarker: ((String) -> Unit)? = null,
    onUpsertVolumeEnvelopePoint: ((String, String, String?, Long, Float, Boolean) -> Unit)? = null,
    onDeleteVolumeEnvelopePoint: ((String, String, String) -> Unit)? = null,
    showFloatingScopes: Boolean = false,
    floatingScopeMode: com.kimo.core.color.FloatingScopeMode = com.kimo.core.color.FloatingScopeMode.WAVEFORM,
    onCycleFloatingScopeMode: ((com.kimo.core.color.FloatingScopeMode) -> Unit)? = null,
    onDismissFloatingScopes: (() -> Unit)? = null,
    isHslCanvasTouchActive: Boolean = false,
    selectedHslBand: com.kimo.core.model.HslColorBand = com.kimo.core.model.HslColorBand.RED,
    onSelectHslBand: ((com.kimo.core.model.HslColorBand) -> Unit)? = null,
    onUpdateHslBandFromCanvas: ((com.kimo.core.model.HslColorBand, com.kimo.core.model.HslBandAdjustment, Boolean) -> Unit)? = null,
    onDismissHslCanvasTouch: (() -> Unit)? = null,
    isMotionTrackMode: Boolean = false,
    trackingReticleDraft: TrackingReticleDraft = TrackingReticleDraft(),
    trackingProgress: Float? = null,
    onTrackingReticleChange: ((TrackingReticleDraft) -> Unit)? = null,
    onStartMotionTrack: ((TrackingReticleDraft) -> Unit)? = null,
    onDismissMotionTrack: (() -> Unit)? = null,
    isPrivacyBlurEditMode: Boolean = false,
    selectedPrivacyBlurRegionId: String? = null,
    onSelectPrivacyBlurRegion: ((String) -> Unit)? = null,
    onUpdatePrivacyBlurRegion: ((com.kimo.core.model.PrivacyBlurRegion, Boolean) -> Unit)? = null,
    onTrackPrivacyBlurRegion: ((com.kimo.core.model.PrivacyBlurRegion) -> Unit)? = null,
    onDismissPrivacyBlurEdit: (() -> Unit)? = null,
    autoReframeProgress: Float? = null,
    onQuickAutoReframe: (() -> Unit)? = null,
    trimMode: com.kimo.core.model.TimelineTrimMode = com.kimo.core.model.TimelineTrimMode.NORMAL,
    onTrimModeChange: ((com.kimo.core.model.TimelineTrimMode) -> Unit)? = null,
    isCompoundMultiSelectMode: Boolean = false,
    multiSelectedClipIds: Set<String> = emptySet(),
    onToggleCompoundMultiSelectMode: ((Boolean) -> Unit)? = null,
    onToggleMultiSelectClipId: ((String) -> Unit)? = null,
    onCreateCompoundFromMultiSelect: (() -> Unit)? = null,
    onEnterCompoundClip: ((String, String) -> Unit)? = null,
    onUngroupCompoundClip: ((String, String) -> Unit)? = null,
    compoundBreadcrumbLabels: List<Pair<String, String>> = emptyList(),
    onJumpToCompoundBreadcrumb: ((Int) -> Unit)? = null,
    onExitCompoundScope: (() -> Unit)? = null,
    onUngroupActiveCompoundScope: (() -> Unit)? = null,
    slipPreview: com.kimo.core.timeline.TimelineEngine.SlipPreviewState? = null,
    slidePreview: com.kimo.core.timeline.TimelineEngine.SlidePreviewState? = null,
    onSlipDragPreview: ((String, String, Long) -> Unit)? = null,
    onSlipDragCommit: ((String, String, Long) -> Unit)? = null,
    onSlipDragCancel: (() -> Unit)? = null,
    onSlideDragPreview: ((String, String, Long) -> Unit)? = null,
    onSlideDragCommit: ((String, String, Long) -> Unit)? = null,
    onSlideDragCancel: (() -> Unit)? = null,
    onResetChromaKey: (() -> Unit)? = null,
    onResetMotionTrack: (() -> Unit)? = null,
    onResetPrivacyBlur: (() -> Unit)? = null,
    onResetDoodleDraw: (() -> Unit)? = null,
    onDismissDoodleDraw: (() -> Unit)? = null,
    onResetAudioEnvelope: (() -> Unit)? = null,
    onResetCompoundMultiSelect: (() -> Unit)? = null,
    aiOverlayState: CanvasAiOverlayState = CanvasAiOverlayState(),
    onCancelAiOverlay: () -> Unit = {},
    onUpdateProjectDepthTypography: ((com.kimo.core.model.DepthTypographySpec) -> Unit)? = null,
    onDisableProjectDepthTypographyItems: ((Set<String>) -> Unit)? = null,
    onAddProjectDepthTypography: ((com.kimo.core.model.DepthTypographySpec) -> String?)? = null,
    onRemoveProjectDepthTypography: ((String) -> Unit)? = null,
    selectedDepthTextId: String? = null,
    onSelectDepthText: ((String?) -> Unit)? = null,
    onReorderTrackLayer: ((String, Boolean) -> Unit)? = null,
    selectedVisualElementId: String? = null,
    onSelectVisualElement: ((String?) -> Unit)? = null,
    onUpdateProjectVisualElements: ((List<com.kimo.core.visualelements.VisualElement>, String) -> Unit)? = null,
    onUpdateSubtitleStyle: ((com.kimo.core.model.SubtitleStyleSpec) -> Unit)? = null,
    beatSnapEnabled: Boolean = true,
    onToggleBeatSnap: ((Boolean) -> Unit)? = null,
    onToggleBeatMarkerAtPlayhead: ((Long) -> Unit)? = null,
    onMoveBeatMarker: ((String, String, Int, Long) -> Unit)? = null,
    simpleStudioMode: Boolean = false,
    isScreenDemoFocusPickMode: Boolean = false,
    onScreenDemoCanvasTap: ((Float, Float) -> Unit)? = null,
    isManualCutoutBrushMode: Boolean = false,
    cutoutBrushIsAdd: Boolean = true,
    cutoutBrushRadiusNorm: Float = 0.065f,
    onCommitManualCutoutStroke: ((com.kimo.core.model.CutoutBrushStroke) -> Unit)? = null,
    onCutoutBrushIsAddChange: ((Boolean) -> Unit)? = null
) {
    val isTimelineHidden = timelineHeightFraction <= 0.01f
    val timelineWeight = timelineHeightFraction.coerceIn(0.14f, TIMELINE_MAX_FRACTION)
    val previewWeight = (1f - timelineWeight).coerceIn(1f - TIMELINE_MAX_FRACTION, 0.86f)
    var isStoryboardMode by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var isLockedFramePrecision by remember { mutableStateOf(false) }
    var showTimelineModesPopover by remember { mutableStateOf(false) }
    val selectedTrack = remember(project.tracks, selectedTrackId) {
        project.tracks.firstOrNull { it.id == selectedTrackId }
    }
    val projectBeatCount = remember(project.tracks) {
        collectProjectBeatMarkers(project).size
    }
    val hasActiveTimelineMode = trimMode != TimelineTrimMode.NORMAL ||
        isLockedFramePrecision ||
        isAudioEnvelopeEditMode ||
        rippleEnabled ||
        !snapEnabled ||
        isStoryboardMode ||
        isCompoundMultiSelectMode

    val playheadUsState = rememberUpdatedState(playheadUs)
    val stablePlayheadUsProvider: () -> Long = remember(playheadUsState) {
        { playheadUsState.value }
    }

    BoxWithConstraints(modifier = modifier) {
        val isWideWorkspace = maxWidth >= 760.dp
        val workspaceHeightPx = with(LocalDensity.current) { maxHeight.toPx() }.coerceAtLeast(360f)

        @Composable
        fun CanvasBlock(canvasModifier: Modifier) {
            StudioInteractiveCanvas(
                project = project,
                player = player,
                hasPlayableComposition = hardwarePlayerActive,
                playheadUs = playheadUs,
                activeAsset = timelineSnapshot.activeAsset,
                selectedTrackId = selectedTrackId,
                selectedClipId = selectedClipId,
                activeSubtitleCue = activeSubtitleCue,
                subtitleDisplayMode = subtitleDisplayMode,
                thumbnailsByAssetId = thumbnailsByAssetId,
                hapticsEnabled = hapticsEnabled,
                onSelectClip = onSelectClip,
                onBeginTransformEdit = onBeginTransformEdit,
                onUpdateTransform = onUpdateSelectedTransform,
                onResetTransform = onResetSelectedTransform,
                onDeleteAsset = { trackId, clipId ->
                    onActiveToolChange(null)
                    onDeleteClipById(trackId, clipId)
                },
                isFullscreen = isFullscreenPreview,
                onFloatingKeyframe = { onToggleKeyframeAtPlayhead(playheadUs) },
                onFloatingReplace = {
                    onPausePlayback()
                    onOpenMediaLibraryDrawer()
                },
                onFloatingDuplicate = onDuplicateSelectedClip,
                onFloatingToggleLock = onToggleTrackLock,
                onFloatingMore = { onActiveToolChange(StudioToolOption.TRANSFORM) },
                onFloatingEditText = {
                    if (selectedTrackType == TrackType.SUBTITLE) {
                        onActiveToolChange(null)
                        onPausePlayback()
                        onOpenSubtitlesDrawer()
                    } else {
                        onActiveToolChange(StudioToolOption.EDIT_TEXT)
                    }
                },
                onFloatingStyleText = {
                    onActiveToolChange(
                        if (selectedTrackType == TrackType.SUBTITLE) StudioToolOption.SUBTITLES else StudioToolOption.LOOKS
                    )
                },
                onFloatingAnimateLayer = { onActiveToolChange(StudioToolOption.MOTION) },
                onFloatingPositionLayer = { onActiveToolChange(StudioToolOption.TRANSFORM) },
                colorCompareBefore = colorCompareBefore,
                isPlaying = isPlaying,
                isScrubbing = isScrubbing,
                isDoodleDrawMode = activeTool == StudioToolOption.DOODLES,
                draftDoodleSpec = if (activeTool == StudioToolOption.DOODLES && doodleDraftStrokes.isNotEmpty()) {
                    DoodleLayerSpec(
                        strokes = doodleDraftStrokes,
                        animation = doodleAnimation,
                        animationSpeed = doodleAnimationSpeed,
                        loopAnimation = doodleLoopAnimation
                    )
                } else null,
                activeDraftStroke = if (activeTool == StudioToolOption.DOODLES && doodleActivePoints.size >= 2) {
                    DoodleStrokeSpec(
                        id = "draft_live",
                        points = doodleActivePoints,
                        colorHex = doodleColorHex,
                        strokeWidthNorm = doodleStrokeWidthNorm,
                        brushStyle = doodleBrushStyle,
                        opacity = doodleOpacity
                    )
                } else null,
                onDoodleDragStart = onDoodleDragStart,
                onDoodleDragMove = onDoodleDragMove,
                onDoodleDragEnd = onDoodleDragEnd,
                doodleReplayEpoch = doodleReplayEpoch,
                showSafeZoneOverlay = showSafeZoneOverlay,
                onAssetDragActiveChanged = onCanvasAssetDragActiveChanged,
                isMaskEditMode = isMaskEditMode,
                isChromaEyedropperActive = isChromaEyedropperActive,
                onUpdateVideoMask = onUpdateVideoMask,
                onToggleMaskKeyframe = onToggleMaskKeyframe,
                onSampleChromaColor = onSampleChromaColor,
                onDismissChromaEyedropper = onDismissChromaEyedropper,
                showFloatingScopes = showFloatingScopes,
                floatingScopeMode = floatingScopeMode,
                onCycleFloatingScopeMode = onCycleFloatingScopeMode,
                onDismissFloatingScopes = onDismissFloatingScopes,
                isHslCanvasTouchActive = isHslCanvasTouchActive,
                selectedHslBand = selectedHslBand,
                onSelectHslBand = onSelectHslBand,
                onUpdateHslBandFromCanvas = onUpdateHslBandFromCanvas,
                onDismissHslCanvasTouch = onDismissHslCanvasTouch,
                isMotionTrackMode = isMotionTrackMode,
                trackingReticleDraft = trackingReticleDraft,
                trackingProgress = trackingProgress,
                onTrackingReticleChange = onTrackingReticleChange,
                onStartMotionTrack = onStartMotionTrack,
                onDismissMotionTrack = onDismissMotionTrack,
                isPrivacyBlurEditMode = isPrivacyBlurEditMode,
                selectedPrivacyBlurRegionId = selectedPrivacyBlurRegionId,
                onSelectPrivacyBlurRegion = onSelectPrivacyBlurRegion,
                onUpdatePrivacyBlurRegion = onUpdatePrivacyBlurRegion,
                onTrackPrivacyBlurRegion = onTrackPrivacyBlurRegion,
                onDismissPrivacyBlurEdit = onDismissPrivacyBlurEdit,
                autoReframeProgress = autoReframeProgress,
                onQuickAutoReframe = onQuickAutoReframe,
                slipPreview = slipPreview,
                slidePreview = slidePreview,
                isAudioEnvelopeEditMode = isAudioEnvelopeEditMode,
                isCompoundMultiSelectMode = isCompoundMultiSelectMode,
                multiSelectedCount = multiSelectedClipIds.size,
                onResetChromaKey = onResetChromaKey,
                onResetMotionTrack = onResetMotionTrack,
                onResetPrivacyBlur = onResetPrivacyBlur,
                onDismissMaskEdit = { onActiveToolChange(null) },
                onResetDoodleDraw = onResetDoodleDraw,
                onDismissDoodleDraw = onDismissDoodleDraw ?: { onActiveToolChange(null) },
                onResetAudioEnvelope = onResetAudioEnvelope,
                onDismissAudioEnvelope = { onToggleAudioEnvelopeEditMode?.invoke(false) },
                onResetCompoundMultiSelect = onResetCompoundMultiSelect,
                onDismissCompoundMultiSelect = { onToggleCompoundMultiSelectMode?.invoke(false) },
                aiOverlayState = aiOverlayState,
                onCancelAiOverlay = onCancelAiOverlay,
                isDepthTitleEditMode = activeTool == StudioToolOption.DEPTH_TEXT &&
                    project.effectiveDepthTypographyItems().any { it.enabled },
                selectedDepthTextId = selectedDepthTextId,
                onSelectDepthText = onSelectDepthText,
                onRemoveDepthTypography = onRemoveProjectDepthTypography,
                onUpdateDepthTypography = onUpdateProjectDepthTypography,
                isVisualPropsEditMode = activeTool == StudioToolOption.PROPS,
                selectedVisualElementId = selectedVisualElementId,
                onSelectVisualElement = onSelectVisualElement,
                onUpdateVisualElements = onUpdateProjectVisualElements,
                onUpdateSubtitleStyle = onUpdateSubtitleStyle,
                isScreenDemoFocusPickMode = isScreenDemoFocusPickMode && activeTool == StudioToolOption.SCREEN_DEMO,
                onScreenDemoCanvasTap = onScreenDemoCanvasTap,
                isManualCutoutBrushMode = isManualCutoutBrushMode,
                cutoutBrushIsAdd = cutoutBrushIsAdd,
                cutoutBrushRadiusNorm = cutoutBrushRadiusNorm,
                onCommitManualCutoutStroke = onCommitManualCutoutStroke,
                onCutoutBrushIsAddChange = onCutoutBrushIsAddChange,
                onToggleFullscreen = onToggleFullscreen,
                modifier = canvasModifier
            )
        }

        @Composable
        fun TransportBlock() {
            val transportKfState = selectedClip?.let { clip ->
                MotionCurveEvaluator.evaluateKeyframeButtonState(clip = clip, playheadUs = playheadUs)
            } ?: KeyframeButtonState.NO_KEYFRAME
            val transportKfCount = selectedClip?.let { clip ->
                MotionCurveEvaluator.distinctKeyframeTimesUs(clip).size
            } ?: 0
            StudioTransportBar(
                isPlaying = isPlaying,
                canUndo = canUndo,
                canRedo = canRedo,
                isFullscreenPreview = isFullscreenPreview,
                showMoreMenu = showMoreMenu,
                hapticsEnabled = hapticsEnabled,
                playheadUs = playheadUs,
                totalDurationUs = timelineSnapshot.totalDurationUs,
                onUndo = onUndo,
                onRedo = onRedo,
                onPrevClip = {
                    val clips = timelineSnapshot.orderedVisualClips
                    val prevIdx = (timelineSnapshot.activeClipIndex - 1).coerceAtLeast(0)
                    onSeekToUs(clips.getOrNull(prevIdx)?.timelineStartUs ?: 0L, true)
                },
                onTogglePlayPause = onTogglePlayPause,
                onNextClip = {
                    val clips = timelineSnapshot.orderedVisualClips
                    val nextIdx = (timelineSnapshot.activeClipIndex + 1).coerceAtMost(clips.lastIndex.coerceAtLeast(0))
                    onSeekToUs(clips.getOrNull(nextIdx)?.timelineStartUs ?: 0L, true)
                },
                onToggleFullscreen = onToggleFullscreen,
                onSetShowMoreMenu = onSetShowMoreMenu,
                onAddMediaInline = { onOpenBulkUploadInline(selectedTrackId) },
                onStackMediaLayer = { onOpenBulkUploadStack(playheadUs) },
                onOpenAiAnalyze = {
                    onPauseForScrub()
                    onOpenAiAnalyzeDrawer()
                },
                onOpenCopilot = {
                    onPauseForScrub()
                    onOpenCopilotDrawer()
                },
                onOpenSubtitles = {
                    onPauseForScrub()
                    onOpenSubtitlesDrawer()
                },
                onOpenFillerRemoval = {
                    onPauseForScrub()
                    onOpenFillerRemovalDrawer()
                },
                onOpenSoundLibrary = {
                    onPauseForScrub()
                    onOpenSoundLibraryDrawer(null)
                },
                onOpenBrandKit = onOpenBrandKitDrawer,
                onOpenThumbnailStudio = {
                    onPauseForScrub()
                    onOpenThumbnailStudio(playheadUs)
                },
                onOpenEditHistory = {
                    onPauseForScrub()
                    onOpenEditHistoryDialog()
                },
                showSafeZoneOverlay = showSafeZoneOverlay,
                onToggleSafeZoneOverlay = onToggleSafeZoneOverlay,
                showKeyframeButton = selectedClip != null,
                keyframeButtonState = transportKfState,
                keyframeCount = transportKfCount,
                onToggleKeyframe = {
                    onPauseForScrub()
                    if (transportKfState == KeyframeButtonState.KEYFRAME_AT_CURRENT_TIME) {
                        onRemoveKeyframesNearPlayhead(playheadUs)
                    } else {
                        onToggleKeyframeAtPlayhead(playheadUs)
                    }
                },
                onOpenKeyframeCurves = {
                    onPauseForScrub()
                    onActiveToolChange(StudioToolOption.MOTION)
                },
                workspaceHeightPx = workspaceHeightPx,
                timelineHeightFraction = timelineHeightFraction,
                onTimelineHeightFractionChange = onTimelineHeightFractionChange,
                onCommitTimelineHeightFraction = onCommitTimelineHeightFraction,
                onSeekToUs = { targetUs ->
                    onPauseForScrub()
                    onSeekToUs(targetUs, true)
                },
                leadingExtraAction = {
                    Box {
                        Box {
                            StudioIconButton(
                                icon = EditorIcons.Tune,
                                contentDescription = "Timeline modes, storyboard & beat snap",
                                onClick = { showTimelineModesPopover = !showTimelineModesPopover },
                                containerColor = if (showTimelineModesPopover || hasActiveTimelineMode) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                } else {
                                    Color.Transparent
                                },
                                tint = if (showTimelineModesPopover || hasActiveTimelineMode) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f)
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "studio_timeline_modes_button"
                            )
                            if (hasActiveTimelineMode) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 8.dp, end = 8.dp)
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                        StudioTimelineModesPopover(
                            expanded = showTimelineModesPopover,
                            onDismiss = { showTimelineModesPopover = false },
                            selectedClip = selectedClip,
                            selectedTrackId = selectedTrackId,
                            isSelectedTrackLocked = selectedTrack?.locked == true,
                            markerCount = project.markers.size,
                            trimMode = trimMode,
                            isFramePrecisionExpanded = isLockedFramePrecision,
                            snapEnabled = snapEnabled,
                            rippleEnabled = rippleEnabled,
                            isAudioEnvelopeEditMode = isAudioEnvelopeEditMode,
                            isCompoundMultiSelectMode = isCompoundMultiSelectMode,
                            hapticsEnabled = hapticsEnabled,
                            onTrimModeChange = onTrimModeChange,
                            onToggleLockedFramePrecision = { isLockedFramePrecision = !isLockedFramePrecision },
                            onToggleSnap = onToggleSnap,
                            onToggleRipple = onToggleRipple,
                            onToggleAudioEnvelopeEditMode = onToggleAudioEnvelopeEditMode,
                            onAddMarkerAtPlayhead = onAddMarkerAtUs?.let { addFn -> { addFn(playheadUs) } },
                            onToggleCompoundMultiSelectMode = onToggleCompoundMultiSelectMode,
                            onDuplicateSelectedClip = onDuplicateSelectedClip,
                            onReplaceSelectedClip = {
                                val clip = selectedClip ?: return@StudioTimelineModesPopover
                                val trackType = selectedTrackType ?: return@StudioTimelineModesPopover
                                onPausePlayback()
                                if (trackType.isAudioTrack) {
                                    onOpenSoundLibraryDrawer(clip.id)
                                } else {
                                    onOpenMediaLibraryDrawer()
                                }
                            },
                            onShiftClipLayerOrder = onShiftClipLayerOrder,
                            onToggleSelectedTrackLock = selectedTrackId?.let { tid -> { onToggleTrackLock(tid) } },
                            onDeleteSelectedClip = {
                                val clip = selectedClip ?: return@StudioTimelineModesPopover
                                val trackType = selectedTrackType ?: return@StudioTimelineModesPopover
                                if (trackType.isAudioTrack) {
                                    onRequestDeleteClipConfirm()
                                } else {
                                    selectedTrackId?.let { tid ->
                                        onActiveToolChange(null)
                                        onDeleteClipById(tid, clip.id)
                                    }
                                }
                            },
                            isStoryboardMode = isStoryboardMode,
                            onToggleStoryboardMode = { isStoryboardMode = !isStoryboardMode },
                            beatSnapEnabled = beatSnapEnabled,
                            beatMarkerCount = projectBeatCount,
                            onToggleBeatSnap = onToggleBeatSnap,
                            onToggleBeatMarkerAtPlayhead = onToggleBeatMarkerAtPlayhead?.let { fn ->
                                { fn(playheadUs) }
                            }
                        )
                    }
                }
            )
        }

        @Composable
        fun TimelineBlock(timelineModifier: Modifier) {
            val timelineCoreState = remember(
                project,
                timelineSnapshot.totalDurationUs,
                selectedTrackId,
                selectedClipId,
                timelineZoom,
                thumbnailsByAssetId,
                hapticsEnabled,
                isPlaying,
                showTimelineWaveforms,
                waveformsByKey,
                coverPreviewModel,
                splitPulseNonce,
                lastSplitCutUs,
                stablePlayheadUsProvider,
                snapEnabled,
                rippleEnabled,
                isAudioEnvelopeEditMode,
                reversingProgressByClipId,
                trimMode,
                isCompoundMultiSelectMode,
                multiSelectedClipIds,
                compoundBreadcrumbLabels,
                beatSnapEnabled,
                simpleStudioMode,
                isStoryboardMode,
                isLockedFramePrecision,
                activeTool,
                selectedDepthTextId,
                selectedVisualElementId
            ) {
                StudioTimelineCoreState(
                    project = project,
                    playheadUs = 0L,
                    totalDurationUs = timelineSnapshot.totalDurationUs,
                    selectedTrackId = selectedTrackId,
                    selectedClipId = selectedClipId,
                    timelineZoom = timelineZoom,
                    thumbnailsByAssetId = thumbnailsByAssetId,
                    hapticsEnabled = hapticsEnabled,
                    isPlaying = isPlaying,
                    waveformsByKey = if (showTimelineWaveforms) waveformsByKey else emptyMap(),
                    coverPreviewModel = coverPreviewModel,
                    splitPulseNonce = splitPulseNonce,
                    splitCutUs = lastSplitCutUs,
                    playheadUsProvider = stablePlayheadUsProvider,
                    snapEnabled = snapEnabled,
                    rippleEnabled = rippleEnabled,
                    isAudioEnvelopeEditMode = isAudioEnvelopeEditMode,
                    reversingProgressByClipId = reversingProgressByClipId,
                    trimMode = trimMode,
                    isCompoundMultiSelectMode = isCompoundMultiSelectMode,
                    selectedMultiClipIds = multiSelectedClipIds,
                    compoundBreadcrumbLabels = compoundBreadcrumbLabels,
                    beatSnapEnabled = beatSnapEnabled,
                    simpleStudioMode = simpleStudioMode,
                    isStoryboardMode = isStoryboardMode,
                    externalLockedFramePrecision = isLockedFramePrecision,
                    showInlineModesButton = false,
                    isDepthTextSelected = activeTool == StudioToolOption.DEPTH_TEXT &&
                        project.effectiveDepthTypographyItems().any { it.enabled },
                    selectedDepthTextId = selectedDepthTextId,
                    selectedVisualElementId = selectedVisualElementId
                )
            }
            val clipCallbacks = remember(
                selectedClip,
                selectedTrackId,
                selectedTrackType,
                stablePlayheadUsProvider,
                onSelectClip,
                onSeekToUs,
                onMoveClipAcrossTracks,
                onMoveClipAcrossTracksPreSnapped,
                onReorderClipInTrack,
                onPauseForScrub,
                onTrimClipStart,
                onTrimClipStartPreSnapped,
                onTrimClipEnd,
                onTrimClipEndPreSnapped,
                onAddKeyframeAtPlayhead,
                onRemoveKeyframesNearPlayhead,
                onToggleKeyframeAtPlayhead,
                onPausePlayback,
                onActiveToolChange,
                onOpenTransitionsDrawer,
                onDuplicateSelectedClip,
                onOpenSoundLibraryDrawer,
                onOpenMediaLibraryDrawer,
                onShiftClipLayerOrder,
                onRequestDeleteClipConfirm,
                onDeleteClipById,
                onSlipDragPreview,
                onSlipDragCommit,
                onSlipDragCancel,
                onSlideDragPreview,
                onSlideDragCommit,
                onSlideDragCancel,
                onUpsertVolumeEnvelopePoint,
                onDeleteVolumeEnvelopePoint,
                onToggleCompoundMultiSelectMode,
                onToggleMultiSelectClipId,
                onCreateCompoundFromMultiSelect,
                onEnterCompoundClip,
                onUngroupCompoundClip,
                onJumpToCompoundBreadcrumb,
                onExitCompoundScope,
                onUngroupActiveCompoundScope
            ) {
                StudioTimelineClipCallbacks(
                    onSelectClip = { trackId, clipId, seekTargetUs ->
                        onSelectClip(trackId, clipId)
                        if (seekTargetUs != null) {
                            onSeekToUs(seekTargetUs, true)
                        }
                    },
                    onMoveClipAcrossTracks = { srcTrackId, clipId, dstTrackId, newStartUs, createStack ->
                        val moveFn = onMoveClipAcrossTracksPreSnapped ?: onMoveClipAcrossTracks
                        moveFn(srcTrackId, clipId, dstTrackId, newStartUs, createStack, stablePlayheadUsProvider())
                    },
                    onReorderClipInTrack = onReorderClipInTrack,
                    onTrimClipStart = { trackId, clipId, deltaUs ->
                        onPauseForScrub()
                        val trimStartFn = onTrimClipStartPreSnapped ?: onTrimClipStart
                        trimStartFn(trackId, clipId, deltaUs, stablePlayheadUsProvider())
                    },
                    onTrimClipEnd = { trackId, clipId, deltaUs ->
                        onPauseForScrub()
                        val trimEndFn = onTrimClipEndPreSnapped ?: onTrimClipEnd
                        trimEndFn(trackId, clipId, deltaUs, stablePlayheadUsProvider())
                    },
                    onAddKeyframeAtPlayhead = { prop, value, easing ->
                        onAddKeyframeAtPlayhead(stablePlayheadUsProvider(), prop, value, easing)
                    },
                    onRemoveKeyframesNearPlayhead = { onRemoveKeyframesNearPlayhead(stablePlayheadUsProvider()) },
                    onToggleKeyframeAtPlayhead = { onToggleKeyframeAtPlayhead(stablePlayheadUsProvider()) },
                    onOpenTransitionForClip = { trackId, clipId ->
                        onPausePlayback()
                        onActiveToolChange(null)
                        onSelectClip(trackId, clipId)
                        onOpenTransitionsDrawer(trackId, clipId)
                    },
                    onClearSelection = { onSelectClip(null, null) },
                    selectionActionBar = null,
                    onDuplicateSelectedClip = onDuplicateSelectedClip,
                    onReplaceSelectedClip = {
                        val clip = selectedClip
                        val trackType = selectedTrackType
                        if (clip != null && trackType != null) {
                            onPausePlayback()
                            if (trackType.isAudioTrack) {
                                onOpenSoundLibraryDrawer(clip.id)
                            } else {
                                onOpenMediaLibraryDrawer()
                            }
                        }
                    },
                    onShiftClipLayerOrder = onShiftClipLayerOrder,
                    onDeleteSelectedClip = {
                        val clip = selectedClip
                        val trackType = selectedTrackType
                        if (clip != null && trackType != null) {
                            if (trackType.isAudioTrack) {
                                onRequestDeleteClipConfirm()
                            } else {
                                selectedTrackId?.let { tid ->
                                    onActiveToolChange(null)
                                    onDeleteClipById(tid, clip.id)
                                }
                            }
                        }
                    },
                    onSlipDragPreview = onSlipDragPreview,
                    onSlipDragCommit = onSlipDragCommit,
                    onSlipDragCancel = onSlipDragCancel,
                    onSlideDragPreview = onSlideDragPreview,
                    onSlideDragCommit = onSlideDragCommit,
                    onSlideDragCancel = onSlideDragCancel,
                    onUpsertVolumeEnvelopePoint = onUpsertVolumeEnvelopePoint,
                    onDeleteVolumeEnvelopePoint = onDeleteVolumeEnvelopePoint,
                    onToggleCompoundMultiSelectMode = onToggleCompoundMultiSelectMode,
                    onToggleMultiSelectClipId = onToggleMultiSelectClipId,
                    onCreateCompoundFromMultiSelect = onCreateCompoundFromMultiSelect,
                    onEnterCompoundClip = onEnterCompoundClip,
                    onUngroupCompoundClip = onUngroupCompoundClip,
                    onJumpToCompoundBreadcrumb = onJumpToCompoundBreadcrumb,
                    onExitCompoundScope = onExitCompoundScope,
                    onUngroupActiveCompound = onUngroupActiveCompoundScope
                )
            }
            val latestProject by rememberUpdatedState(project)
            val hostCallbacks = remember(
                selectedDepthTextId,
                stablePlayheadUsProvider,
                onTimelineZoomChange,
                onSeekToUs,
                onToggleTrackVisibility,
                onToggleTrackMute,
                onToggleTrackLock,
                onPauseForScrub,
                onOpenBulkUploadInline,
                onOpenBulkUploadStack,
                onOpenAddTextDialog,
                onOpenAudioDrawer,
                onPausePlayback,
                onOpenCoverOptionsSheet,
                onScrubStart,
                onScrubToUs,
                onScrubEnd,
                onTimelineClipDragActiveChanged,
                onToggleSnap,
                onToggleRipple,
                onToggleAudioEnvelopeEditMode,
                onAddMarkerAtUs,
                onUpdateMarker,
                onDeleteMarker,
                onTrimModeChange,
                onToggleBeatSnap,
                onToggleBeatMarkerAtPlayhead,
                onMoveBeatMarker,
                onSelectDepthText,
                onActiveToolChange,
                onUpdateProjectDepthTypography,
                onDisableProjectDepthTypographyItems,
                onReorderTrackLayer,
                onSelectVisualElement,
                onUpdateProjectVisualElements
            ) {
                StudioTimelineHostCallbacks(
                    onZoomChange = onTimelineZoomChange,
                    onSeekToUs = { targetUs -> onSeekToUs(targetUs, true) },
                    onToggleTrackVisibility = onToggleTrackVisibility,
                    onToggleTrackMute = onToggleTrackMute,
                    onToggleTrackLock = onToggleTrackLock,
                    onAddInlineMediaToTrack = { trackId ->
                        onPauseForScrub()
                        onOpenBulkUploadInline(trackId)
                    },
                    onStackMediaOnNewLayer = {
                        onPauseForScrub()
                        onOpenBulkUploadStack(stablePlayheadUsProvider())
                    },
                    onAddTextClick = onOpenAddTextDialog,
                    onOpenAudioDrawer = {
                        onPauseForScrub()
                        onOpenAudioDrawer(AudioStudioTab.DENOISE)
                    },
                    onOpenCoverOptions = {
                        onPausePlayback()
                        onOpenCoverOptionsSheet()
                    },
                    onPauseForScrub = onPauseForScrub,
                    onScrubStart = onScrubStart,
                    onScrubToUs = onScrubToUs,
                    onScrubEnd = onScrubEnd,
                    onClipDragActiveChanged = onTimelineClipDragActiveChanged,
                    onToggleSnap = onToggleSnap,
                    onToggleRipple = onToggleRipple,
                    onToggleAudioEnvelopeEditMode = onToggleAudioEnvelopeEditMode,
                    onAddMarkerAtUs = onAddMarkerAtUs,
                    onUpdateMarker = onUpdateMarker,
                    onDeleteMarker = onDeleteMarker,
                    onTrimModeChange = onTrimModeChange,
                    onToggleBeatSnap = onToggleBeatSnap,
                    onToggleBeatMarkerAtPlayhead = onToggleBeatMarkerAtPlayhead,
                    onMoveBeatMarker = onMoveBeatMarker,
                    onToggleStoryboardMode = { isStoryboardMode = !isStoryboardMode },
                    onToggleExternalLockedFramePrecision = { isLockedFramePrecision = !isLockedFramePrecision },
                    onSelectDepthTextLayer = {
                        onPausePlayback()
                        val currentProject = latestProject
                        val dt = currentProject.effectiveDepthTypographyItems()
                            .firstOrNull { it.id == selectedDepthTextId }
                            ?: currentProject.effectiveDepthTypographyItems().firstOrNull()
                            ?: currentProject.depthTypography
                        onSelectDepthText?.invoke(dt.id)
                        if (stablePlayheadUsProvider() !in dt.startUs..dt.endUs) {
                            onSeekToUs(dt.startUs, true)
                        }
                        onActiveToolChange(StudioToolOption.DEPTH_TEXT)
                    },
                    onSelectDepthTextItem = { dt ->
                        onPausePlayback()
                        onSelectDepthText?.invoke(dt.id)
                        if (stablePlayheadUsProvider() !in dt.startUs..dt.endUs) {
                            onSeekToUs(dt.startUs, true)
                        }
                        onActiveToolChange(StudioToolOption.DEPTH_TEXT)
                    },
                    onUpdateDepthTypography = onUpdateProjectDepthTypography,
                    onDisableDepthTypographyItems = onDisableProjectDepthTypographyItems,
                    onMoveTrackLayer = onReorderTrackLayer,
                    onSelectVisualElementLayer = { el ->
                        onPausePlayback()
                        onSelectVisualElement?.invoke(el.id)
                        val startUs = el.startTimeMs * 1_000L
                        val endUs = (el.startTimeMs + el.durationMs) * 1_000L
                        if (stablePlayheadUsProvider() !in startUs..endUs) {
                            onSeekToUs(startUs, true)
                        }
                        onActiveToolChange(StudioToolOption.PROPS)
                    },
                    onOpenPropsLayerDrawer = {
                        onPausePlayback()
                        onActiveToolChange(StudioToolOption.PROPS)
                    },
                    onUpdateVisualElements = onUpdateProjectVisualElements
                )
            }
            StudioTimelineSection(
                state = timelineCoreState,
                clipCallbacks = clipCallbacks,
                hostCallbacks = hostCallbacks,
                modifier = timelineModifier
            )
        }

        if (isWideWorkspace) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (!isTimelineClipDragging) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(if (isTimelineHidden || isCanvasAssetDragging) 1f else previewWeight),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CanvasBlock(
                            canvasModifier = Modifier
                                .weight(1.3f)
                                .fillMaxSize()
                        )
                        if (!isCanvasAssetDragging) {
                            StudioSurfaceCard(
                                modifier = Modifier
                                    .weight(0.7f)
                                    .fillMaxSize()
                            ) {
                                Text(
                                    text = selectedClip?.label?.ifBlank { "Selected Clip" } ?: "Studio Inspector",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = selectedTrackType?.let {
                                        "Track: ${StudioContextualTools.contextBadgeLabel(it)} • ${project.tracks.count { t -> t.clips.isNotEmpty() }} active layers"
                                    } ?: "${project.assets.size} media files • Tap a clip to select, hold to drag ↑↓←→.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                if (!isDistractionFreeDrag) {
                    TransportBlock()
                }
                if (!isTimelineHidden && !isCanvasAssetDragging) {
                    TimelineBlock(
                        timelineModifier = Modifier
                            .fillMaxWidth()
                            .weight(if (isTimelineClipDragging) 1f else timelineWeight)
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (!isTimelineClipDragging) {
                    CanvasBlock(
                        canvasModifier = Modifier
                            .fillMaxWidth()
                            .weight(if (isTimelineHidden || isCanvasAssetDragging) 1f else previewWeight)
                            .padding(horizontal = if (isCanvasAssetDragging) 2.dp else 10.dp)
                            .heightIn(min = 112.dp)
                    )
                }
                if (!isDistractionFreeDrag) {
                    TransportBlock()
                }
                if (!isTimelineHidden && !isCanvasAssetDragging) {
                    TimelineBlock(
                        timelineModifier = Modifier
                            .fillMaxWidth()
                            .weight(if (isTimelineClipDragging) 1f else timelineWeight)
                    )
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
internal fun BoxScope.StudioBottomDockAndOverlays(
    project: EditorProject,
    player: ExoPlayer?,
    hardwarePlayerActive: Boolean,
    playheadUs: Long,
    timelineSnapshot: TimelinePlaybackSnapshot,
    selectedClip: EditorClip?,
    effectiveVisualClip: EditorClip?,
    selectedTrackType: TrackType?,
    contextualTools: List<StudioToolOption>,
    activeTool: StudioToolOption?,
    forceGlobalTools: Boolean,
    activeGlobalHub: StudioGlobalHub?,
    isSelectedTrackLocked: Boolean,
    activeAudioSpec: AudioEnhancementSpec,
    subtitleDisplayMode: SubtitleDisplayMode,
    thumbnailsByAssetId: Map<String, List<String>>,
    activeSubtitleCue: SubtitleCue?,
    voiceoverRecordingState: VoiceoverRecordingSnapshot,
    isPlaying: Boolean,
    isLiveVoiceRecording: Boolean,
    isFullscreenPreview: Boolean,
    isDistractionFreeDrag: Boolean,
    showVoiceoverRecordBar: Boolean,
    showEditorTeleprompter: Boolean,
    monitorVideoWhileRecording: Boolean,
    hapticsEnabled: Boolean,
    onPausePlayback: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekToUs: (Long) -> Unit,
    onScrubToUs: (Long) -> Unit = onSeekToUs,
    onScrubEnd: (Long) -> Unit = onSeekToUs,
    onActiveGlobalHubChange: (StudioGlobalHub?) -> Unit,
    onToggleGlobalTools: () -> Unit,
    onSelectTool: (StudioToolOption) -> Unit,
    onOpenAddTextDialog: () -> Unit,
    onOpenBrandKitDrawer: () -> Unit,
    onReplaceSelectedClip: () -> Unit,
    onDuplicateSelectedClip: () -> Unit,
    onToggleSelectedTrackLock: () -> Unit,
    onShiftClipLayerOrder: (Boolean) -> Unit,
    onQuickSplitAtPlayhead: (() -> Unit)? = null,
    onToggleTeleprompter: () -> Unit,
    onToggleMonitorVideo: () -> Unit,
    onStartRecording: () -> Unit,
    onPauseRecording: () -> Unit,
    onResumeRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onToggleRecordPreview: () -> Unit,
    onDiscardRecording: () -> Unit,
    onSaveRecordingToTimeline: (Boolean, AudioEnhancementSpec) -> Unit,
    onOpenFullAudioMixer: () -> Unit,
    onDismissVoiceoverRecordBar: () -> Unit,
    onDismissTeleprompter: () -> Unit,
    onOpenRenderExport: () -> Unit,
    onExitFullscreen: () -> Unit,
    aiOverlayState: CanvasAiOverlayState = CanvasAiOverlayState(),
    onCancelAiOverlay: () -> Unit = {},
    simpleStudioMode: Boolean = false
) {
    if (!showVoiceoverRecordBar && !isDistractionFreeDrag) {
        val modifiedTools = remember(
            effectiveVisualClip,
            activeAudioSpec,
            project.appliedPresetId,
            project.links,
            project.subtitles,
            project.tracks,
            project.aspectRatio,
            project.activeFrame,
            project.splitCollage
        ) {
            buildSet {
                val grade = effectiveVisualClip?.colorGrade
                if (grade != null && grade.enabled && (
                        grade.exposure != 0f || grade.brightness != 0f || grade.contrast != 0f ||
                            grade.saturation != 0f || grade.temperature != 0f || grade.tint != 0f ||
                            grade.highlights != 0f || grade.shadows != 0f || grade.whites != 0f ||
                            grade.blacks != 0f || grade.vibrance != 0f || grade.sharpness > 0f ||
                            grade.vignette > 0f || grade.fade > 0f ||
                            grade.lensDistortion != 0f || grade.deflickerStrength > 0f
                        )
                ) {
                    add(StudioToolOption.COLOR)
                }
                if ((grade != null && grade.enabled && (grade.presetId != null || !grade.lutPath.isNullOrBlank())) ||
                    !project.appliedPresetId.isNullOrBlank()
                ) {
                    add(StudioToolOption.LOOKS)
                }
                if (project.depthTypography.enabled) add(StudioToolOption.DEPTH_TEXT)
                if (project.visualElements.isNotEmpty()) add(StudioToolOption.PROPS)
                if (effectiveVisualClip?.cutout?.enabled == true) add(StudioToolOption.CUTOUTS)
                if (effectiveVisualClip != null && (
                        effectiveVisualClip.blendMode != com.kimo.core.model.ClipBlendMode.NORMAL ||
                            effectiveVisualClip.videoMask.isActive ||
                            effectiveVisualClip.chromaKey.enabled
                        )
                ) {
                    add(StudioToolOption.COMPOSITE)
                }
                if (!effectiveVisualClip?.restylePresetId.isNullOrBlank()) add(StudioToolOption.RESTYLE)
                if (activeAudioSpec.noiseCleanEnabled ||
                    activeAudioSpec.muted ||
                    abs(activeAudioSpec.volume - 1.0f) > 0.02f ||
                    abs(activeAudioSpec.pan) > 0.02f ||
                    abs(activeAudioSpec.eqLowDb) > 0.1f ||
                    abs(activeAudioSpec.eqMidDb) > 0.1f ||
                    abs(activeAudioSpec.eqHighDb) > 0.1f ||
                    activeAudioSpec.reverbWetMix > 0.01f
                ) {
                    add(StudioToolOption.AUDIO)
                }
                if (effectiveVisualClip != null && effectiveVisualClip.transform != TransformSpec()) {
                    add(StudioToolOption.TRANSFORM)
                }
                if (effectiveVisualClip != null && (
                        effectiveVisualClip.keyframes.isNotEmpty() ||
                            !effectiveVisualClip.motionRecipeId.isNullOrBlank() ||
                            abs(effectiveVisualClip.speed - 1.0f) > 0.02f
                        )
                ) {
                    add(StudioToolOption.MOTION)
                }
                if (effectiveVisualClip?.motionTrackBinding != null) {
                    add(StudioToolOption.TRACKING)
                }
                if (project.links.isNotEmpty()) add(StudioToolOption.LINKS)
                if (project.subtitles.isNotEmpty()) add(StudioToolOption.SUBTITLES)
                if (project.tracks.any { t -> t.clips.any { it.doodleSpec?.strokes?.isNotEmpty() == true } }) {
                    add(StudioToolOption.DOODLES)
                }
                if (project.aspectRatio != AspectRatioPreset.PORTRAIT_9_16) add(StudioToolOption.FORMAT)
                if (project.activeFrame?.isActive == true || project.splitCollage != null) add(StudioToolOption.FRAMES)
            }
        }
        StudioSmartBottomDock(
            activeTool = activeTool,
            selectedTrackType = selectedTrackType,
            forceGlobalTools = forceGlobalTools,
            activeGlobalHub = activeGlobalHub,
            isSelectedTrackLocked = isSelectedTrackLocked,
            hapticsEnabled = hapticsEnabled,
            modifiedTools = modifiedTools,
            onActiveGlobalHubChange = onActiveGlobalHubChange,
            onToggleGlobalTools = onToggleGlobalTools,
            onSelectTool = onSelectTool,
            onOpenAddTextDialog = onOpenAddTextDialog,
            onOpenBrandKitDrawer = onOpenBrandKitDrawer,
            onReplaceSelectedClip = onReplaceSelectedClip,
            onDuplicateSelectedClip = onDuplicateSelectedClip,
            onToggleSelectedTrackLock = onToggleSelectedTrackLock,
            onShiftClipLayerOrder = onShiftClipLayerOrder,
            onQuickSplitAtPlayhead = onQuickSplitAtPlayhead,
            simpleStudioMode = simpleStudioMode,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 820.dp)
        )
    }

    StudioVoiceoverRecordBar(
        visible = showVoiceoverRecordBar,
        recordingState = voiceoverRecordingState,
        audioSpec = activeAudioSpec,
        teleprompterVisible = showEditorTeleprompter,
        monitorVideoWhileRecording = monitorVideoWhileRecording,
        hapticsEnabled = hapticsEnabled,
        onToggleTeleprompter = onToggleTeleprompter,
        onToggleMonitorVideo = onToggleMonitorVideo,
        onStartRecording = onStartRecording,
        onPauseRecording = onPauseRecording,
        onResumeRecording = onResumeRecording,
        onStopRecording = onStopRecording,
        onTogglePreview = onToggleRecordPreview,
        onDiscardRecording = onDiscardRecording,
        onSaveToTimeline = onSaveRecordingToTimeline,
        onOpenFullAudioMixer = onOpenFullAudioMixer,
        onDismiss = onDismissVoiceoverRecordBar,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .widthIn(max = 820.dp)
    )

    val editorTeleprompterSeed = remember(project.notes, project.subtitles) {
        project.notes.ifBlank {
            project.subtitles.sortedBy { it.startUs }.joinToString("\n") { it.originalText }
        }
    }
    StudioEditorTeleprompterOverlay(
        visible = showEditorTeleprompter,
        initialScript = editorTeleprompterSeed,
        isRecording = isLiveVoiceRecording,
        hapticsEnabled = hapticsEnabled,
        onDismiss = onDismissTeleprompter,
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = 64.dp)
    )

    AnimatedVisibility(
        visible = isFullscreenPreview,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.fillMaxSize()
    ) {
        StudioFullscreenPreviewOverlay(
            project = project,
            player = player,
            hasPlayableComposition = hardwarePlayerActive,
            playheadUs = playheadUs,
            totalDurationUs = timelineSnapshot.totalDurationUs.coerceAtLeast(1_000_000L),
            isPlaying = isPlaying,
            activeAsset = timelineSnapshot.activeAsset,
            activeSubtitleCue = activeSubtitleCue,
            subtitleDisplayMode = subtitleDisplayMode,
            thumbnailsByAssetId = thumbnailsByAssetId,
            hapticsEnabled = hapticsEnabled,
            onTogglePlayPause = onTogglePlayPause,
            onPrevClip = {
                val clips = timelineSnapshot.orderedVisualClips
                val prevIdx = (timelineSnapshot.activeClipIndex - 1).coerceAtLeast(0)
                onSeekToUs(clips.getOrNull(prevIdx)?.timelineStartUs ?: 0L)
            },
            onNextClip = {
                val clips = timelineSnapshot.orderedVisualClips
                val nextIdx = (timelineSnapshot.activeClipIndex + 1).coerceAtMost(clips.lastIndex.coerceAtLeast(0))
                onSeekToUs(clips.getOrNull(nextIdx)?.timelineStartUs ?: 0L)
            },
            onSeekToUs = { targetUs ->
                onPausePlayback()
                onSeekToUs(targetUs)
            },
            onScrubToUs = onScrubToUs,
            onScrubEnd = onScrubEnd,
            onOpenRenderExport = onOpenRenderExport,
            onExitFullscreen = onExitFullscreen,
            aiOverlayState = aiOverlayState,
            onCancelAiOverlay = onCancelAiOverlay
        )
    }
}

@Composable
internal fun StudioDialogsAndDrawersHost(
    project: EditorProject,
    assetMap: Map<String, MediaAsset>,
    thumbnailsByAssetId: Map<String, List<String>>,
    missingAssetIds: Set<String>,
    selectedClip: EditorClip?,
    playheadUs: Long,
    timelineSnapshot: TimelinePlaybackSnapshot,
    timelineUiState: MultiTrackTimelineUiState,
    leadPreviewModel: Any?,
    coverPreviewModel: Any?,
    activeAudioSpec: AudioEnhancementSpec,
    defaultBrandKit: BrandKitSpec,
    brandProfiles: List<BrandKitSpec> = emptyList(),
    exportState: ExportState,
    batchExportState: com.kimo.core.export.BatchExportState = com.kimo.core.export.BatchExportState.Idle,
    deviceCodecProfile: DeviceCodecProfile,
    aiAnalysisMode: AiAnalysisMode,
    aiAnalysisState: AiAnalysisUiState,
    asrMode: AsrEngineMode,
    asrLanguage: AsrLanguage,
    asrState: AsrUiState,
    translationMode: TranslationEngineMode,
    targetTranslationLanguage: TranslationLanguage,
    subtitleDisplayMode: SubtitleDisplayMode,
    translationState: TranslationUiState,
    captionConfig: CaptionGenerationConfig,
    voiceoverState: VoiceoverUiState,
    voiceoverRecordingState: VoiceoverRecordingSnapshot,
    fillerRemovalUiState: FillerRemovalUiState,
    mediaLibraryState: MediaLibraryState,
    selectedMediaState: SelectedMediaState,
    previewSelectionState: PreviewSelectionState,
    editHistoryEntries: List<EditHistoryEntry>,
    projectCheckpoints: List<ProjectCheckpoint>,
    pendingRecoveryDraft: ProjectRecoveryDraft?,
    shrutiModelInstalled: Boolean,
    selectedAsrModelName: String?,
    translationModelInstalled: Boolean,
    hapticsEnabled: Boolean,
    simpleStudioMode: Boolean = false,
    showRenameDialog: Boolean,
    renameInput: String,
    showAddTextDialog: Boolean,
    addTextInput: String,
    showCustomAspectDialog: Boolean,
    customWidthInput: String,
    customHeightInput: String,
    showDeleteClipConfirm: Boolean,
    showEditHistoryDialog: Boolean,
    showExportDrawer: Boolean,
    showBrandKitDrawer: Boolean,
    showAiAnalyzeDrawer: Boolean,
    showCopilotDrawer: Boolean = false,
    copilotState: StudioCopilotUiState = StudioCopilotUiState(),
    showCoverOptionsSheet: Boolean,
    showSubtitlesDrawer: Boolean,
    showFillerRemovalDrawer: Boolean,
    showSoundLibraryDrawer: Boolean,
    soundReplaceTargetClipId: String?,
    showMusicLibraryDrawer: Boolean,
    showTransitionsDrawer: Boolean,
    showAudioVoiceoverDrawer: Boolean,
    audioDrawerInitialTab: AudioStudioTab,
    monitorVideoWhileRecording: Boolean,
    showMediaLibraryDrawer: Boolean,
    showAssetsPickerDrawer: Boolean,
    showProjectSearchSheet: Boolean,
    onRenameInputChange: (String) -> Unit,
    onRenameConfirm: () -> Unit,
    onDismissRenameDialog: () -> Unit,
    onAddTextInputChange: (String) -> Unit,
    onAddTextConfirm: () -> Unit,
    onDismissAddTextDialog: () -> Unit,
    onCustomWidthChange: (String) -> Unit,
    onCustomHeightChange: (String) -> Unit,
    onCustomAspectConfirm: () -> Unit,
    onDismissCustomAspectDialog: () -> Unit,
    onDeleteClipConfirm: () -> Unit,
    onDismissDeleteClipConfirm: () -> Unit,
    onRestoreHistoryEntry: (Int) -> Unit,
    onSaveProjectCheckpoint: (String) -> Unit,
    onRestoreProjectCheckpoint: (String) -> Unit,
    onForkProjectCheckpoint: (String) -> Unit,
    onDeleteProjectCheckpoint: (String) -> Unit,
    onDismissEditHistoryDialog: () -> Unit,
    onRestoreRecoveryDraft: () -> Unit,
    onDiscardRecoveryDraft: () -> Unit,
    onPersistExportSettings: (ExportRenderProfile) -> Unit,
    onSaveExportCopyToUri: (String, Uri) -> Unit,
    onStartMp4Export: (ExportRenderProfile) -> Unit,
    onCancelMp4Export: () -> Unit,
    onStartBatchMp4Export: (List<AspectRatioPreset>, ExportRenderProfile) -> Unit = { _, _ -> },
    onCancelBatchMp4Export: () -> Unit = {},
    onSaveExportToGallery: (String) -> Unit,
    onBuildShareIntent: (String) -> Intent?,
    onShowStudioNotification: (String, StudioNotificationType) -> Unit,
    onDismissExportDrawer: () -> Unit,
    onImportBrandLogo: (Uri, BrandKitSpec, (BrandKitSpec) -> Unit) -> Unit,
    onSaveBrandProfile: (BrandKitSpec, Boolean) -> Unit = { _, _ -> },
    onDeleteBrandProfile: (String) -> Unit = {},
    onApplyBrandKit: (BrandKitSpec, Boolean, Boolean, Long, Boolean) -> Unit,
    onDismissBrandKitDrawer: () -> Unit,
    onSetAiAnalysisMode: (AiAnalysisMode) -> Unit,
    onRunAiAnalysis: (Boolean) -> Unit,
    onRunCanvasAiEditDirector: (String) -> Unit = {},
    onRunAutonomousAiEdit: (com.kimo.core.ai.AiAutoEditOptions) -> Unit = {},
    lastAutonomousAiReport: com.kimo.core.ai.AutonomousAiEditReport? = null,
    onUndoAutonomousAiEdit: (() -> Unit)? = null,
    onAiStyleDepthTypography: () -> Unit = {},
    onAiPolishCaptions: () -> Unit = {},
    onRunAiBeatSync: () -> Unit = {},
    onRunAiBrollPunchIn: () -> Unit = {},
    onApplyAiSmartFraming: (MediaAnalysisResult) -> Unit,
    onApplyAiSmartCut: (SmartClipSuggestion, (Long) -> Unit) -> Unit,
    onOpenVisionModelDownload: () -> Unit,
    onDismissAiAnalyzeDrawer: () -> Unit,
    onOpenCopilotDrawer: () -> Unit = {},
    onDismissCopilotDrawer: () -> Unit = {},
    onSendCopilotPrompt: (String) -> Unit = {},
    onApplyBarsolEditorialTemplate: () -> Unit = {},
    onRunCopilotSelfGradeLoop: () -> Unit = {},
    onRevertCopilotSnapshot: () -> Unit = {},
    onCaptureCoverAtPlayhead: (Long) -> Unit,
    onGenerateAiCutoutCover: (String?, Boolean) -> Unit = { _, _ -> },
    onLaunchGalleryCoverPicker: () -> Unit,
    onOpenThumbnailStudio: (Long) -> Unit,
    onSaveCoverMeta: (String, String, Long, Long) -> Unit,
    onBakeAndSaveStyledCover: (String, String, Long, Long, Boolean, Boolean, Boolean) -> Unit = { _, _, _, _, _, _, _ -> },
    onDismissCoverOptionsSheet: () -> Unit,
    onSetAsrMode: (AsrEngineMode) -> Unit,
    onSetAsrLanguage: (AsrLanguage) -> Unit,
    onGenerateSubtitles: (Boolean) -> Unit,
    onAddManualSubtitleCue: (Long, Long, String) -> Unit,
    onUpdateSubtitleCue: (String, String, Long, Long) -> Unit,
    onDeleteSubtitleCue: (String) -> Unit,
    onSetTranslationMode: (TranslationEngineMode) -> Unit,
    onSetTargetTranslationLanguage: (TranslationLanguage) -> Unit,
    onSetSubtitleDisplayMode: (SubtitleDisplayMode) -> Unit,
    onTranslateSubtitles: (Boolean) -> Unit,
    onUpdateSubtitleCueTranslation: (String, String?) -> Unit,
    onClearSubtitleTranslations: () -> Unit,
    onUpdateSubtitleStyle: (SubtitleStyleSpec) -> Unit,
    onApplySubtitlePreset: (SubtitleTemplatePreset) -> Unit,
    onAutoEmojiSubtitles: (Boolean) -> Unit = {},
    onCutVideoBySubtitleCue: (String) -> Unit = {},
    onReorderVideoBySubtitleCue: (String, Boolean) -> Unit = { _, _ -> },
    onOpenAsrModelDownload: () -> Unit,
    onOpenTranslationModelDownload: () -> Unit,
    onImportSubtitleCues: (List<SubtitleCue>) -> Unit,
    onCaptionConfigChange: (CaptionGenerationConfig) -> Unit,
    onDismissSubtitlesDrawer: () -> Unit,
    onAnalyzeFillers: (CaptionSourceTarget, FillerRemovalMode, String, Long) -> Unit,
    onToggleFillerCandidateAccepted: (String) -> Unit,
    onSetAllFillerCandidatesAccepted: (Boolean) -> Unit,
    onTogglePreserveMusicAndVoiceoverForFillers: (Boolean) -> Unit,
    onApplyAcceptedFillerCuts: () -> Unit,
    onUndoAllFillerCuts: () -> Unit,
    onDismissFillerRemovalDrawer: () -> Unit,
    onAddSoundLibraryItem: (SoundLibraryItem, Long, String?) -> Unit,
    onDismissSoundLibraryDrawer: () -> Unit,
    onDismissMusicLibraryDrawer: () -> Unit,
    onUpdateSelectedClipTransitions: (ClipTransitionSpec, ClipTransitionSpec) -> Unit,
    onApplyTransitionToAllCuts: (String, Long) -> Unit,
    onDismissTransitionsDrawer: () -> Unit,
    onMonitorVideoWhileRecordingChange: (Boolean) -> Unit,
    onUpdateAudioSpecAndPreset: (AudioEnhancementSpec) -> Unit,
    onCaptureNoiseProfile: () -> Unit,
    onResetAudioDenoise: () -> Unit,
    onOpenAiModels: () -> Unit,
    onToggleAbCompareBypass: (Boolean) -> Unit,
    onToggleTrackMute: (String) -> Unit,
    onUpdateTrackVolume: (String, Float) -> Unit,
    onStartVoiceoverRecord: () -> Unit,
    onPauseVoiceoverRecord: () -> Unit,
    onResumeVoiceoverRecord: () -> Unit,
    onStopVoiceoverRecord: () -> Unit,
    onToggleVoiceoverRecordPreview: () -> Unit,
    onDiscardVoiceoverRecord: () -> Unit,
    onSaveVoiceoverRecordingToTimeline: (Long, Boolean, AudioEnhancementSpec) -> Unit,
    onGenerateVoiceover: (String, VoiceoverLanguage, Float, Float, Long, Boolean, VoiceCharacterPreset) -> Unit,
    onDismissAudioVoiceoverDrawer: () -> Unit,
    onImportUrisToLibrary: (List<Uri>) -> Unit,
    onAddDownloadedBrollToTimeline: (java.io.File, String, Boolean, Long) -> Unit = { _, _, _, _ -> },
    onToggleMediaAssetSelection: (String) -> Unit,
    onSelectAllMediaAssets: () -> Unit,
    onClearMediaAssetSelection: () -> Unit,
    onPreviewLibraryAsset: (String?) -> Unit,
    onAddSelectedLibraryAssetsToTimeline: (Boolean) -> Unit,
    onReplaceSelectedClipWithLibraryAsset: (String) -> Unit,
    onRemoveLibraryAssets: (Set<String>, Boolean) -> Unit,
    onAddStickerGraphic: (String, Long) -> Unit,
    onOpenAssetsPickerFromLibrary: () -> Unit,
    onOpenDoodleStudioFromLibrary: () -> Unit,
    onDismissMediaLibraryDrawer: () -> Unit,
    onAddStudioAsset: (com.kimo.core.assets.StudioAssetItem, com.kimo.core.assets.AssetStyleCustomization, Long) -> Unit,
    onDismissAssetsPickerDrawer: () -> Unit,
    onJumpToMatch: (Long, String?, String?) -> Unit,
    onDismissProjectSearchSheet: () -> Unit,
    onPausePlayback: () -> Unit,
    onSeekToUs: (Long) -> Unit
) {
    val context = LocalContext.current

    if (showRenameDialog) {
        StudioAlertDialog(
            title = stringResource(R.string.projects_action_rename),
            body = "",
            confirmLabel = stringResource(R.string.action_save),
            dismissLabel = stringResource(R.string.action_cancel),
            onConfirm = onRenameConfirm,
            onDismiss = onDismissRenameDialog,
            hapticsEnabled = hapticsEnabled
        ) {
            OutlinedTextField(
                value = renameInput,
                onValueChange = onRenameInputChange,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("studio_rename_input")
            )
        }
    }

    if (showAddTextDialog) {
        StudioAlertDialog(
            title = stringResource(R.string.studio_add_text),
            body = "Add a title or brand callout at the current playhead.",
            confirmLabel = "Add to Canvas",
            dismissLabel = stringResource(R.string.action_cancel),
            onConfirm = onAddTextConfirm,
            onDismiss = onDismissAddTextDialog,
            hapticsEnabled = hapticsEnabled
        ) {
            OutlinedTextField(
                value = addTextInput,
                onValueChange = onAddTextInputChange,
                placeholder = { Text("Brand Launch • 2026") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("studio_add_text_input")
            )
        }
    }

    if (showCustomAspectDialog) {
        StudioAlertDialog(
            title = "Custom Canvas Dimensions",
            body = "Set custom width and height in pixels (even values 320–3840).",
            confirmLabel = stringResource(R.string.action_save),
            dismissLabel = stringResource(R.string.action_cancel),
            onConfirm = onCustomAspectConfirm,
            onDismiss = onDismissCustomAspectDialog,
            hapticsEnabled = hapticsEnabled
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = customWidthInput,
                    onValueChange = onCustomWidthChange,
                    label = { Text("Width") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("custom_width_input")
                )
                OutlinedTextField(
                    value = customHeightInput,
                    onValueChange = onCustomHeightChange,
                    label = { Text("Height") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("custom_height_input")
                )
            }
        }
    }

    if (showDeleteClipConfirm) {
        StudioAlertDialog(
            title = "Remove selected asset?",
            body = "Removes the selected asset from the timeline and canvas. You can undo anytime.",
            confirmLabel = stringResource(R.string.studio_delete),
            dismissLabel = stringResource(R.string.action_cancel),
            isDestructive = true,
            onConfirm = onDeleteClipConfirm,
            onDismiss = onDismissDeleteClipConfirm,
            hapticsEnabled = hapticsEnabled
        )
    }

    if (showEditHistoryDialog) {
        StudioEditHistoryDialog(
            entries = editHistoryEntries,
            hapticsEnabled = hapticsEnabled,
            onJumpToIndex = { index ->
                onRestoreHistoryEntry(index)
                onDismissEditHistoryDialog()
            },
            onDismiss = onDismissEditHistoryDialog,
            checkpoints = projectCheckpoints,
            onSaveCheckpoint = onSaveProjectCheckpoint,
            onRestoreCheckpoint = { checkpointId ->
                onRestoreProjectCheckpoint(checkpointId)
                onDismissEditHistoryDialog()
            },
            onForkCheckpoint = { checkpointId ->
                onForkProjectCheckpoint(checkpointId)
                onDismissEditHistoryDialog()
            },
            onDeleteCheckpoint = onDeleteProjectCheckpoint
        )
    }

    pendingRecoveryDraft?.let { draft ->
        if (draft.projectId == project.id) {
            StudioRecoveryDraftDialog(
                draft = draft,
                hapticsEnabled = hapticsEnabled,
                onRestoreDraft = onRestoreRecoveryDraft,
                onDiscardDraft = onDiscardRecoveryDraft
            )
        }
    }

    if (showExportDrawer) {
        StudioExportDrawer(
            project = project,
            exportState = exportState,
            batchExportState = batchExportState,
            deviceCapabilities = deviceCodecProfile,
            subtitleDisplayMode = subtitleDisplayMode,
            leadPreviewModel = leadPreviewModel,
            hapticsEnabled = hapticsEnabled,
            missingAssetIds = missingAssetIds,
            onPersistExportSettings = onPersistExportSettings,
            onSaveExportCopyToUri = onSaveExportCopyToUri,
            onToggleSubtitleBurnIn = { enabled ->
                onUpdateSubtitleStyle(project.subtitleStyle.copy(burnInOnExport = enabled))
            },
            onStartExport = onStartMp4Export,
            onCancelExport = onCancelMp4Export,
            onStartBatchExport = onStartBatchMp4Export,
            onCancelBatchExport = onCancelBatchMp4Export,
            onSaveToGallery = onSaveExportToGallery,
            onShareExport = { path ->
                val intent = onBuildShareIntent(path)
                if (intent != null) {
                    context.startActivity(Intent.createChooser(intent, "Share MP4"))
                }
            },
            onShowNotification = onShowStudioNotification,
            simpleStudioMode = simpleStudioMode,
            onDismiss = onDismissExportDrawer
        )
    }

    if (showBrandKitDrawer) {
        val activeKit = if (project.brandKit == BrandKitSpec()) defaultBrandKit else project.brandKit
        StudioBrandKitDrawer(
            initialBrandKit = activeKit,
            savedProfiles = brandProfiles.ifEmpty { listOf(activeKit) },
            hapticsEnabled = hapticsEnabled,
            onImportBrandLogo = onImportBrandLogo,
            onSaveBrandProfile = onSaveBrandProfile,
            onDeleteBrandProfile = onDeleteBrandProfile,
            onApplyBrandKit = { kit, saveAsDefault, stampCallout, syncToProjectTextAndSubs ->
                onApplyBrandKit(kit, saveAsDefault, stampCallout, playheadUs, syncToProjectTextAndSubs)
            },
            onDismiss = onDismissBrandKitDrawer
        )
    }

    if (showAiAnalyzeDrawer) {
        StudioAiAnalyzeDrawer(
            mode = aiAnalysisMode,
            state = aiAnalysisState,
            hapticsEnabled = hapticsEnabled,
            onModeChange = onSetAiAnalysisMode,
            onRunAnalysis = onRunAiAnalysis,
            onRunCanvasAiEditDirector = onRunCanvasAiEditDirector,
            onRunAutonomousAiEdit = onRunAutonomousAiEdit,
            lastAutonomousAiReport = lastAutonomousAiReport,
            onUndoAutonomousAiEdit = onUndoAutonomousAiEdit,
            onAiStyleDepthTypography = onAiStyleDepthTypography,
            onAiPolishCaptions = onAiPolishCaptions,
            onRunAiBeatSync = onRunAiBeatSync,
            onRunAiBrollPunchIn = onRunAiBrollPunchIn,
            onApplySmartFramingAndMotion = { result ->
                onApplyAiSmartFraming(result)
                onDismissAiAnalyzeDrawer()
            },
            onApplySmartCut = { _, cut ->
                onApplyAiSmartCut(cut) { seekUs ->
                    onPausePlayback()
                    onSeekToUs(seekUs)
                }
                onDismissAiAnalyzeDrawer()
            },
            onOpenVisionModelDownload = {
                onDismissAiAnalyzeDrawer()
                onOpenVisionModelDownload()
            },
            onOpenCopilot = onOpenCopilotDrawer,
            onDismiss = onDismissAiAnalyzeDrawer
        )
    }

    if (showCopilotDrawer) {
        StudioAiCopilotSheet(
            state = copilotState,
            hapticsEnabled = hapticsEnabled,
            onSendPrompt = onSendCopilotPrompt,
            onApplyBarsolTemplate = onApplyBarsolEditorialTemplate,
            onRunSelfGrade = onRunCopilotSelfGradeLoop,
            onRevertLastAiPass = onRevertCopilotSnapshot,
            onSeekTimelineUs = { seekUs ->
                onPausePlayback()
                onSeekToUs(seekUs)
            },
            onDismiss = onDismissCopilotDrawer
        )
    }

    if (showCoverOptionsSheet) {
        val allFilmstripThumbs = remember(project.tracks, thumbnailsByAssetId) {
            project.tracks
                .filter { it.type == TrackType.VIDEO }
                .flatMap { it.clips }
                .flatMap { clip -> thumbnailsByAssetId[clip.assetId].orEmpty() }
        }
        val autoCoverAspect = remember(project.aspectRatio, project.width, project.height, project.assets, project.tracks) {
            com.kimo.core.thumbnail.ThumbnailStudioEngine.resolveVideoAutoAspect(project)
        }
        val activeBrand = if (project.brandKit == BrandKitSpec()) defaultBrandKit else project.brandKit
        val hasCustomCoverPhoto = remember(project.exportThumbnailPath, project.projectThumbnailPath) {
            val existing = project.exportThumbnailPath?.takeIf { it.isNotBlank() }
                ?: project.projectThumbnailPath?.takeIf { it.isNotBlank() }
            existing != null && java.io.File(existing).exists()
        }
        StudioCoverStudioDrawer(
            coverPreviewModel = coverPreviewModel,
            aspectRatio = project.aspectRatio,
            autoCoverAspect = autoCoverAspect,
            brandKit = activeBrand,
            hasCustomCoverPhoto = hasCustomCoverPhoto,
            totalDurationUs = timelineSnapshot.totalDurationUs,
            currentPlayheadUs = playheadUs,
            initialCoverTitle = project.coverTitle,
            initialCoverStyleId = project.coverStyleId,
            initialAccentColorHex = project.coverAccentColorHex,
            initialCoverFrameUs = project.coverFrameUs,
            filmstripThumbPaths = allFilmstripThumbs,
            hapticsEnabled = hapticsEnabled,
            onCaptureFrameAtUs = onCaptureCoverAtPlayhead,
            onGenerateAiCutoutCover = onGenerateAiCutoutCover,
            onPickGalleryPhoto = {
                onDismissCoverOptionsSheet()
                onLaunchGalleryCoverPicker()
            },
            onOpenCoverDesigner = {
                onDismissCoverOptionsSheet()
                onOpenThumbnailStudio(playheadUs)
            },
            onSaveCoverMeta = onSaveCoverMeta,
            onBakeAndSaveStyledCover = onBakeAndSaveStyledCover,
            onDismiss = onDismissCoverOptionsSheet
        )
    }

    if (showSubtitlesDrawer) {
        StudioAutoSubtitlesDrawer(
            projectName = project.name,
            subtitles = project.subtitles,
            subtitleStyle = project.subtitleStyle,
            brandKit = project.brandKit,
            playheadUs = playheadUs,
            asrMode = asrMode,
            asrLanguage = asrLanguage,
            asrState = asrState,
            translationMode = translationMode,
            targetTranslationLanguage = targetTranslationLanguage,
            subtitleDisplayMode = subtitleDisplayMode,
            translationState = translationState,
            hapticsEnabled = hapticsEnabled,
            onModeChange = onSetAsrMode,
            onLanguageChange = onSetAsrLanguage,
            onGenerateSubtitles = onGenerateSubtitles,
            onAddManualCue = onAddManualSubtitleCue,
            onUpdateCue = onUpdateSubtitleCue,
            onDeleteCue = onDeleteSubtitleCue,
            onTranslationModeChange = onSetTranslationMode,
            onTargetTranslationLanguageChange = onSetTargetTranslationLanguage,
            onSubtitleDisplayModeChange = onSetSubtitleDisplayMode,
            onTranslateSubtitles = onTranslateSubtitles,
            onUpdateCueTranslation = onUpdateSubtitleCueTranslation,
            onClearTranslations = onClearSubtitleTranslations,
            onUpdateSubtitleStyle = onUpdateSubtitleStyle,
            onApplySubtitlePreset = onApplySubtitlePreset,
            onSeekToUs = { targetUs ->
                onPausePlayback()
                onSeekToUs(targetUs)
            },
            onExportFeedback = onShowStudioNotification,
            shrutiModelInstalled = shrutiModelInstalled,
            selectedAsrModelName = selectedAsrModelName,
            translationModelInstalled = translationModelInstalled,
            onOpenAsrModelDownload = {
                onDismissSubtitlesDrawer()
                onOpenAsrModelDownload()
            },
            onOpenTranslationModelDownload = {
                onDismissSubtitlesDrawer()
                onOpenTranslationModelDownload()
            },
            onImportSubtitles = onImportSubtitleCues,
            captionConfig = captionConfig,
            onCaptionConfigChange = onCaptionConfigChange,
            onAutoEmojiSubtitles = onAutoEmojiSubtitles,
            onCutVideoBySubtitleCue = onCutVideoBySubtitleCue,
            onReorderVideoBySubtitleCue = onReorderVideoBySubtitleCue,
            onDismiss = onDismissSubtitlesDrawer
        )
    }

    if (showFillerRemovalDrawer) {
        StudioFillerRemovalDrawer(
            uiState = fillerRemovalUiState,
            hapticsEnabled = hapticsEnabled,
            onAnalyzeFillers = onAnalyzeFillers,
            onToggleCandidateAccepted = onToggleFillerCandidateAccepted,
            onSetAllCandidatesAccepted = onSetAllFillerCandidatesAccepted,
            onPreviewCandidateUs = { targetUs ->
                onPausePlayback()
                onSeekToUs(targetUs)
            },
            onTogglePreserveIndependentAudio = onTogglePreserveMusicAndVoiceoverForFillers,
            onApplyAcceptedCuts = onApplyAcceptedFillerCuts,
            onUndoAllFillerCuts = onUndoAllFillerCuts,
            onDismiss = onDismissFillerRemovalDrawer
        )
    }

    if (showSoundLibraryDrawer) {
        val replaceClip = soundReplaceTargetClipId?.let { targetId ->
            project.tracks.flatMap { it.clips }.firstOrNull { it.id == targetId }
        }
        StudioSoundLibraryDrawer(
            playheadUs = playheadUs,
            replaceTargetLabel = replaceClip?.label,
            hapticsEnabled = hapticsEnabled,
            onAddSoundToTimeline = { item, _ ->
                onAddSoundLibraryItem(item, playheadUs, soundReplaceTargetClipId)
                onDismissSoundLibraryDrawer()
            },
            onDismiss = onDismissSoundLibraryDrawer
        )
    }

    if (showMusicLibraryDrawer) {
        StudioMusicLibraryDrawer(
            hapticsEnabled = hapticsEnabled,
            onAddMusicToTimeline = { item, _ ->
                onAddSoundLibraryItem(item, playheadUs, null)
                onDismissMusicLibraryDrawer()
            },
            onDismiss = onDismissMusicLibraryDrawer
        )
    }

    if (showTransitionsDrawer) {
        val transitionClip = selectedClip
            ?: project.tracks.firstOrNull { it.type == TrackType.VIDEO }?.clips?.getOrNull(1)
            ?: project.tracks.firstOrNull { it.type == TrackType.VIDEO }?.clips?.firstOrNull()
        val previewModelForTransition = transitionClip?.let { tc ->
            thumbnailsByAssetId[tc.assetId]?.firstOrNull()?.let { File(it) }?.takeIf { it.exists() }
                ?: assetMap[tc.assetId]?.localPath?.let { File(it) }?.takeIf { it.exists() }
        }
        StudioTransitionsDrawer(
            currentTransition = transitionClip?.inTransition ?: ClipTransitionSpec(),
            targetClipLabel = transitionClip?.label,
            liveBitmap = null,
            previewModel = previewModelForTransition,
            hapticsEnabled = hapticsEnabled,
            onSelectTransition = { typeId, durationMs ->
                val outSpec = transitionClip?.outTransition ?: ClipTransitionSpec()
                onUpdateSelectedClipTransitions(
                    ClipTransitionSpec(type = typeId, durationMs = durationMs),
                    outSpec
                )
            },
            onApplyToAllCuts = onApplyTransitionToAllCuts,
            onDismiss = onDismissTransitionsDrawer
        )
    }

    if (showAudioVoiceoverDrawer) {
        val subtitleSummary = remember(project.subtitles) {
            project.subtitles.sortedBy { it.startUs }.joinToString(" ") { it.originalText }
        }
        StudioAudioVoiceoverDrawer(
            audioSpec = activeAudioSpec,
            timelineState = timelineUiState,
            projectNotes = project.notes,
            subtitleScriptSummary = subtitleSummary,
            voiceoverState = voiceoverState,
            recordingState = voiceoverRecordingState,
            initialTab = audioDrawerInitialTab,
            monitorVideoWhileRecording = monitorVideoWhileRecording,
            onMonitorVideoWhileRecordingChange = onMonitorVideoWhileRecordingChange,
            hapticsEnabled = hapticsEnabled,
            onUpdateAudioSpec = onUpdateAudioSpecAndPreset,
            onCaptureNoiseProfile = onCaptureNoiseProfile,
            onResetDenoise = onResetAudioDenoise,
            onOpenAiModels = {
                onDismissAudioVoiceoverDrawer()
                onOpenAiModels()
            },
            onToggleAbCompareBypass = onToggleAbCompareBypass,
            onToggleTrackMute = onToggleTrackMute,
            onUpdateTrackVolume = onUpdateTrackVolume,
            onStartRecording = onStartVoiceoverRecord,
            onPauseRecording = onPauseVoiceoverRecord,
            onResumeRecording = onResumeVoiceoverRecord,
            onStopRecording = onStopVoiceoverRecord,
            onToggleRecordPreview = onToggleVoiceoverRecordPreview,
            onDiscardRecording = onDiscardVoiceoverRecord,
            onSaveRecordingToTimeline = { autoDuck, spec ->
                onSaveVoiceoverRecordingToTimeline(playheadUs, autoDuck, spec)
            },
            onGenerateVoiceover = { script, lang, rate, pitch, autoDuck, voiceProfile ->
                onGenerateVoiceover(script, lang, rate, pitch, playheadUs, autoDuck, voiceProfile)
            },
            simpleStudioMode = simpleStudioMode,
            onDismiss = onDismissAudioVoiceoverDrawer
        )
    }

    if (showMediaLibraryDrawer) {
        val effectiveLibraryState = if (mediaLibraryState.assets.isNotEmpty() || mediaLibraryState.isImporting) {
            mediaLibraryState
        } else {
            MediaLibraryState(assets = project.assets, isImporting = false)
        }
        StudioMediaLibraryDrawer(
            project = project,
            mediaLibraryState = effectiveLibraryState,
            selectedMediaState = selectedMediaState,
            previewSelectionState = previewSelectionState,
            selectedTimelineClip = selectedClip,
            thumbnailsByAssetId = thumbnailsByAssetId,
            hapticsEnabled = hapticsEnabled,
            onImportUrisToLibrary = onImportUrisToLibrary,
            onAddDownloadedBrollToTimeline = { file, title, stack ->
                onAddDownloadedBrollToTimeline(file, title, stack, playheadUs)
            },
            onToggleSelectAsset = onToggleMediaAssetSelection,
            onSelectAll = onSelectAllMediaAssets,
            onClearSelection = onClearMediaAssetSelection,
            onPreviewAsset = onPreviewLibraryAsset,
            onAddSelectedToTimeline = onAddSelectedLibraryAssetsToTimeline,
            onReplaceSelectedClip = onReplaceSelectedClipWithLibraryAsset,
            onRemoveAssets = onRemoveLibraryAssets,
            onAddStickerGraphic = { specId -> onAddStickerGraphic(specId, playheadUs) },
            onOpenAssetsPicker = onOpenAssetsPickerFromLibrary,
            onOpenDoodleStudio = onOpenDoodleStudioFromLibrary,
            onDismiss = {
                onPreviewLibraryAsset(null)
                onDismissMediaLibraryDrawer()
            }
        )
    }

    if (showAssetsPickerDrawer) {
        com.kimo.features.studio.assets.AssetsStickerPickerDrawer(
            hapticsEnabled = hapticsEnabled,
            onInsertAsset = { assetItem, customization ->
                onAddStudioAsset(assetItem, customization, playheadUs)
            },
            onDismiss = onDismissAssetsPickerDrawer
        )
    }

    if (showProjectSearchSheet) {
        StudioProjectSearchSheet(
            project = project,
            hapticsEnabled = hapticsEnabled,
            onJumpToMatch = { timestampUs, trackId, clipId ->
                onPausePlayback()
                onSeekToUs(timestampUs)
                onJumpToMatch(timestampUs, trackId, clipId)
            },
            onDismiss = onDismissProjectSearchSheet
        )
    }
}
