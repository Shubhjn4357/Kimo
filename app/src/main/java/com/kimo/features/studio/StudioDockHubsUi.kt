package com.kimo.features.studio

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.core.model.TrackType
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.StudioLiveLedDot
import com.kimo.design.tokens.KimoHaptics

enum class StudioGlobalHub(
    val label: String,
    val icon: ImageVector,
    val testTag: String,
    val tools: Set<StudioToolOption>
) {
    MEDIA(
        label = "Media",
        icon = MediaIcons.Gallery,
        testTag = "hub_media",
        tools = setOf(StudioToolOption.ADD_MEDIA, StudioToolOption.PROPS, StudioToolOption.LAYERS, StudioToolOption.STICKERS)
    ),
    AUDIO(
        label = "Audio",
        icon = AudioIcons.VolumeOn,
        testTag = "hub_audio",
        tools = setOf(StudioToolOption.MUSIC, StudioToolOption.SFX, StudioToolOption.VOICEOVER, StudioToolOption.AUDIO)
    ),
    TEXT(
        label = "Text",
        icon = EditorIcons.Text,
        testTag = "hub_text",
        tools = setOf(StudioToolOption.EDIT_TEXT, StudioToolOption.DEPTH_TEXT, StudioToolOption.SUBTITLES, StudioToolOption.STICKERS, StudioToolOption.DOODLES)
    ),
    EFFECTS(
        label = "Effects",
        icon = AppIcons.Sparkle,
        testTag = "hub_effects",
        tools = setOf(StudioToolOption.LOOKS, StudioToolOption.RESTYLE, StudioToolOption.MOTION, StudioToolOption.TRACKING, StudioToolOption.TRANSITIONS)
    ),
    ADJUST(
        label = "Adjust",
        icon = EditorIcons.Tune,
        testTag = "hub_adjust",
        tools = setOf(StudioToolOption.COLOR, StudioToolOption.CUTOUTS, StudioToolOption.COMPOSITE, StudioToolOption.FRAMES)
    ),
    CANVAS(
        label = "Canvas",
        icon = EditorIcons.AspectRatio,
        testTag = "hub_canvas",
        tools = setOf(StudioToolOption.FORMAT, StudioToolOption.LINKS)
    )
}

internal object StudioDockHierarchy {
    fun resolvePrimaryClipTools(trackType: TrackType, simpleMode: Boolean = false): List<StudioToolOption> {
        val base = when (trackType) {
            TrackType.VIDEO -> listOf(
                StudioToolOption.CUT,
                StudioToolOption.TRANSFORM,
                StudioToolOption.LOOKS,
                StudioToolOption.COLOR,
                StudioToolOption.AUDIO,
                StudioToolOption.MOTION,
                StudioToolOption.TRACKING
            )
            TrackType.IMAGE, TrackType.OVERLAY, TrackType.STICKER, TrackType.GRAPHIC, TrackType.EFFECT, TrackType.ADJUSTMENT -> listOf(
                StudioToolOption.CUT,
                StudioToolOption.TRANSFORM,
                StudioToolOption.CUTOUTS,
                StudioToolOption.COMPOSITE,
                StudioToolOption.MOTION,
                StudioToolOption.COLOR,
                StudioToolOption.TRACKING
            )
            TrackType.TEXT -> listOf(
                StudioToolOption.CUT,
                StudioToolOption.EDIT_TEXT,
                StudioToolOption.DEPTH_TEXT,
                StudioToolOption.TRANSFORM,
                StudioToolOption.MOTION,
                StudioToolOption.TRACKING,
                StudioToolOption.DELETE
            )
            TrackType.SUBTITLE -> listOf(
                StudioToolOption.CUT,
                StudioToolOption.SUBTITLES,
                StudioToolOption.EDIT_TEXT,
                StudioToolOption.DELETE
            )
            TrackType.AUDIO, TrackType.MUSIC, TrackType.VOICEOVER, TrackType.SFX -> listOf(
                StudioToolOption.CUT,
                StudioToolOption.AUDIO,
                StudioToolOption.MUSIC,
                StudioToolOption.SFX,
                StudioToolOption.DELETE
            )
        }
        return if (simpleMode) base.filterNot { it == StudioToolOption.COMPOSITE } else base
    }

