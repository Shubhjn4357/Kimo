package com.kimo.features.studio

import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.kimo.R
import com.kimo.core.model.EditorProject
import com.kimo.core.model.KeyframeButtonState
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.TrackType
import com.kimo.core.translation.SubtitleDisplayMode
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import java.util.Locale

data class FloatingToolbarAction(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val isActive: Boolean = false,
    val isDestructive: Boolean = false,
    val showIndicatorDot: Boolean = false,
    val testTag: String,
    val onClick: () -> Unit
)

@Composable
fun StudioCanvasFloatingToolbar(
    trackType: TrackType,
    isTrackLocked: Boolean,
    hasKeyframeAtPlayhead: Boolean,
    hapticsEnabled: Boolean,
    onActionKeyframe: () -> Unit,
    onActionReplace: () -> Unit,
    onActionDuplicate: () -> Unit,
    onActionToggleLock: () -> Unit,
    onActionDelete: () -> Unit,
    onActionMore: () -> Unit,
    onActionEditText: () -> Unit,
    onActionStyleText: () -> Unit,
    onActionAnimateLayer: () -> Unit,
    onActionPositionLayer: () -> Unit,
    onActionAudioVolume: () -> Unit,
    onActionAudioFade: () -> Unit,
    onActionAudioDenoise: () -> Unit,
    onActionAudioSpeed: () -> Unit,
    keyframeButtonState: KeyframeButtonState = if (hasKeyframeAtPlayhead) {
        KeyframeButtonState.KEYFRAME_AT_CURRENT_TIME
    } else {
        KeyframeButtonState.NO_KEYFRAME
    },
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val kfActionIcon = when (keyframeButtonState) {
        KeyframeButtonState.NO_KEYFRAME -> Icons.Default.Add
        KeyframeButtonState.KEYFRAME_AT_CURRENT_TIME -> Icons.Default.RemoveCircleOutline
        KeyframeButtonState.KEYFRAME_EXISTS_ELSEWHERE -> Icons.Default.Diamond
    }
    val kfActionLabel = when (keyframeButtonState) {
        KeyframeButtonState.NO_KEYFRAME -> "Keyframe"
        KeyframeButtonState.KEYFRAME_AT_CURRENT_TIME -> "Remove ◆"
        KeyframeButtonState.KEYFRAME_EXISTS_ELSEWHERE -> "Add ◆"
    }
    val actions: List<FloatingToolbarAction> = when (trackType) {
        TrackType.VIDEO, TrackType.IMAGE, TrackType.OVERLAY, TrackType.STICKER, TrackType.GRAPHIC, TrackType.EFFECT, TrackType.ADJUSTMENT -> listOf(
            FloatingToolbarAction(
                id = "keyframe",
                label = kfActionLabel,
                icon = kfActionIcon,
                isActive = keyframeButtonState == KeyframeButtonState.KEYFRAME_AT_CURRENT_TIME,
                showIndicatorDot = keyframeButtonState == KeyframeButtonState.KEYFRAME_EXISTS_ELSEWHERE,
                testTag = "floating_toolbar_keyframe",
                onClick = onActionKeyframe
            ),
            FloatingToolbarAction(
                id = "replace",
                label = "Replace",
                icon = Icons.Default.SwapHoriz,
                testTag = "floating_toolbar_replace",
                onClick = onActionReplace
            ),
            FloatingToolbarAction(
                id = "duplicate",
                label = "Duplicate",
                icon = Icons.Default.ContentCopy,
                testTag = "floating_toolbar_duplicate",
                onClick = onActionDuplicate
            ),
            FloatingToolbarAction(
                id = "lock",
                label = if (isTrackLocked) "Unlock" else "Lock",
                icon = if (isTrackLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                isActive = isTrackLocked,
                testTag = "floating_toolbar_lock",
                onClick = onActionToggleLock
            ),
            FloatingToolbarAction(
                id = "delete",
                label = "Delete",
                icon = Icons.Default.DeleteOutline,
                isDestructive = true,
                testTag = "floating_toolbar_delete",
                onClick = onActionDelete
            ),
            FloatingToolbarAction(
                id = "more",
                label = "More",
                icon = Icons.Default.MoreHoriz,
                testTag = "floating_toolbar_more",
                onClick = onActionMore
            )
        )
        TrackType.TEXT, TrackType.SUBTITLE -> listOf(
            FloatingToolbarAction(
                id = "edit",
                label = "Edit",
                icon = Icons.Default.Edit,
                testTag = "floating_toolbar_text_edit",
                onClick = onActionEditText
            ),
            FloatingToolbarAction(
                id = "style",
                label = "Style",
                icon = Icons.Default.Style,
                testTag = "floating_toolbar_text_style",
                onClick = onActionStyleText
            ),
            FloatingToolbarAction(
                id = "animation",
                label = "Animation",
                icon = Icons.Default.Animation,
                testTag = "floating_toolbar_text_animation",
                onClick = onActionAnimateLayer
            ),
            FloatingToolbarAction(
                id = "position",
                label = "Position",
                icon = Icons.Default.OpenWith,
                testTag = "floating_toolbar_text_position",
                onClick = onActionPositionLayer
            ),
            FloatingToolbarAction(
                id = "duplicate",
                label = "Duplicate",
                icon = Icons.Default.ContentCopy,
                testTag = "floating_toolbar_duplicate",
                onClick = onActionDuplicate
            ),
            FloatingToolbarAction(
                id = "delete",
                label = "Delete",
                icon = Icons.Default.DeleteOutline,
                isDestructive = true,
                testTag = "floating_toolbar_delete",
                onClick = onActionDelete
            )
        )
        TrackType.AUDIO, TrackType.MUSIC, TrackType.VOICEOVER, TrackType.SFX -> listOf(
            FloatingToolbarAction(
                id = "keyframe",
                label = kfActionLabel,
                icon = kfActionIcon,
                isActive = keyframeButtonState == KeyframeButtonState.KEYFRAME_AT_CURRENT_TIME,
                showIndicatorDot = keyframeButtonState == KeyframeButtonState.KEYFRAME_EXISTS_ELSEWHERE,
                testTag = "floating_toolbar_keyframe",
                onClick = onActionKeyframe
            ),
            FloatingToolbarAction(
                id = "volume",
                label = "Volume",
                icon = Icons.AutoMirrored.Filled.VolumeUp,
                testTag = "floating_toolbar_audio_volume",
                onClick = onActionAudioVolume
            ),
            FloatingToolbarAction(
                id = "fade",
                label = "Fade",
                icon = Icons.Default.Tune,
                testTag = "floating_toolbar_audio_fade",
                onClick = onActionAudioFade
            ),
            FloatingToolbarAction(
                id = "denoise",
                label = "Denoise",
                icon = Icons.Default.GraphicEq,
                testTag = "floating_toolbar_audio_denoise",
                onClick = onActionAudioDenoise
            ),
            FloatingToolbarAction(
                id = "speed",
                label = "Speed",
                icon = Icons.Default.Speed,
                testTag = "floating_toolbar_audio_speed",
                onClick = onActionAudioSpeed
            ),
            FloatingToolbarAction(
                id = "replace",
                label = "Replace",
                icon = Icons.Default.SwapHoriz,
                testTag = "floating_toolbar_replace",
                onClick = onActionReplace
            ),
            FloatingToolbarAction(
                id = "duplicate",
                label = "Duplicate",
                icon = Icons.Default.ContentCopy,
                testTag = "floating_toolbar_duplicate",
                onClick = onActionDuplicate
            ),
            FloatingToolbarAction(
                id = "delete",
                label = "Delete",
                icon = Icons.Default.DeleteOutline,
                isDestructive = true,
                testTag = "floating_toolbar_delete",
                onClick = onActionDelete
            )
        )
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
        tonalElevation = 6.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.32f)),
        modifier = modifier.testTag("studio_canvas_floating_toolbar")
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            actions.forEach { action ->
                val tint = when {
                    action.isDestructive -> KimoDesign.colors.destructive
                    action.isActive -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurface
                }
                val bgColor = when {
                    action.isActive -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    action.isDestructive -> KimoDesign.colors.destructive.copy(alpha = 0.12f)
                    else -> Color.Transparent
                }
                Surface(
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        action.onClick()
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = bgColor,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag(action.testTag)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            Icon(
                                imageVector = action.icon,
                                contentDescription = action.label,
                                tint = tint,
                                modifier = Modifier.size(16.dp)
                            )
                            if (action.showIndicatorDot) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .background(KimoDesign.colors.keyframeIdle, CircleShape)
                                )
                            }
                        }
                        Text(
                            text = action.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = tint,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StudioTransportBar(
    isPlaying: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    isFullscreenPreview: Boolean,
    isPreviewCollapsed: Boolean,
    showMoreMenu: Boolean,
    hapticsEnabled: Boolean,
    playheadUs: Long = 0L,
    totalDurationUs: Long = 0L,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onPrevClip: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNextClip: () -> Unit,
    onTogglePreviewCollapsed: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onSetShowMoreMenu: (Boolean) -> Unit,
    onAddMediaInline: () -> Unit,
    onStackMediaLayer: () -> Unit,
    onOpenAiAnalyze: () -> Unit,
    onOpenSubtitles: () -> Unit,
    onOpenFillerRemoval: () -> Unit = {},
    onOpenSoundLibrary: () -> Unit = {},
    onOpenBrandKit: () -> Unit,
    onOpenThumbnailStudio: () -> Unit = {},
    onOpenEditHistory: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        // Readable timecode strip + optional quick collapse/fullscreen on compact screens
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${formatClockUs(playheadUs)} / ${formatClockUs(totalDurationUs)}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.testTag("studio_transport_timecode")
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onTogglePreviewCollapsed()
                    },
                    shape = CircleShape,
                    color = if (isPreviewCollapsed) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    },
                    modifier = Modifier.testTag("studio_toggle_preview_collapse_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isPreviewCollapsed) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                            contentDescription = if (isPreviewCollapsed) "Expand preview canvas" else "Focus timeline workspace",
                            tint = if (isPreviewCollapsed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (isPreviewCollapsed) "Preview" else "Focus",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isPreviewCollapsed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
                Surface(
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onToggleFullscreen()
                    },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.testTag("canvas_fullscreen_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isFullscreenPreview) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                            contentDescription = if (isFullscreenPreview) "Exit fullscreen preview" else "Fullscreen preview",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (isFullscreenPreview) "Exit" else "Full",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Symmetrical 3-zone transport row:
        // LEFT: Undo, Previous frame/clip | CENTER: Play/Pause (mathematically centered) | RIGHT: Next frame/clip, Redo, More
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("studio_transport_bar"),
            contentAlignment = Alignment.Center
        ) {
            // LEFT cluster: Undo + Previous frame/clip
            Row(
                modifier = Modifier.align(Alignment.CenterStart),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioIconButton(
                    icon = Icons.AutoMirrored.Filled.Undo,
                    contentDescription = stringResource(R.string.studio_undo),
                    enabled = canUndo,
                    onClick = onUndo,
                    containerColor = Color.Transparent,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "studio_undo_button"
                )
                StudioIconButton(
                    icon = Icons.Default.SkipPrevious,
                    contentDescription = "Previous clip or frame",
                    onClick = onPrevClip,
                    containerColor = Color.Transparent,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "studio_prev_clip_button"
                )
            }

            // CENTER: Mathematically centered Play/Pause (48dp touch target)
            Surface(
                onClick = {
                    KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                    onTogglePlayPause()
                },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(48.dp)
                    .testTag("studio_play_pause_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            // RIGHT cluster: Next frame/clip + Redo + More options
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioIconButton(
                    icon = Icons.Default.SkipNext,
                    contentDescription = "Next clip or frame",
                    onClick = onNextClip,
                    containerColor = Color.Transparent,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "studio_next_clip_button"
                )
                StudioIconButton(
                    icon = Icons.AutoMirrored.Filled.Redo,
                    contentDescription = "Redo",
                    enabled = canRedo,
                    onClick = onRedo,
                    containerColor = Color.Transparent,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "studio_redo_button"
                )
                Box {
                    StudioIconButton(
                        icon = Icons.Default.MoreHoriz,
                        contentDescription = "More studio actions",
                        onClick = { onSetShowMoreMenu(true) },
                        containerColor = Color.Transparent,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_more_menu_button"
                    )
                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { onSetShowMoreMenu(false) }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Add Media Inline") },
                            leadingIcon = { Icon(Icons.Default.AddPhotoAlternate, contentDescription = null) },
                            onClick = {
                                onSetShowMoreMenu(false)
                                onAddMediaInline()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Stack Media Layer on Top") },
                            leadingIcon = { Icon(Icons.Default.Layers, contentDescription = null) },
                            onClick = {
                                onSetShowMoreMenu(false)
                                onStackMediaLayer()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.studio_ai_analyze_title)) },
                            leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null) },
                            onClick = {
                                onSetShowMoreMenu(false)
                                onOpenAiAnalyze()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.studio_subtitles_title)) },
                            leadingIcon = { Icon(Icons.Default.Subtitles, contentDescription = null) },
                            onClick = {
                                onSetShowMoreMenu(false)
                                onOpenSubtitles()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Remove Filler Words") },
                            leadingIcon = { Icon(Icons.Default.AutoFixHigh, contentDescription = null) },
                            onClick = {
                                onSetShowMoreMenu(false)
                                onOpenFillerRemoval()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Sound & SFX Library") },
                            leadingIcon = { Icon(Icons.Default.Audiotrack, contentDescription = null) },
                            onClick = {
                                onSetShowMoreMenu(false)
                                onOpenSoundLibrary()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.studio_brand_kit)) },
                            leadingIcon = { Icon(Icons.Default.Palette, contentDescription = null) },
                            onClick = {
                                onSetShowMoreMenu(false)
                                onOpenBrandKit()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Thumbnail & Cover Studio") },
                            leadingIcon = { Icon(Icons.Default.Image, contentDescription = null) },
                            onClick = {
                                onSetShowMoreMenu(false)
                                onOpenThumbnailStudio()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Edit History") },
                            leadingIcon = { Icon(Icons.Default.History, contentDescription = null) },
                            onClick = {
                                onSetShowMoreMenu(false)
                                onOpenEditHistory()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isFullscreenPreview) "Exit Fullscreen" else "Fullscreen Preview") },
                            leadingIcon = {
                                Icon(
                                    if (isFullscreenPreview) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                onSetShowMoreMenu(false)
                                onToggleFullscreen()
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun StudioFullscreenPreviewOverlay(
    project: EditorProject,
    player: Player?,
    hasPlayableComposition: Boolean,
    playheadUs: Long,
    totalDurationUs: Long,
    isPlaying: Boolean,
    activeAsset: MediaAsset?,
    activeSubtitleCue: SubtitleCue?,
    subtitleDisplayMode: SubtitleDisplayMode,
    thumbnailsByAssetId: Map<String, List<String>>,
    hapticsEnabled: Boolean,
    onTogglePlayPause: () -> Unit,
    onPrevClip: () -> Unit,
    onNextClip: () -> Unit,
    onSeekToUs: (Long) -> Unit,
    onOpenRenderExport: () -> Unit,
    onExitFullscreen: () -> Unit
) {
    val stageBg = KimoDesign.colors.mediaStageBackground
    val stageFg = KimoDesign.colors.mediaStageOnSurface

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(stageBg)
            .testTag("studio_fullscreen_overlay")
    ) {
        StudioInteractiveCanvas(
            project = project,
            player = player,
            hasPlayableComposition = hasPlayableComposition,
            playheadUs = playheadUs,
            activeAsset = activeAsset,
            selectedTrackId = null,
            selectedClipId = null,
            activeSubtitleCue = activeSubtitleCue,
            subtitleDisplayMode = subtitleDisplayMode,
            thumbnailsByAssetId = thumbnailsByAssetId,
            hapticsEnabled = hapticsEnabled,
            onSelectClip = { _, _ -> },
            onBeginTransformEdit = {},
            onUpdateTransform = { _, _ -> },
            onResetTransform = {},
            onDeleteAsset = { _, _ -> },
            isFullscreen = true,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 66.dp, bottom = 128.dp, start = 8.dp, end = 8.dp)
        )

        // Top frosted floating bar: Exit Fullscreen + Resolution + Render MP4
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onExitFullscreen,
                shape = CircleShape,
                color = stageBg.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, stageFg.copy(alpha = 0.16f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("fullscreen_exit_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.FullscreenExit,
                        contentDescription = "Exit fullscreen",
                        tint = stageFg,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Exit",
                        style = MaterialTheme.typography.labelLarge,
                        color = stageFg
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = stageBg.copy(alpha = 0.62f),
                border = BorderStroke(1.dp, stageFg.copy(alpha = 0.14f))
            ) {
                Text(
                    text = "${project.width}×${project.height} • ${project.frameRateNumerator}fps",
                    style = MaterialTheme.typography.labelSmall,
                    color = stageFg.copy(alpha = 0.88f),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            StudioPrimaryPillButton(
                text = "Render MP4",
                leadingIcon = Icons.Default.Movie,
                onClick = onOpenRenderExport,
                hapticsEnabled = hapticsEnabled,
                modifier = Modifier.defaultMinSize(minHeight = 40.dp),
                testTag = "fullscreen_render_mp4_button"
            )
        }

        // Bottom frosted transport & scrub bar
        Surface(
            color = stageBg.copy(alpha = 0.78f),
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, stageFg.copy(alpha = 0.16f)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatClockUs(playheadUs),
                        style = MaterialTheme.typography.labelSmall,
                        color = stageFg
                    )
                    Text(
                        text = formatClockUs(totalDurationUs),
                        style = MaterialTheme.typography.labelSmall,
                        color = stageFg.copy(alpha = 0.72f)
                    )
                }
                Slider(
                    value = playheadUs.toFloat().coerceIn(0f, totalDurationUs.toFloat()),
                    onValueChange = { pos -> onSeekToUs(pos.toLong()) },
                    valueRange = 0f..totalDurationUs.toFloat().coerceAtLeast(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = stageFg.copy(alpha = 0.24f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fullscreen_scrub_slider")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudioIconButton(
                        icon = Icons.Default.SkipPrevious,
                        contentDescription = "Previous clip",
                        onClick = onPrevClip,
                        containerColor = Color.Transparent,
                        tint = stageFg,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "fullscreen_prev_clip"
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Surface(
                        onClick = onTogglePlayPause,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("fullscreen_play_pause")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    StudioIconButton(
                        icon = Icons.Default.SkipNext,
                        contentDescription = "Next clip",
                        onClick = onNextClip,
                        containerColor = Color.Transparent,
                        tint = stageFg,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "fullscreen_next_clip"
                    )
                }
            }
        }
    }
}

private fun formatClockUs(us: Long): String {
    val totalSec = (us / 1_000_000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}
