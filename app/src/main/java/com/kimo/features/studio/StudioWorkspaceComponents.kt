package com.kimo.features.studio
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons

import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import com.kimo.design.components.LocalStudioBorderless
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
                        .minimumInteractiveComponentSize()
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
                        .minimumInteractiveComponentSize()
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
    onOpenCopilot: () -> Unit = {},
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
    workspaceHeightPx: Float = 0f,
    timelineHeightFraction: Float = TIMELINE_DEFAULT_FRACTION,
    onTimelineHeightFractionChange: ((Float) -> Unit)? = null,
    onCommitTimelineHeightFraction: ((Float) -> Unit)? = null,
    onSeekToUs: ((Long) -> Unit)? = null,
    leadingExtraAction: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val undoWhipRot = remember { Animatable(0f) }
    val redoWhipRot = remember { Animatable(0f) }
    val playInteraction = remember { MutableInteractionSource() }

    val latestFraction = androidx.compose.runtime.rememberUpdatedState(timelineHeightFraction)
    val latestOnFractionChange = androidx.compose.runtime.rememberUpdatedState(onTimelineHeightFractionChange)
    val latestOnCommitFraction = androidx.compose.runtime.rememberUpdatedState(onCommitTimelineHeightFraction)
    val latestTotalDurationUs = androidx.compose.runtime.rememberUpdatedState(totalDurationUs)
    val latestOnSeekToUs = androidx.compose.runtime.rememberUpdatedState(onSeekToUs)
    val isTimelineHidden = timelineHeightFraction <= 0.01f
    val progressFrac = if (totalDurationUs > 0L) {
        (playheadUs.toDouble() / totalDurationUs.toDouble()).toFloat().coerceIn(0f, 1f)
    } else 0f

    val resizeEnabled = workspaceHeightPx > 0f && onTimelineHeightFractionChange != null && onCommitTimelineHeightFraction != null

    val dividerModifier = if (resizeEnabled) {
        modifier
            .fillMaxWidth()
            .pointerInput(workspaceHeightPx) {
                val safeHeight = workspaceHeightPx.coerceAtLeast(240f)
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var activeAxis = 0 // 0=undecided, 1=vertical video/timeline split drag, 2=horizontal seek
                    var totalDx = 0f
                    var totalDy = 0f
                    var workingFraction = latestFraction.value
                    var lastDragDeltaY = 0f
                    var crossedHiddenDetent = workingFraction <= 0.01f
                    var prevPos = down.position

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            if (activeAxis == 1) {
                                val momentumBoost = when {
                                    lastDragDeltaY > 14f -> -0.10f
                                    lastDragDeltaY < -14f -> 0.10f
                                    else -> 0f
                                }
                                val snapped = snapTimelineHeightFraction(
                                    (workingFraction + momentumBoost).coerceIn(TIMELINE_COLLAPSED_FRACTION, TIMELINE_MAX_FRACTION)
                                )
                                latestOnFractionChange.value?.invoke(snapped)
                                latestOnCommitFraction.value?.invoke(snapped)
                            }
                            break
                        }

                        val delta = change.position - prevPos
                        prevPos = change.position
                        if (activeAxis == 0) {
                            totalDx += delta.x
                            totalDy += delta.y
                            val canHorizontalScrub = latestOnSeekToUs.value != null && latestTotalDurationUs.value > 0L
                            if (kotlin.math.abs(totalDy) > slop && kotlin.math.abs(totalDy) >= kotlin.math.abs(totalDx)) {
                                activeAxis = 1
                                workingFraction = latestFraction.value
                                crossedHiddenDetent = workingFraction <= 0.01f
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                            } else if (canHorizontalScrub && kotlin.math.abs(totalDx) > slop * 1.4f) {
                                activeAxis = 2
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                            }
                        }

                        if (activeAxis == 1) {
                            change.consume()
                            lastDragDeltaY = delta.y
                            val deltaFraction = -delta.y / safeHeight
                            workingFraction = (workingFraction + deltaFraction)
                                .coerceIn(TIMELINE_COLLAPSED_FRACTION, TIMELINE_MAX_FRACTION)
                            val nowNearHidden = workingFraction < 0.14f
                            if (nowNearHidden != crossedHiddenDetent) {
                                crossedHiddenDetent = nowNearHidden
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                            }
                            latestOnFractionChange.value?.invoke(workingFraction)
                        } else if (activeAxis == 2) {
                            change.consume()
                            val widthPx = size.width.toFloat().coerceAtLeast(1f)
                            val frac = (change.position.x / widthPx).coerceIn(0f, 1f)
                            val targetUs = (frac * latestTotalDurationUs.value.toDouble()).toLong()
                            latestOnSeekToUs.value?.invoke(targetUs)
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        val next = if (kotlin.math.abs(latestFraction.value - TIMELINE_DEFAULT_FRACTION) > 0.04f) {
                            TIMELINE_DEFAULT_FRACTION
                        } else {
                            TIMELINE_MAX_FRACTION
                        }
                        latestOnFractionChange.value?.invoke(next)
                        latestOnCommitFraction.value?.invoke(next)
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                    }
                )
            }
            .testTag("studio_video_timeline_divider")
    } else {
        modifier.fillMaxWidth()
    }

    // Minimalist integrated Edits-style transport bar — NO bulky handle bar, NO duplicate ruler overlay:
    // Dragging vertically anywhere on this divider moves the video height smoothly.
    Column(modifier = dividerModifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(horizontal = 8.dp)
                .testTag("studio_transport_bar")
        ) {
            // LEFT: Morphing Play/Pause + Stack/Layers icon
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.align(Alignment.CenterStart)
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
                        tint = MaterialTheme.colorScheme.onBackground,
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
                    tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.88f),
                    hapticsEnabled = hapticsEnabled,
                    testTag = "timeline_add_stack_layer"
                )
                leadingExtraAction?.invoke()
            }

            // CENTER: Clean stacked timecode centered independently so left/right controls never collide
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.Center)
                    .testTag("studio_transport_timecode")
            ) {
                StudioOdometerText(
                    text = formatClockUs(playheadUs),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = formatClockUs(totalDurationUs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    maxLines = 1
                )
            }

            // RIGHT: Optional restore-timeline pill when collapsed + Undo/Redo + More menu
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.align(Alignment.CenterEnd)
            ) {
                if (isTimelineHidden && resizeEnabled) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f))
                            .clickable {
                                latestOnFractionChange.value?.invoke(TIMELINE_DEFAULT_FRACTION)
                                latestOnCommitFraction.value?.invoke(TIMELINE_DEFAULT_FRACTION)
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .testTag("studio_restore_timeline_pill")
                    ) {
                        Text(
                            text = "Timeline",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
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
                    tint = if (canUndo) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f),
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
                    tint = if (canRedo) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f),
                    hapticsEnabled = hapticsEnabled,
                    testTag = "studio_redo_button"
                )
                Box {
                    StudioIconButton(
                        icon = AppIcons.More,
                        contentDescription = "More studio actions",
                        onClick = { onSetShowMoreMenu(true) },
                        containerColor = Color.Transparent,
                        tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.78f),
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
                        if (showKeyframeButton) {
                            val isPinnedHere = keyframeButtonState == KeyframeButtonState.KEYFRAME_AT_CURRENT_TIME
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        when {
                                            isPinnedHere -> "Remove Keyframe Here"
                                            keyframeCount > 0 -> "Add Keyframe ($keyframeCount)"
                                            else -> "Add Keyframe"
                                        }
                                    )
                                },
                                leadingIcon = { Icon(EditorIcons.KeyframeFilled, contentDescription = null) },
                                onClick = {
                                    onSetShowMoreMenu(false)
                                    onToggleKeyframe()
                                }
                            )
                            if (keyframeCount > 0) {
                                DropdownMenuItem(
                                    text = { Text("Keyframe Curves") },
                                    leadingIcon = { Icon(EditorIcons.Speed, contentDescription = null) },
                                    onClick = {
                                        onSetShowMoreMenu(false)
                                        onOpenKeyframeCurves()
                                    }
                                )
                            }
                        }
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
                            text = { Text(stringResource(R.string.studio_copilot_title)) },
                            leadingIcon = { Icon(AppIcons.Sparkle, contentDescription = null) },
                            onClick = {
                                onSetShowMoreMenu(false)
                                onOpenCopilot()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.studio_ai_analyze_title)) },
                            leadingIcon = { Icon(EditorIcons.Effects, contentDescription = null) },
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

        // Sleek integrated 1.5dp progress seam between video stage & timeline (zero duplicate ruler/numbers)
        val seamTrackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f)
        val seamFillColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.72f)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
        ) {
            drawLine(
                color = seamTrackColor,
                start = Offset(0f, size.height * 0.5f),
                end = Offset(size.width, size.height * 0.5f),
                strokeWidth = 1.5f
            )
            if (totalDurationUs > 0L) {
                val px = (progressFrac * size.width).coerceIn(0f, size.width)
                drawLine(
                    color = seamFillColor,
                    start = Offset(0f, size.height * 0.5f),
                    end = Offset(px, size.height * 0.5f),
                    strokeWidth = 2f
                )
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
    onExitFullscreen: () -> Unit,
    aiOverlayState: CanvasAiOverlayState = CanvasAiOverlayState(),
    onCancelAiOverlay: () -> Unit = {}
) {
    val stageBg = KimoDesign.colors.mediaStageBackground
    val stageFg = KimoDesign.colors.mediaStageOnSurface
    var showChrome by remember { mutableStateOf(true) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(stageBg)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { showChrome = !showChrome })
            }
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
            aiOverlayState = aiOverlayState,
            onCancelAiOverlay = onCancelAiOverlay,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(
                    top = if (showChrome) 56.dp else 8.dp,
                    bottom = if (showChrome) 118.dp else 8.dp,
                    start = 8.dp,
                    end = 8.dp
                )
        )

        // Top frosted floating bar: Exit Fullscreen + Resolution + Render MP4
        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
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
                    border = if (!LocalStudioBorderless.current) BorderStroke(1.dp, stageFg.copy(alpha = 0.16f)) else null,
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
                    border = if (!LocalStudioBorderless.current) BorderStroke(1.dp, stageFg.copy(alpha = 0.14f)) else null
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
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .defaultMinSize(minHeight = 40.dp),
                    testTag = "fullscreen_render_mp4_button"
                )
            }
        }

        // Bottom frosted transport & scrub bar
        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                color = stageBg.copy(alpha = 0.78f),
                shape = RoundedCornerShape(22.dp),
                border = if (!LocalStudioBorderless.current) BorderStroke(1.dp, stageFg.copy(alpha = 0.16f)) else null,
                modifier = Modifier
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