    fun resolveOverflowClipTools(trackType: TrackType, simpleMode: Boolean = false): List<StudioToolOption> {
        val primary = resolvePrimaryClipTools(trackType, simpleMode = simpleMode).toSet()
        return StudioContextualTools.resolveTools(trackType, forceGlobalTools = false, simpleMode = simpleMode)
            .filterNot { it in primary || it == StudioToolOption.DELETE }
    }
}

private data class HubSubToolEntry(
    val label: String,
    val icon: ImageVector,
    val testTag: String,
    val toolOption: StudioToolOption? = null,
    val onClick: () -> Unit
)

@Composable
fun StudioSmartBottomDock(
    activeTool: StudioToolOption?,
    selectedTrackType: TrackType?,
    forceGlobalTools: Boolean,
    activeGlobalHub: StudioGlobalHub?,
    isSelectedTrackLocked: Boolean,
    hapticsEnabled: Boolean,
    modifiedTools: Set<StudioToolOption>,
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
    simpleStudioMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isGlobalHubMode = selectedTrackType == null || forceGlobalTools
    if (isGlobalHubMode) {
        StudioGlobalHubDock(
            activeHub = activeGlobalHub,
            activeTool = activeTool,
            selectedTrackType = selectedTrackType,
            hapticsEnabled = hapticsEnabled,
            modifiedTools = modifiedTools,
            onSelectHub = { hub ->
                val next = if (activeGlobalHub == hub && activeTool == null) null else hub
                onActiveGlobalHubChange(next)
            },
            onReturnToClipTools = onToggleGlobalTools,
            onSelectTool = onSelectTool,
            onOpenAddTextDialog = onOpenAddTextDialog,
            onOpenBrandKitDrawer = onOpenBrandKitDrawer,
            simpleStudioMode = simpleStudioMode,
            modifier = modifier
        )
    } else {
        StudioStreamlinedContextualDock(
            selectedTrackType = selectedTrackType,
            activeTool = activeTool,
            isSelectedTrackLocked = isSelectedTrackLocked,
            hapticsEnabled = hapticsEnabled,
            modifiedTools = modifiedTools,
            onSwitchToAllHubs = onToggleGlobalTools,
            onSelectTool = onSelectTool,
            onReplaceSelectedClip = onReplaceSelectedClip,
            onDuplicateSelectedClip = onDuplicateSelectedClip,
            onToggleSelectedTrackLock = onToggleSelectedTrackLock,
            onShiftClipLayerOrder = onShiftClipLayerOrder,
            onQuickSplitAtPlayhead = onQuickSplitAtPlayhead,
            simpleStudioMode = simpleStudioMode,
            modifier = modifier
        )
    }
}

