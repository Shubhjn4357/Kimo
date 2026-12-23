package com.kimo.features.studio
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import com.kimo.design.components.STUDIO_DRAWER_MAX_HEIGHT_FRACTION
import com.kimo.design.components.computeDrawerRubberBandHeightDp
import com.kimo.core.model.TrackType
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioLiveLedDot
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing

enum class StudioToolOption(
    val label: String,
    val icon: ImageVector,
    val testTag: String,
    val isDestructive: Boolean = false
) {
    ADD_MEDIA("Add Media", MediaIcons.Gallery, "dock_tool_media"),
    MUSIC("Music", AudioIcons.MusicNote, "dock_tool_music"),
    SFX("Sounds", AudioIcons.Waveform, "dock_tool_sfx"),
    STICKERS("Stickers", MediaIcons.Sticker, "dock_tool_stickers"),
    TRANSITIONS("Blend", AppIcons.Swap, "dock_tool_transitions"),
    CUT("Cut", EditorIcons.Split, "dock_tool_cut"),
    TRANSFORM("Move", EditorIcons.Transform, "dock_tool_transform"),
    MOTION("Animate", AppIcons.Sparkle, "dock_tool_motion"),
    TRACKING("Tracking", EditorIcons.Cutout, "dock_tool_tracking"),
    COLOR("Color", EditorIcons.Tune, "dock_tool_color"),
    LOOKS("Filters", EditorIcons.ColorPalette, "dock_tool_looks"),
    FRAMES("Frames", CameraIcons.Frames, "dock_tool_frames"),
    AUDIO("Sound", AudioIcons.VolumeOn, "dock_tool_audio"),
    EXTRACT_AUDIO("Detach Sound", AudioIcons.Waveform, "dock_tool_extract_audio"),
    VOICEOVER("Voiceover", AudioIcons.Voiceover, "dock_tool_voiceover"),
    LINKS("Links", AppIcons.Link, "dock_tool_links"),
    EDIT_TEXT("Text", EditorIcons.Text, "dock_tool_text"),
    DEPTH_TEXT("Depth Text", EditorIcons.Layers, "dock_tool_depth_text"),
    PROPS("Props", MediaIcons.Sticker, "dock_tool_props"),
    SUBTITLES("Captions", EditorIcons.Subtitles, "dock_tool_subtitles"),
    DOODLES("Draw", EditorIcons.Doodle, "dock_tool_doodles"),
    COMPOSITE("Composite", EditorIcons.Layers, "dock_tool_composite"),
    CUTOUTS("Cutout", EditorIcons.Cutout, "dock_tool_cutouts"),
    RESTYLE("Style FX", AppIcons.Sparkle, "dock_tool_restyle"),
    LAYERS("Layers", EditorIcons.Layers, "dock_tool_layers"),
    FORMAT("Canvas", EditorIcons.AspectRatio, "dock_tool_format"),
    SCREEN_DEMO("Demo Studio", MediaIcons.Monitor, "dock_tool_screen_demo"),
    DELETE("Delete", AppIcons.Delete, "dock_tool_delete", isDestructive = true)
}

object StudioContextualTools {
    private val proOnlyTools = setOf(
        StudioToolOption.COMPOSITE,
        StudioToolOption.EXTRACT_AUDIO,
        StudioToolOption.LINKS,
        StudioToolOption.DOODLES,
        StudioToolOption.LAYERS
    )

