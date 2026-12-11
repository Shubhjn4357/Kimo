package com.kimo.features.studio
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons

import androidx.annotation.OptIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.kimo.design.components.StudioMorphingPlayPauseIcon
import com.kimo.design.components.StudioOdometerText
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSlider
import com.kimo.design.components.kimoPressScale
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
    onActionBringForward: (() -> Unit)? = null,
    onActionSendBack: (() -> Unit)? = null,
    keyframeButtonState: KeyframeButtonState = if (hasKeyframeAtPlayhead) {
        KeyframeButtonState.KEYFRAME_AT_CURRENT_TIME
    } else {
        KeyframeButtonState.NO_KEYFRAME
    },
    selectedLabel: String? = null,
    onDismissSelection: (() -> Unit)? = null,
    isCompoundClip: Boolean = false,
    onActionEnterCompound: (() -> Unit)? = null,
    onActionUngroupCompound: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val kfActionIcon = when (keyframeButtonState) {
        KeyframeButtonState.NO_KEYFRAME -> AppIcons.Add
        KeyframeButtonState.KEYFRAME_AT_CURRENT_TIME -> AppIcons.RemoveCircle
        KeyframeButtonState.KEYFRAME_EXISTS_ELSEWHERE -> EditorIcons.KeyframeFilled
    }
    val kfActionLabel = when (keyframeButtonState) {
        KeyframeButtonState.NO_KEYFRAME -> "Key"
        KeyframeButtonState.KEYFRAME_AT_CURRENT_TIME -> "Del ◆"
        KeyframeButtonState.KEYFRAME_EXISTS_ELSEWHERE -> "+ ◆"
    }
    val layerArrangeActions = buildList {
        if (onActionBringForward != null) {
            add(
                FloatingToolbarAction(
                    id = "layer_up",
                    label = "Front",
                    icon = AppIcons.ArrowUp,
                    testTag = "floating_toolbar_layer_up",
                    onClick = onActionBringForward
                )
            )
        }
        if (onActionSendBack != null) {
            add(
                FloatingToolbarAction(
                    id = "layer_down",
                    label = "Back",
                    icon = AppIcons.ArrowDown,
                    testTag = "floating_toolbar_layer_down",
                    onClick = onActionSendBack
                )
            )
        }
    }
    // Streamlined, clutter-free quick actions (3-4 essentials max; full tools live cleanly in bottom bar)
    val actions: List<FloatingToolbarAction> = when (trackType) {
        TrackType.VIDEO, TrackType.IMAGE, TrackType.OVERLAY, TrackType.STICKER, TrackType.GRAPHIC, TrackType.EFFECT, TrackType.ADJUSTMENT -> buildList {
            if (isCompoundClip && onActionEnterCompound != null) {
                add(
                    FloatingToolbarAction(
                        id = "enter_compound",
                        label = "Open",
                        icon = EditorIcons.Layers,
                        isActive = true,
                        testTag = "floating_toolbar_enter_compound",
                        onClick = onActionEnterCompound
                    )
                )
            }
            if (isCompoundClip && onActionUngroupCompound != null) {
                add(
                    FloatingToolbarAction(
                        id = "ungroup_compound",
                        label = "Ungroup",
                        icon = AppIcons.Swap,
                        testTag = "floating_toolbar_ungroup_compound",
                        onClick = onActionUngroupCompound
                    )
                )
            }
            if (!isCompoundClip) {
                add(
                    FloatingToolbarAction(
                        id = "replace",
                        label = "Replace",
                        icon = AppIcons.Swap,
                        testTag = "floating_toolbar_replace",
                        onClick = onActionReplace
                    )
                )
            }
            add(
                FloatingToolbarAction(
                    id = "duplicate",
                    label = "Copy",
                    icon = AppIcons.Copy,
                    testTag = "floating_toolbar_duplicate",
                    onClick = onActionDuplicate
                )
            )
            add(
                FloatingToolbarAction(
                    id = "lock",
                    label = if (isTrackLocked) "Unlock" else "Lock",
                    icon = if (isTrackLocked) EditorIcons.Lock else EditorIcons.LockOpen,
                    isActive = isTrackLocked,
                    testTag = "floating_toolbar_lock",
                    onClick = onActionToggleLock
                )
            )
            add(
                FloatingToolbarAction(
                    id = "delete",
                    label = "Delete",
                    icon = AppIcons.Delete,
                    isDestructive = true,
                    testTag = "floating_toolbar_delete",
                    onClick = onActionDelete
                )
            )
        }
        TrackType.TEXT, TrackType.SUBTITLE -> listOf(
            FloatingToolbarAction(
                id = "edit",
                label = "Edit",
                icon = AppIcons.Edit,
                testTag = "floating_toolbar_text_edit",
                onClick = onActionEditText
            ),
            FloatingToolbarAction(
                id = "style",
                label = "Style",
                icon = EditorIcons.TextStyle,
                testTag = "floating_toolbar_text_style",
                onClick = onActionStyleText
            ),
            FloatingToolbarAction(
                id = "duplicate",
                label = "Copy",
                icon = AppIcons.Copy,
                testTag = "floating_toolbar_duplicate",
                onClick = onActionDuplicate
            ),
            FloatingToolbarAction(
                id = "delete",
                label = "Delete",
                icon = AppIcons.Delete,
                isDestructive = true,
                testTag = "floating_toolbar_delete",
                onClick = onActionDelete
            )
        )
        TrackType.AUDIO, TrackType.MUSIC, TrackType.VOICEOVER, TrackType.SFX -> listOf(
            FloatingToolbarAction(
                id = "volume",
                label = "Sound",
                icon = AudioIcons.VolumeOn,
                testTag = "floating_toolbar_audio_volume",
                onClick = onActionAudioVolume
            ),
            FloatingToolbarAction(
                id = "denoise",
                label = "Clean Voice",
                icon = AudioIcons.Waveform,
                testTag = "floating_toolbar_audio_denoise",
                onClick = onActionAudioDenoise
            ),
            FloatingToolbarAction(
                id = "duplicate",
                label = "Copy",
                icon = AppIcons.Copy,
                testTag = "floating_toolbar_duplicate",
                onClick = onActionDuplicate
            ),
            FloatingToolbarAction(
                id = "delete",
                label = "Delete",
                icon = AppIcons.Delete,
                isDestructive = true,
                testTag = "floating_toolbar_delete",
                onClick = onActionDelete
            )
        )
    }

    // Borderless, ultra-clean inline micro-bar (no heavy popup card or noisy option list)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Transparent)
            .testTag("studio_canvas_floating_toolbar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onDismissSelection != null) {
                Surface(
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onDismissSelection()
                    },
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 44.dp, minHeight = 32.dp)
                        .testTag("floating_toolbar_unselect")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = AppIcons.Close,
                            contentDescription = "Unselect clip",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = selectedLabel?.take(9)?.ifBlank { "Done" } ?: "Done",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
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
                    shape = RoundedCornerShape(8.dp),
                    color = bgColor,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 44.dp, minHeight = 32.dp)
                        .testTag(action.testTag)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                    ) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            Icon(
                                imageVector = action.icon,
                                contentDescription = action.label,
                                tint = tint,
                                modifier = Modifier.size(14.dp)
                            )
                            if (action.showIndicatorDot) {
                                Box(
                                    modifier = Modifier
                                        .size(4.5.dp)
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
    showMoreMenu: Boolean,
    hapticsEnabled: Boolean,
    playheadUs: Long = 0L,
    totalDurationUs: Long = 0L,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onPrevClip: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNextClip: () -> Unit,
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
    showSafeZoneOverlay: Boolean = false,
    onToggleSafeZoneOverlay: () -> Unit = {},
    showKeyframeButton: Boolean = false,
    keyframeButtonState: KeyframeButtonState = KeyframeButtonState.NO_KEYFRAME,
    keyframeCount: Int = 0,
    onToggleKeyframe: () -> Unit = {},
    onOpenKeyframeCurves: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val undoWhipRot = remember { Animatable(0f) }
    val redoWhipRot = remember { Animatable(0f) }
    val playInteraction = remember { MutableInteractionSource() }
    // Minimalist Instagram Edits-style flat transport strip (zero borders/chrome):
    // LEFT: Crisp white Morphing Play/Pause + Stack Layer icon
    // CENTER: Stacked 00:00 / 00:28 timecode aligned right above the vertical playhead
    // RIGHT: Borderless Undo (CCW whip) + Redo (CW whip) + More menu
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .padding(horizontal = 8.dp)
            .testTag("studio_transport_bar"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // LEFT: Clean borderless Morphing Play/Pause + Stack/Layers icon
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .kimoPressScale(playInteraction, pressedScale = 0.88f)
                    .minimumInteractiveComponentSize()
                    .size(44.dp)
                    .clip(CircleShape)
                    .semantics {
                        contentDescription = if (isPlaying) "Pause" else "Play"
                    }
                    .clickable(
                        interactionSource = playInteraction,
                        indication = androidx.compose.material3.ripple(bounded = true, color = Color.White),
                        onClick = {
                            KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                            onTogglePlayPause()
                        }
                    )
                    .testTag("studio_play_pause_button")
            ) {
                StudioMorphingPlayPauseIcon(
                    isPlaying = isPlaying,
                    tint = Color.White,
                    modifier = Modifier.size(21.dp)
                )
            }
            StudioIconButton(
                icon = EditorIcons.Layers,
                contentDescription = "Stack media layer on top",
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onStackMediaLayer()
                },
                containerColor = Color.Transparent,
                tint = Color.White.copy(alpha = 0.88f),
                hapticsEnabled = hapticsEnabled,
                testTag = "timeline_add_stack_layer"
            )
            StudioIconButton(
                icon = EditorIcons.SafeZone,
                contentDescription = if (showSafeZoneOverlay) "Hide Reels safe zone guides" else "Show Reels safe zone guides",
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onToggleSafeZoneOverlay()
                },
                containerColor = Color.Transparent,
                tint = if (showSafeZoneOverlay) Color(0xFFEF232C) else Color.White.copy(alpha = 0.76f),
                hapticsEnabled = hapticsEnabled,
                testTag = "studio_safe_zone_toggle"
            )
        }

        // CENTER: Crisp two-line stacked odometer timecode aligned over the center playhead
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.testTag("studio_transport_timecode")
        ) {
            StudioOdometerText(
                text = formatClockUs(playheadUs),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            )
            Text(
                text = formatClockUs(totalDurationUs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                maxLines = 1
            )
        }

        // RIGHT: Easy 1-tap Keyframe Pin (when a clip is selected) + Undo/Redo + More
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showKeyframeButton) {
                val isPinnedHere = keyframeButtonState == KeyframeButtonState.KEYFRAME_AT_CURRENT_TIME
                val hasKeys = keyframeCount > 0 || keyframeButtonState != KeyframeButtonState.NO_KEYFRAME
                val pinTint = when {
                    isPinnedHere -> Color(0xFFFFC107)
                    hasKeys -> Color(0xFFFFE082)
                    else -> Color.White.copy(alpha = 0.86f)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (isPinnedHere) Color(0xFFFFC107).copy(alpha = 0.20f)
                            else Color.White.copy(alpha = 0.08f)
                        )
                        .clickable {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onToggleKeyframe()
                        }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                        .testTag("studio_transport_keyframe_btn")
                ) {
                    Text(
                        text = if (isPinnedHere) "◆" else "◇",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = pinTint
                    )
                    Text(
                        text = when {
                            isPinnedHere -> "Pinned"
                            keyframeCount > 0 -> "Pin ($keyframeCount)"
                            else -> "Pin"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = pinTint,
                        maxLines = 1
                    )
                }
                if (keyframeCount > 0) {
                    Text(
                        text = "Curve",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF90CAF9),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onOpenKeyframeCurves()
                            }
                            .padding(horizontal = 6.dp, vertical = 5.dp)
                            .testTag("studio_transport_keyframe_curve_btn")
                    )
                }
            }
            StudioIconButton(
                icon = EditorIcons.Undo,
                contentDescription = stringResource(R.string.studio_undo),
                enabled = canUndo,
                iconRotation = undoWhipRot.value,
                onClick = {
                    scope.launch {
                        undoWhipRot.snapTo(-35f)
                        undoWhipRot.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium)
                        )
                    }
                    onUndo()
                },
                containerColor = Color.Transparent,
                tint = if (canUndo) Color.White else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f),
                hapticsEnabled = hapticsEnabled,
                testTag = "studio_undo_button"
            )
            StudioIconButton(
                icon = EditorIcons.Redo,
                contentDescription = "Redo",
                enabled = canRedo,
                iconRotation = redoWhipRot.value,
                onClick = {
                    scope.launch {
                        redoWhipRot.snapTo(35f)
                        redoWhipRot.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium)
                        )
                    }
                    onRedo()
                },
                containerColor = Color.Transparent,
                tint = if (canRedo) Color.White else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f),
                hapticsEnabled = hapticsEnabled,
                testTag = "studio_redo_button"
            )
            Box {
                StudioIconButton(
                    icon = AppIcons.More,
                    contentDescription = "More studio actions",
                    onClick = { onSetShowMoreMenu(true) },
                    containerColor = Color.Transparent,
                    tint = Color.White.copy(alpha = 0.78f),
                    hapticsEnabled = hapticsEnabled,
                    testTag = "studio_more_menu_button"
                )
                DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { onSetShowMoreMenu(false) }
                ) {
                    DropdownMenuItem(
                        text = { Text(if (isFullscreenPreview) "Exit Fullscreen" else "Fullscreen Preview") },
                        leadingIcon = { Icon(if (isFullscreenPreview) EditorIcons.FullscreenExit else EditorIcons.Fullscreen, contentDescription = null) },
                        onClick = {
                            onSetShowMoreMenu(false)
                            onToggleFullscreen()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(if (showSafeZoneOverlay) "Hide Reels Safe Zones" else "Show Reels Safe Zones") },
                        leadingIcon = { Icon(EditorIcons.SafeZone, contentDescription = null) },
                        onClick = {
                            onSetShowMoreMenu(false)
                            onToggleSafeZoneOverlay()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Previous Clip") },
                        leadingIcon = { Icon(EditorIcons.SkipPrevious, contentDescription = null) },
                        onClick = {
                            onSetShowMoreMenu(false)
                            onPrevClip()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Next Clip") },
                        leadingIcon = { Icon(EditorIcons.SkipNext, contentDescription = null) },
                        onClick = {
                            onSetShowMoreMenu(false)
                            onNextClip()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Add Media Inline") },
                        leadingIcon = { Icon(MediaIcons.Gallery, contentDescription = null) },
                        onClick = {
                            onSetShowMoreMenu(false)
                            onAddMediaInline()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Stack Media Layer on Top") },
                        leadingIcon = { Icon(EditorIcons.Layers, contentDescription = null) },
                        onClick = {
                            onSetShowMoreMenu(false)
                            onStackMediaLayer()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.studio_ai_analyze_title)) },
                        leadingIcon = { Icon(AppIcons.Sparkle, contentDescription = null) },
                        onClick = {
                            onSetShowMoreMenu(false)
                            onOpenAiAnalyze()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.studio_subtitles_title)) },
                        leadingIcon = { Icon(EditorIcons.Subtitles, contentDescription = null) },
                        onClick = {
                            onSetShowMoreMenu(false)
                            onOpenSubtitles()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Remove Filler Words") },
                        leadingIcon = { Icon(EditorIcons.Effects, contentDescription = null) },
                        onClick = {
                            onSetShowMoreMenu(false)
                            onOpenFillerRemoval()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Sound & SFX Library") },
                        leadingIcon = { Icon(AudioIcons.MusicNote, contentDescription = null) },
                        onClick = {
                            onSetShowMoreMenu(false)
                            onOpenSoundLibrary()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.studio_brand_kit)) },
                        leadingIcon = { Icon(EditorIcons.ColorPalette, contentDescription = null) },
                        onClick = {
                            onSetShowMoreMenu(false)
                            onOpenBrandKit()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Thumbnail & Cover Studio") },
                        leadingIcon = { Icon(MediaIcons.Image, contentDescription = null) },
                        onClick = {
                            onSetShowMoreMenu(false)
                            onOpenThumbnailStudio()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Edit History") },
                        leadingIcon = { Icon(AppIcons.History, contentDescription = null) },
                        onClick = {
                            onSetShowMoreMenu(false)
                            onOpenEditHistory()
                        }
                    )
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
    onScrubToUs: (Long) -> Unit = onSeekToUs,
    onScrubEnd: (Long) -> Unit = onSeekToUs,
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
            isPlaying = isPlaying,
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
                        imageVector = EditorIcons.FullscreenExit,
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
                leadingIcon = MediaIcons.FilmSlate,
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
                StudioSlider(
                    label = "",
                    valueText = "",
                    value = playheadUs.toFloat().coerceIn(0f, totalDurationUs.toFloat()),
                    onValueChange = { pos -> onScrubToUs(pos.toLong()) },
                    onValueChangeFinished = { onScrubEnd(playheadUs) },
                    valueRange = 0f..totalDurationUs.toFloat().coerceAtLeast(1f),
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    inactiveColor = stageFg.copy(alpha = 0.24f),
                    testTag = "fullscreen_scrub_slider"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudioIconButton(
                        icon = EditorIcons.SkipPrevious,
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
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.semantics {
                                contentDescription = if (isPlaying) "Pause" else "Play"
                            }
                        ) {
                            StudioMorphingPlayPauseIcon(
                                isPlaying = isPlaying,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    StudioIconButton(
                        icon = EditorIcons.SkipNext,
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

internal const val TIMELINE_COLLAPSED_FRACTION = 0.0f
internal const val TIMELINE_MIN_OPEN_FRACTION = 0.18f
internal const val TIMELINE_DEFAULT_FRACTION = 0.46f
internal const val TIMELINE_MAX_FRACTION = 0.70f

/**
 * Snaps a dragged canvas/timeline split fraction cleanly to hidden (0f) when dragged below 14%,
 * otherwise keeps the user's exact height clamped within [TIMELINE_MIN_OPEN_FRACTION..TIMELINE_MAX_FRACTION].
 */
internal fun snapTimelineHeightFraction(rawFraction: Float): Float = when {
    rawFraction < 0.14f -> TIMELINE_COLLAPSED_FRACTION
    else -> rawFraction.coerceIn(TIMELINE_MIN_OPEN_FRACTION, TIMELINE_MAX_FRACTION)
}

/**
 * Tactile horizontal drag handle docked directly between the Preview Canvas and Timeline.
 * - Drag DOWN past 14% -> smoothly collapses/hides the timeline so canvas fills the screen.
 * - Drag UP -> smoothly expands the timeline up to 70% of the workspace height.
 * - Tap when hidden -> restores the timeline cleanly to 46%.
 * - Double-tap when open -> toggles between balanced (46%) and expanded (70%).
 */
@Composable
fun StudioTimelineResizeHandle(
    workspaceHeightPx: Float,
    currentFraction: Float,
    hapticsEnabled: Boolean,
    onFractionChange: (Float) -> Unit,
    onCommitFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "studio_timeline_resize_handle"
) {
    val view = LocalView.current
    val latestFraction = androidx.compose.runtime.rememberUpdatedState(currentFraction)
    val latestOnFractionChange = androidx.compose.runtime.rememberUpdatedState(onFractionChange)
    val latestOnCommitFraction = androidx.compose.runtime.rememberUpdatedState(onCommitFraction)
    val isHidden = currentFraction <= 0.01f
    var isDraggingHandle by remember { mutableStateOf(false) }
    val pillWidth by animateDpAsState(
        targetValue = if (isDraggingHandle) 72.dp else 44.dp,
        animationSpec = spring(dampingRatio = 0.70f, stiffness = Spring.StiffnessMedium),
        label = "resize_pill_width"
    )
    val pillColor by animateColorAsState(
        targetValue = when {
            isDraggingHandle -> MaterialTheme.colorScheme.primary
            isHidden -> Color.White.copy(alpha = 0.56f)
            else -> Color.White.copy(alpha = 0.42f)
        },
        label = "resize_pill_color"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .background(Color(0xFF101319))
            .border(
                width = 0.8.dp,
                color = when {
                    isDraggingHandle -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    isHidden -> Color.White.copy(alpha = 0.16f)
                    else -> Color.White.copy(alpha = 0.08f)
                },
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
            )
            .semantics {
                contentDescription = if (isHidden) "Show timeline" else "Drag to resize or hide timeline"
            }
            .pointerInput(workspaceHeightPx) {
                val safeHeight = workspaceHeightPx.coerceAtLeast(240f)
                var workingFraction = latestFraction.value
                var lastDragDeltaY = 0f
                var crossedHiddenDetent = workingFraction <= 0.01f
                detectVerticalDragGestures(
                    onDragStart = {
                        isDraggingHandle = true
                        workingFraction = latestFraction.value
                        lastDragDeltaY = 0f
                        crossedHiddenDetent = workingFraction <= 0.01f
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        lastDragDeltaY = dragAmount
                        val deltaFraction = -dragAmount / safeHeight
                        workingFraction = (workingFraction + deltaFraction)
                            .coerceIn(TIMELINE_COLLAPSED_FRACTION, TIMELINE_MAX_FRACTION)
                        val nowNearHidden = workingFraction < 0.14f
                        if (nowNearHidden != crossedHiddenDetent) {
                            crossedHiddenDetent = nowNearHidden
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                        }
                        latestOnFractionChange.value(workingFraction)
                    },
                    onDragEnd = {
                        isDraggingHandle = false
                        val momentumBoost = when {
                            lastDragDeltaY > 14f -> -0.10f
                            lastDragDeltaY < -14f -> 0.10f
                            else -> 0f
                        }
                        val snapped = snapTimelineHeightFraction(
                            (workingFraction + momentumBoost).coerceIn(TIMELINE_COLLAPSED_FRACTION, TIMELINE_MAX_FRACTION)
                        )
                        latestOnFractionChange.value(snapped)
                        latestOnCommitFraction.value(snapped)
                    },
                    onDragCancel = {
                        isDraggingHandle = false
                        val snapped = snapTimelineHeightFraction(workingFraction)
                        latestOnFractionChange.value(snapped)
                        latestOnCommitFraction.value(snapped)
                    }
                )
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        if (latestFraction.value <= 0.01f) {
                            latestOnFractionChange.value(TIMELINE_DEFAULT_FRACTION)
                            latestOnCommitFraction.value(TIMELINE_DEFAULT_FRACTION)
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                        }
                    },
                    onDoubleTap = {
                        val next = if (kotlin.math.abs(latestFraction.value - TIMELINE_DEFAULT_FRACTION) > 0.04f) {
                            TIMELINE_DEFAULT_FRACTION
                        } else {
                            TIMELINE_MAX_FRACTION
                        }
                        latestOnFractionChange.value(next)
                        latestOnCommitFraction.value(next)
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                    }
                )
            }
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(pillWidth)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(pillColor)
            )
            if (isHidden) {
                Text(
                    text = "Timeline",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1
                )
            }
        }
    }
}