@Composable
private fun StudioGlobalHubDock(
    activeHub: StudioGlobalHub?,
    activeTool: StudioToolOption?,
    selectedTrackType: TrackType?,
    hapticsEnabled: Boolean,
    modifiedTools: Set<StudioToolOption>,
    onSelectHub: (StudioGlobalHub) -> Unit,
    onReturnToClipTools: () -> Unit,
    onSelectTool: (StudioToolOption) -> Unit,
    onOpenAddTextDialog: () -> Unit,
    onOpenBrandKitDrawer: () -> Unit,
    simpleStudioMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val subEntries = remember(activeHub, selectedTrackType, simpleStudioMode) {
        val raw = when (activeHub) {
            StudioGlobalHub.MEDIA -> listOf(
                HubSubToolEntry("Add Media", MediaIcons.Gallery, "hub_sub_add_media", StudioToolOption.ADD_MEDIA) {
                    onSelectTool(StudioToolOption.ADD_MEDIA)
                },
                HubSubToolEntry("Layers", EditorIcons.Layers, "hub_sub_layers", StudioToolOption.LAYERS) {
                    onSelectTool(StudioToolOption.LAYERS)
                },
                HubSubToolEntry("Stickers", MediaIcons.Sticker, "hub_sub_stickers", StudioToolOption.STICKERS) {
                    onSelectTool(StudioToolOption.STICKERS)
                }
            )
            StudioGlobalHub.AUDIO -> listOf(
                HubSubToolEntry("Music", AudioIcons.MusicNote, "hub_sub_music", StudioToolOption.MUSIC) {
                    onSelectTool(StudioToolOption.MUSIC)
                },
                HubSubToolEntry("SFX", AudioIcons.Waveform, "hub_sub_sfx", StudioToolOption.SFX) {
                    onSelectTool(StudioToolOption.SFX)
                },
                HubSubToolEntry("Voiceover", AudioIcons.Voiceover, "hub_sub_voiceover", StudioToolOption.VOICEOVER) {
                    onSelectTool(StudioToolOption.VOICEOVER)
                },
                HubSubToolEntry("Sound Clean", AudioIcons.VolumeOn, "hub_sub_sound_clean", StudioToolOption.AUDIO) {
                    onSelectTool(StudioToolOption.AUDIO)
                }
            )
            StudioGlobalHub.TEXT -> listOf(
                HubSubToolEntry("Add Text", EditorIcons.Text, "hub_sub_add_text", StudioToolOption.EDIT_TEXT) {
                    if (selectedTrackType == TrackType.TEXT) {
                        onSelectTool(StudioToolOption.EDIT_TEXT)
                    } else {
                        onOpenAddTextDialog()
                    }
                },
                HubSubToolEntry("Depth Text", EditorIcons.Layers, "hub_sub_depth_text", StudioToolOption.DEPTH_TEXT) {
                    onSelectTool(StudioToolOption.DEPTH_TEXT)
                },
                HubSubToolEntry("Props & B-Roll", MediaIcons.Sticker, "hub_sub_props", StudioToolOption.PROPS) {
                    onSelectTool(StudioToolOption.PROPS)
                },
                HubSubToolEntry("Auto Captions", EditorIcons.Subtitles, "hub_sub_captions", StudioToolOption.SUBTITLES) {
                    onSelectTool(StudioToolOption.SUBTITLES)
                },
                HubSubToolEntry("Stickers", MediaIcons.Sticker, "hub_sub_text_stickers", StudioToolOption.STICKERS) {
                    onSelectTool(StudioToolOption.STICKERS)
                },
                HubSubToolEntry("Draw", EditorIcons.Doodle, "hub_sub_draw", StudioToolOption.DOODLES) {
                    onSelectTool(StudioToolOption.DOODLES)
                }
            )
            StudioGlobalHub.EFFECTS -> listOf(
                HubSubToolEntry("Filters", EditorIcons.ColorPalette, "hub_sub_filters", StudioToolOption.LOOKS) {
                    onSelectTool(StudioToolOption.LOOKS)
                },
                HubSubToolEntry("Style FX", AppIcons.Sparkle, "hub_sub_style_fx", StudioToolOption.RESTYLE) {
                    onSelectTool(StudioToolOption.RESTYLE)
                },
                HubSubToolEntry("Animate", EditorIcons.Motion, "hub_sub_animate", StudioToolOption.MOTION) {
                    onSelectTool(StudioToolOption.MOTION)
                },
                HubSubToolEntry("Track", EditorIcons.Cutout, "hub_sub_tracking", StudioToolOption.TRACKING) {
                    onSelectTool(StudioToolOption.TRACKING)
                },
                HubSubToolEntry("Blend", AppIcons.Swap, "hub_sub_transitions", StudioToolOption.TRANSITIONS) {
                    onSelectTool(StudioToolOption.TRANSITIONS)
                }
            )
            StudioGlobalHub.ADJUST -> listOf(
                HubSubToolEntry("Color", EditorIcons.Tune, "hub_sub_color", StudioToolOption.COLOR) {
                    onSelectTool(StudioToolOption.COLOR)
                },
                HubSubToolEntry("Cutout", EditorIcons.Cutout, "hub_sub_cutout", StudioToolOption.CUTOUTS) {
                    onSelectTool(StudioToolOption.CUTOUTS)
                },
                HubSubToolEntry("Composite", EditorIcons.Layers, "hub_sub_composite", StudioToolOption.COMPOSITE) {
                    onSelectTool(StudioToolOption.COMPOSITE)
                },
                HubSubToolEntry("Frames", CameraIcons.Frames, "hub_sub_frames", StudioToolOption.FRAMES) {
                    onSelectTool(StudioToolOption.FRAMES)
                }
            )
            StudioGlobalHub.CANVAS -> listOf(
                HubSubToolEntry("Aspect & Fill", EditorIcons.AspectRatio, "hub_sub_aspect", StudioToolOption.FORMAT) {
                    onSelectTool(StudioToolOption.FORMAT)
                },
                HubSubToolEntry("Auto-Reframe", EditorIcons.FocusCenter, "hub_sub_reframe", StudioToolOption.FORMAT) {
                    onSelectTool(StudioToolOption.FORMAT)
                },
                HubSubToolEntry("Links", AppIcons.Link, "hub_sub_links", StudioToolOption.LINKS) {
                    onSelectTool(StudioToolOption.LINKS)
                },
                HubSubToolEntry("Brand Kit", AppIcons.Verified, "hub_sub_brand_kit", null) {
                    onOpenBrandKitDrawer()
                }
            )
            null -> emptyList()
        }
        if (simpleStudioMode) {
            val hidden = setOf(
                StudioToolOption.LAYERS,
                StudioToolOption.DOODLES,
                StudioToolOption.COMPOSITE,
                StudioToolOption.LINKS
            )
            raw.filterNot { it.toolOption in hidden }
        } else {
            raw
        }
    }

    Surface(
        color = Color(0xFF0A0B0E),
        shape = RoundedCornerShape(0.dp),
        border = null,
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .testTag("studio_global_hub_dock")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            AnimatedVisibility(
                visible = activeHub != null && subEntries.isNotEmpty(),
                enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                exit = shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.6.dp)
                            .background(Color.White.copy(alpha = 0.08f))
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF10131B))
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("studio_global_hub_sub_strip"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        subEntries.forEach { entry ->
                            val isSelected = entry.toolOption != null && activeTool == entry.toolOption
                            val isModified = entry.toolOption != null && entry.toolOption in modifiedTools
                            Surface(
                                onClick = {
                                    KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                                    entry.onClick()
                                },
                                shape = RoundedCornerShape(999.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                } else {
                                    Color(0xFF1A1F2B)
                                },
                                border = BorderStroke(
                                    width = if (isSelected) 1.dp else 0.7.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
                                    } else {
                                        Color.White.copy(alpha = 0.12f)
                                    }
                                ),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 36.dp)
                                    .testTag(entry.testTag)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Icon(
                                        imageVector = entry.icon,
                                        contentDescription = entry.label,
                                        tint = if (isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.9f),
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = entry.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = Color.White,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    if (isModified) {
                                        StudioLiveLedDot(
                                            active = true,
                                            color = MaterialTheme.colorScheme.primary,
                                            dotSize = 4.5.dp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.6.dp)
                    .background(Color.White.copy(alpha = 0.08f))
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (selectedTrackType != null) {
                    Surface(
                        onClick = {
                            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                            onReturnToClipTools()
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White.copy(alpha = 0.10f),
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("dock_context_toggle")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = EditorIcons.Tune,
                                contentDescription = "Switch to asset tools",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = StudioContextualTools.contextBadgeLabel(selectedTrackType),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.9f),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudioGlobalHub.entries.forEach { hub ->
                        key(hub) {
                        val isHubActive = activeHub == hub || (activeTool != null && activeTool in hub.tools)
                        val isModified = hub.tools.any { it in modifiedTools }
                        val bgColor by animateColorAsState(
                            targetValue = if (isHubActive) Color.White.copy(alpha = 0.14f) else Color.Transparent,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "hub_bg_${hub.name}"
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (isHubActive) 1.08f else 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "hub_scale_${hub.name}"
                        )
                        val indicatorW by animateDpAsState(
                            targetValue = if (isHubActive) 16.dp else 0.dp,
                            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                            label = "hub_bar_${hub.name}"
                        )
                        Surface(
                            onClick = {
                                KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                                onSelectHub(hub)
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = bgColor,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag(hub.testTag)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = hub.icon,
                                        contentDescription = hub.label,
                                        tint = if (isHubActive) Color.White else Color.White.copy(alpha = 0.86f),
                                        modifier = Modifier
                                            .size(20.dp)
                                            .graphicsLayer {
                                                scaleX = iconScale
                                                scaleY = iconScale
                                            }
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = hub.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isHubActive) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (isHubActive) Color.White else Color.White.copy(alpha = 0.70f),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(indicatorW)
                                            .height(2.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                }
                                if (isModified) {
                                    StudioLiveLedDot(
                                        active = true,
                                        color = MaterialTheme.colorScheme.primary,
                                        dotSize = 4.5.dp,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(top = 4.dp, end = 6.dp)
                                    )
                                }
                            }
                        }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudioStreamlinedContextualDock(
    selectedTrackType: TrackType,
    activeTool: StudioToolOption?,
    isSelectedTrackLocked: Boolean,
    hapticsEnabled: Boolean,
    modifiedTools: Set<StudioToolOption>,
    onSwitchToAllHubs: () -> Unit,
    onSelectTool: (StudioToolOption) -> Unit,
    onReplaceSelectedClip: () -> Unit,
    onDuplicateSelectedClip: () -> Unit,
    onToggleSelectedTrackLock: () -> Unit,
    onShiftClipLayerOrder: (Boolean) -> Unit,
    onQuickSplitAtPlayhead: (() -> Unit)? = null,
    simpleStudioMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var showMorePopover by remember { mutableStateOf(false) }
    val primaryTools = remember(selectedTrackType, simpleStudioMode) {
        StudioDockHierarchy.resolvePrimaryClipTools(selectedTrackType, simpleMode = simpleStudioMode)
    }
    val overflowTools = remember(selectedTrackType, simpleStudioMode) {
        StudioDockHierarchy.resolveOverflowClipTools(selectedTrackType, simpleMode = simpleStudioMode)
    }
    val isVisualTrack = selectedTrackType !in setOf(
        TrackType.AUDIO, TrackType.MUSIC, TrackType.VOICEOVER, TrackType.SFX, TrackType.SUBTITLE
    )
    val supportsReplace = selectedTrackType in setOf(
        TrackType.VIDEO, TrackType.IMAGE, TrackType.OVERLAY,
        TrackType.AUDIO, TrackType.MUSIC, TrackType.SFX
    )

    Surface(
        color = Color(0xFF0A0B0E),
        shape = RoundedCornerShape(0.dp),
        border = null,
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .testTag("studio_contextual_bottom_bar")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.6.dp)
                    .background(Color.White.copy(alpha = 0.08f))
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Surface(
                    onClick = {
                        KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                        onSwitchToAllHubs()
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = Color.Transparent,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("dock_context_toggle")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Back,
                            contentDescription = "Switch to all tools",
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "All",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                // Always-pinned 1-tap Split action for ANY selected tile (video, overlay, audio, text, assets)
                if (onQuickSplitAtPlayhead != null) {
                    Surface(
                        onClick = {
                            KimoHaptics.performConfirm(view, hapticsEnabled)
                            onQuickSplitAtPlayhead()
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .defaultMinSize(minWidth = 52.dp, minHeight = 48.dp)
                            .testTag("dock_quick_split_btn")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = EditorIcons.Split,
                                contentDescription = "Split selected clip at playhead",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "Split",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    primaryTools.forEach { tool ->
                        key(tool) {
                        val selected = tool == activeTool
                        val bgColor by animateColorAsState(
                            targetValue = if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "ctx_primary_bg_${tool.name}"
                        )
                        val contentColor = when {
                            tool.isDestructive -> MaterialTheme.colorScheme.error
                            selected -> Color.White
                            else -> Color.White.copy(alpha = 0.88f)
                        }
                        val labelColor = when {
                            tool.isDestructive -> MaterialTheme.colorScheme.error
                            selected -> Color.White
                            else -> Color.White.copy(alpha = 0.68f)
                        }
                        val iconScale by animateFloatAsState(
                            targetValue = if (selected) 1.1f else 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "ctx_primary_scale_${tool.name}"
                        )
                        val indicatorW by animateDpAsState(
                            targetValue = if (selected) 16.dp else 0.dp,
                            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                            label = "ctx_primary_bar_${tool.name}"
                        )
                        val isModified = tool in modifiedTools
                        Surface(
                            onClick = {
                                KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                                onSelectTool(tool)
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = bgColor,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 54.dp, minHeight = 48.dp)
                                .testTag(tool.testTag)
                        ) {
                            Box {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = tool.icon,
                                        contentDescription = tool.label,
                                        tint = contentColor,
                                        modifier = Modifier
                                            .size(20.dp)
                                            .graphicsLayer {
                                                scaleX = iconScale
                                                scaleY = iconScale
                                            }
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = tool.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = labelColor,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(indicatorW)
                                            .height(2.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (tool.isDestructive) MaterialTheme.colorScheme.error
                                                else MaterialTheme.colorScheme.primary
                                            )
                                    )
                                }
                                if (isModified && !tool.isDestructive) {
                                    StudioLiveLedDot(
                                        active = true,
                                        color = MaterialTheme.colorScheme.primary,
                                        dotSize = 4.5.dp,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(top = 3.dp, end = 5.dp)
                                    )
                                }
                            }
                        }
                        }
                    }
                }

                Box {
                    val hasActiveOverflow = activeTool != null && activeTool in overflowTools
                    Surface(
                        onClick = {
                            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                            showMorePopover = true
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = if (showMorePopover || hasActiveOverflow) {
                            Color.White.copy(alpha = 0.14f)
                        } else {
                            Color.Transparent
                        },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 52.dp, minHeight = 48.dp)
                            .testTag("dock_tool_more_menu")
                    ) {
                        Box {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.More,
                                    contentDescription = "More clip tools",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "More",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (hasActiveOverflow) FontWeight.SemiBold else FontWeight.Normal,
                                    color = Color.White.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            if (hasActiveOverflow) {
                                StudioLiveLedDot(
                                    active = true,
                                    color = MaterialTheme.colorScheme.primary,
                                    dotSize = 4.5.dp,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 4.dp, end = 6.dp)
                                )
                            }
                        }
                    }

                    DropdownMenu(
                        expanded = showMorePopover,
                        onDismissRequest = { showMorePopover = false },
                        containerColor = Color(0xFF131720),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .widthIn(min = 248.dp, max = 304.dp)
                            .testTag("dock_more_menu_popover")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (overflowTools.isNotEmpty()) {
                                Text(
                                    text = "All ${StudioContextualTools.contextBadgeLabel(selectedTrackType)} Tools",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White.copy(alpha = 0.65f)
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    overflowTools.forEach { tool ->
                                        val isActive = tool == activeTool
                                        val isMod = tool in modifiedTools
                                        MorePopoverPill(
                                            label = tool.label,
                                            icon = tool.icon,
                                            selected = isActive,
                                            hasDot = isMod,
                                            isDestructive = false,
                                            testTag = "more_tool_${tool.name.lowercase()}",
                                            onClick = {
                                                KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                                                showMorePopover = false
                                                onSelectTool(tool)
                                            }
                                        )
                                    }
                                }
                                HorizontalDivider(color = Color.White.copy(alpha = 0.09f))
                            }

                            Text(
                                text = "Quick Actions",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White.copy(alpha = 0.65f)
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (supportsReplace) {
                                    MorePopoverPill(
                                        label = "Replace",
                                        icon = EditorIcons.Replace,
                                        selected = false,
                                        hasDot = false,
                                        isDestructive = false,
                                        testTag = "more_clip_replace",
                                        onClick = {
                                            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                                            showMorePopover = false
                                            onReplaceSelectedClip()
                                        }
                                    )
                                }
                                MorePopoverPill(
                                    label = "Copy",
                                    icon = AppIcons.Copy,
                                    selected = false,
                                    hasDot = false,
                                    isDestructive = false,
                                    testTag = "more_clip_duplicate",
                                    onClick = {
                                        KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                                        showMorePopover = false
                                        onDuplicateSelectedClip()
                                    }
                                )
                                MorePopoverPill(
                                    label = if (isSelectedTrackLocked) "Unlock" else "Lock",
                                    icon = if (isSelectedTrackLocked) EditorIcons.LockOpen else EditorIcons.Lock,
                                    selected = isSelectedTrackLocked,
                                    hasDot = false,
                                    isDestructive = false,
                                    testTag = "more_clip_lock",
                                    onClick = {
                                        KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                                        showMorePopover = false
                                        onToggleSelectedTrackLock()
                                    }
                                )
                                if (isVisualTrack) {
                                    MorePopoverPill(
                                        label = "Front",
                                        icon = AppIcons.ArrowUp,
                                        selected = false,
                                        hasDot = false,
                                        isDestructive = false,
                                        testTag = "more_clip_front",
                                        onClick = {
                                            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                                            showMorePopover = false
                                            onShiftClipLayerOrder(true)
                                        }
                                    )
                                    MorePopoverPill(
                                        label = "Back",
                                        icon = AppIcons.ArrowDown,
                                        selected = false,
                                        hasDot = false,
                                        isDestructive = false,
                                        testTag = "more_clip_back",
                                        onClick = {
                                            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                                            showMorePopover = false
                                            onShiftClipLayerOrder(false)
                                        }
                                    )
                                }
                                if (StudioToolOption.DELETE !in primaryTools) {
                                    MorePopoverPill(
                                        label = "Delete",
                                        icon = AppIcons.Delete,
                                        selected = false,
                                        hasDot = false,
                                        isDestructive = true,
                                        testTag = "more_clip_delete",
                                        onClick = {
                                            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                                            showMorePopover = false
                                            onSelectTool(StudioToolOption.DELETE)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MorePopoverPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    hasDot: Boolean,
    isDestructive: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = when {
            isDestructive -> MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
            selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
            else -> Color(0xFF1B202C)
        },
        border = BorderStroke(
            width = 0.8.dp,
            color = when {
                isDestructive -> MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                else -> Color(0xFF2D3546)
            }
        ),
        modifier = Modifier
            .defaultMinSize(minHeight = 36.dp)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = when {
                    isDestructive -> MaterialTheme.colorScheme.error
                    selected -> MaterialTheme.colorScheme.primary
                    else -> Color.White.copy(alpha = 0.9f)
                },
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isDestructive) MaterialTheme.colorScheme.error else Color.White,
                maxLines = 1,
                softWrap = false
            )
            if (hasDot && !isDestructive) {
                StudioLiveLedDot(
                    active = true,
                    color = MaterialTheme.colorScheme.primary,
                    dotSize = 4.dp
                )
            }
        }
    }
}