    fun resolveTools(
        selectedTrackType: TrackType?,
        forceGlobalTools: Boolean,
        simpleMode: Boolean = false
    ): List<StudioToolOption> {
        val base = if (selectedTrackType == null || forceGlobalTools) {
            listOf(
                StudioToolOption.AUDIO,
                StudioToolOption.ADD_MEDIA,
                StudioToolOption.EDIT_TEXT,
                StudioToolOption.DEPTH_TEXT,
                StudioToolOption.PROPS,
                StudioToolOption.SUBTITLES,
                StudioToolOption.LINKS,
                StudioToolOption.COLOR,
                StudioToolOption.LOOKS,
                StudioToolOption.FRAMES,
                StudioToolOption.SCREEN_DEMO,
                StudioToolOption.MOTION,
                StudioToolOption.TRACKING,
                StudioToolOption.VOICEOVER,
                StudioToolOption.MUSIC,
                StudioToolOption.SFX,
                StudioToolOption.STICKERS,
                StudioToolOption.COMPOSITE,
                StudioToolOption.CUTOUTS,
                StudioToolOption.RESTYLE,
                StudioToolOption.TRANSITIONS,
                StudioToolOption.DOODLES,
                StudioToolOption.LAYERS,
                StudioToolOption.FORMAT
            )
        } else {
            when (selectedTrackType) {
                TrackType.VIDEO -> listOf(
                    StudioToolOption.CUT,
                    StudioToolOption.TRANSFORM,
                    StudioToolOption.EDIT_TEXT,
                    StudioToolOption.DEPTH_TEXT,
                    StudioToolOption.PROPS,
                    StudioToolOption.SUBTITLES,
                    StudioToolOption.FORMAT,
                    StudioToolOption.MOTION,
                    StudioToolOption.TRACKING,
                    StudioToolOption.SCREEN_DEMO,
                    StudioToolOption.COMPOSITE,
                    StudioToolOption.COLOR,
                    StudioToolOption.LOOKS,
                    StudioToolOption.FRAMES,
                    StudioToolOption.AUDIO,
                    StudioToolOption.EXTRACT_AUDIO,
                    StudioToolOption.CUTOUTS,
                    StudioToolOption.RESTYLE,
                    StudioToolOption.TRANSITIONS,
                    StudioToolOption.DOODLES,
                    StudioToolOption.DELETE
                )
                TrackType.IMAGE, TrackType.OVERLAY, TrackType.STICKER, TrackType.GRAPHIC, TrackType.EFFECT, TrackType.ADJUSTMENT -> listOf(
                    StudioToolOption.CUT,
                    StudioToolOption.TRANSFORM,
                    StudioToolOption.EDIT_TEXT,
                    StudioToolOption.DEPTH_TEXT,
                    StudioToolOption.PROPS,
                    StudioToolOption.SUBTITLES,
                    StudioToolOption.FORMAT,
                    StudioToolOption.MOTION,
                    StudioToolOption.TRACKING,
                    StudioToolOption.SCREEN_DEMO,
                    StudioToolOption.COMPOSITE,
                    StudioToolOption.CUTOUTS,
                    StudioToolOption.RESTYLE,
                    StudioToolOption.COLOR,
                    StudioToolOption.LOOKS,
                    StudioToolOption.FRAMES,
                    StudioToolOption.LAYERS,
                    StudioToolOption.DELETE
                )
                TrackType.TEXT -> listOf(
                    StudioToolOption.CUT,
                    StudioToolOption.EDIT_TEXT,
                    StudioToolOption.DEPTH_TEXT,
                    StudioToolOption.MOTION,
                    StudioToolOption.TRACKING,
                    StudioToolOption.TRANSFORM,
                    StudioToolOption.SUBTITLES,
                    StudioToolOption.FORMAT,
                    StudioToolOption.DELETE
                )
                TrackType.SUBTITLE -> listOf(
                    StudioToolOption.CUT,
                    StudioToolOption.SUBTITLES,
                    StudioToolOption.EDIT_TEXT,
                    StudioToolOption.FORMAT,
                    StudioToolOption.DELETE
                )
                TrackType.AUDIO, TrackType.MUSIC, TrackType.VOICEOVER, TrackType.SFX -> listOf(
                    StudioToolOption.CUT,
                    StudioToolOption.AUDIO,
                    StudioToolOption.MUSIC,
                    StudioToolOption.SFX,
                    StudioToolOption.FORMAT,
                    StudioToolOption.DELETE
                )
            }
        }
        return if (simpleMode) base.filterNot { it in proOnlyTools } else base
    }

    fun contextBadgeLabel(selectedTrackType: TrackType?): String = when (selectedTrackType) {
        TrackType.VIDEO -> "Video"
        TrackType.IMAGE, TrackType.OVERLAY -> "Layer"
        TrackType.STICKER -> "Sticker"
        TrackType.GRAPHIC -> "Graphic"
        TrackType.TEXT -> "Text"
        TrackType.SUBTITLE -> "Caption"
        TrackType.AUDIO -> "Audio"
        TrackType.MUSIC -> "Music"
        TrackType.VOICEOVER -> "Voice"
        TrackType.SFX -> "SFX"
        TrackType.ADJUSTMENT -> "Adjust"
        TrackType.EFFECT -> "FX"
        null -> "All"
    }
}

@Composable
fun StudioContextualBottomBar(
    tools: List<StudioToolOption>,
    activeTool: StudioToolOption?,
    selectedTrackType: TrackType?,
    forceGlobalTools: Boolean,
    hapticsEnabled: Boolean,
    onToggleGlobalTools: () -> Unit,
    onSelectTool: (StudioToolOption) -> Unit,
    modifier: Modifier = Modifier,
    modifiedTools: Set<StudioToolOption> = emptySet()
) {
    val view = LocalView.current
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
                // Minimal asset-context switch icon when a clip is selected
                if (selectedTrackType != null) {
                    Surface(
                        onClick = {
                            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                            onToggleGlobalTools()
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = if (forceGlobalTools) Color.White.copy(alpha = 0.12f) else Color.Transparent,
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
                                imageVector = if (forceGlobalTools) EditorIcons.Tune else AppIcons.Back,
                                contentDescription = if (forceGlobalTools) "Switch to asset tools" else "Switch to all tools",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = if (forceGlobalTools) {
                                    StudioContextualTools.contextBadgeLabel(selectedTrackType)
                                } else {
                                    "All"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f),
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
                    tools.forEach { tool ->
                        key(tool) {
                        val selected = tool == activeTool
                        val bgColor by animateColorAsState(
                            targetValue = when {
                                selected -> Color.White.copy(alpha = 0.14f)
                                else -> Color.Transparent
                            },
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "ctx_dock_bg_${tool.name}"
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
                            label = "ctx_dock_scale_${tool.name}"
                        )
                        val indicatorW by animateDpAsState(
                            targetValue = if (selected) 16.dp else 0.dp,
                            animationSpec = spring(
                                dampingRatio = 0.72f,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "ctx_dock_bar_${tool.name}"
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
                                .defaultMinSize(minWidth = 56.dp, minHeight = 48.dp)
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
                                            .size(21.dp)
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
                                            .background(if (tool.isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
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
            }
        }
    }
}

/**
 * Floating elevated overlay card anchored directly on top of the bottom tab bar so tool controls
 * never squeeze or hide the timeline below the fold.
 */
@Composable
fun StudioFloatingToolOverlay(
    visible: Boolean,
    title: String,
    subtitle: String?,
    icon: ImageVector,
    hapticsEnabled: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "studio_floating_tool_overlay",
    content: @Composable ColumnScope.() -> Unit
) {
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val windowHeightPx = LocalWindowInfo.current.containerSize.height
    val windowHeightDp = remember(windowHeightPx, configuration.screenHeightDp, density) {
        if (windowHeightPx > 0) with(density) { windowHeightPx.toDp().value }
        else configuration.screenHeightDp.toFloat().coerceAtLeast(640f)
    }
    val maxPanelHeightDp = (windowHeightDp * STUDIO_DRAWER_MAX_HEIGHT_FRACTION).coerceAtLeast(320f)
    val defaultMaxContentDp = (windowHeightDp * 0.34f).coerceIn(220f, 300f)
    val minPanelContentDp = 150f
    var expandedContentHeightDp by remember(visible) { mutableStateOf<Float?>(null) }
    var isDraggingHandle by remember { mutableStateOf(false) }
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val view = LocalView.current

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow),
            initialOffsetY = { it / 2 }
        ) + scaleIn(
            animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow),
            initialScale = 0.94f,
            transformOrigin = TransformOrigin(0.5f, 1f)
        ) + fadeIn(),
        exit = slideOutVertically(
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            targetOffsetY = { it / 2 }
        ) + scaleOut(
            targetScale = 0.95f,
            transformOrigin = TransformOrigin(0.5f, 1f)
        ) + fadeOut(),
        modifier = modifier
    ) {
        val maxContentAreaDp = (maxPanelHeightDp - 78f).coerceAtLeast(240f)
        val animatedExpandedDp by animateFloatAsState(
            targetValue = expandedContentHeightDp ?: defaultMaxContentDp,
            animationSpec = if (isDraggingHandle) {
                spring(dampingRatio = 1f, stiffness = 2400f)
            } else {
                spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
            },
            label = "floating_tool_rubber_height"
        )
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
            modifier = Modifier
                .widthIn(max = 780.dp)
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .animateContentSize(
                    animationSpec = spring(
                        dampingRatio = 0.82f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
                .testTag(testTag)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                // Interactive top drag handle with rubber-band resistance past 70% height & spring settle
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                        .pointerInput(maxContentAreaDp, density) {
                            var workingDp = expandedContentHeightDp ?: defaultMaxContentDp
                            detectVerticalDragGestures(
                                onDragStart = {
                                    isDraggingHandle = true
                                    workingDp = expandedContentHeightDp ?: defaultMaxContentDp
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                },
                                onVerticalDrag = { change, dragAmountPx ->
                                    change.consume()
                                    val deltaDp = with(density) { dragAmountPx.toDp().value }
                                    workingDp = (workingDp - deltaDp).coerceIn(72f, maxContentAreaDp + 160f)
                                    expandedContentHeightDp = computeDrawerRubberBandHeightDp(
                                        rawTargetDp = workingDp,
                                        minDp = minPanelContentDp,
                                        maxDp = maxContentAreaDp
                                    )
                                },
                                onDragEnd = {
                                    isDraggingHandle = false
                                    if (workingDp < 112f) {
                                        latestOnDismiss()
                                    } else {
                                        expandedContentHeightDp = workingDp.coerceIn(minPanelContentDp, maxContentAreaDp)
                                    }
                                },
                                onDragCancel = {
                                    isDraggingHandle = false
                                    expandedContentHeightDp = workingDp.coerceIn(minPanelContentDp, maxContentAreaDp)
                                }
                            )
                        }
                        .pointerInput(maxContentAreaDp) {
                            detectTapGestures(
                                onTap = {
                                    val cur = expandedContentHeightDp ?: defaultMaxContentDp
                                    expandedContentHeightDp = if (cur >= maxContentAreaDp - 24f) null else maxContentAreaDp
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                }
                            )
                        }
                        .testTag("studio_floating_panel_drag_handle")
                ) {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.52f))
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!subtitle.isNullOrBlank()) {
                                Text(
                                    text = "• $subtitle",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    StudioIconButton(
                        icon = AppIcons.Close,
                        contentDescription = "Close floating tool panel",
                        onClick = onDismiss,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_floating_panel_close"
                    )
                }

                Spacer(modifier = Modifier.height(5.dp))

                val contentHeightModifier = if (expandedContentHeightDp != null) {
                    Modifier.height(animatedExpandedDp.coerceIn(minPanelContentDp, maxContentAreaDp + 40f).dp)
                } else {
                    Modifier.heightIn(max = defaultMaxContentDp.dp)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(contentHeightModifier)
                        .verticalScroll(rememberScrollState()),
                    content = content
                )
            }
        }
    }
}
