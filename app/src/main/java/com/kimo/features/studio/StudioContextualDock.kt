package com.kimo.features.studio

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.core.model.TrackType
import com.kimo.design.components.StudioIconButton
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing

enum class StudioToolOption(
    val label: String,
    val icon: ImageVector,
    val testTag: String,
    val isDestructive: Boolean = false
) {
    ADD_MEDIA("Media", Icons.Default.AddPhotoAlternate, "dock_tool_media"),
    CUT("Edit", Icons.Default.ContentCut, "dock_tool_cut"),
    TRANSFORM("Transform", Icons.Default.OpenWith, "dock_tool_transform"),
    MOTION("Motion", Icons.Default.AutoAwesome, "dock_tool_motion"),
    COLOR("Color", Icons.Default.Tune, "dock_tool_color"),
    LOOKS("Filters", Icons.Default.Palette, "dock_tool_looks"),
    AUDIO("Audio", Icons.AutoMirrored.Filled.VolumeUp, "dock_tool_audio"),
    VOICEOVER("Voice", Icons.Default.RecordVoiceOver, "dock_tool_voiceover"),
    EDIT_TEXT("Text", Icons.Default.TextFields, "dock_tool_text"),
    SUBTITLES("Captions", Icons.Default.Subtitles, "dock_tool_subtitles"),
    LAYERS("Layers", Icons.Default.Layers, "dock_tool_layers"),
    FORMAT("Canvas", Icons.Default.AspectRatio, "dock_tool_format"),
    DELETE("Delete", Icons.Default.DeleteOutline, "dock_tool_delete", isDestructive = true)
}

object StudioContextualTools {
    fun resolveTools(
        selectedTrackType: TrackType?,
        forceGlobalTools: Boolean
    ): List<StudioToolOption> {
        if (selectedTrackType == null || forceGlobalTools) {
            return listOf(
                StudioToolOption.ADD_MEDIA,
                StudioToolOption.AUDIO,
                StudioToolOption.EDIT_TEXT,
                StudioToolOption.SUBTITLES,
                StudioToolOption.LAYERS,
                StudioToolOption.FORMAT,
                StudioToolOption.COLOR,
                StudioToolOption.LOOKS
            )
        }
        return when (selectedTrackType) {
            TrackType.VIDEO -> listOf(
                StudioToolOption.CUT,
                StudioToolOption.TRANSFORM,
                StudioToolOption.MOTION,
                StudioToolOption.COLOR,
                StudioToolOption.LOOKS,
                StudioToolOption.AUDIO,
                StudioToolOption.DELETE
            )
            TrackType.IMAGE, TrackType.OVERLAY, TrackType.STICKER, TrackType.GRAPHIC, TrackType.EFFECT, TrackType.ADJUSTMENT -> listOf(
                StudioToolOption.TRANSFORM,
                StudioToolOption.MOTION,
                StudioToolOption.COLOR,
                StudioToolOption.LOOKS,
                StudioToolOption.CUT,
                StudioToolOption.LAYERS,
                StudioToolOption.DELETE
            )
            TrackType.TEXT -> listOf(
                StudioToolOption.EDIT_TEXT,
                StudioToolOption.TRANSFORM,
                StudioToolOption.MOTION,
                StudioToolOption.CUT,
                StudioToolOption.DELETE
            )
            TrackType.SUBTITLE -> listOf(
                StudioToolOption.SUBTITLES,
                StudioToolOption.CUT,
                StudioToolOption.DELETE
            )
            TrackType.AUDIO, TrackType.MUSIC, TrackType.VOICEOVER, TrackType.SFX -> listOf(
                StudioToolOption.AUDIO,
                StudioToolOption.VOICEOVER,
                StudioToolOption.CUT,
                StudioToolOption.DELETE
            )
        }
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
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.24f)),
        shadowElevation = 10.dp,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .testTag("studio_contextual_bottom_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Asset-context toggle chip so user can switch between selected asset options and All Project tools
            if (selectedTrackType != null) {
                Surface(
                    onClick = {
                        KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                        onToggleGlobalTools()
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = if (forceGlobalTools) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (forceGlobalTools) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier
                        .defaultMinSize(minWidth = 52.dp, minHeight = 50.dp)
                        .testTag("dock_context_toggle")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = if (forceGlobalTools) Icons.Default.Tune else Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (forceGlobalTools) "Switch to asset tools" else "Switch to all tools",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (forceGlobalTools) {
                                StudioContextualTools.contextBadgeLabel(selectedTrackType)
                            } else {
                                "All"
                            },
                            style = MaterialTheme.typography.labelSmall,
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
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tools.forEach { tool ->
                    val selected = tool == activeTool
                    val bgColor by animateColorAsState(
                        targetValue = when {
                            selected -> MaterialTheme.colorScheme.primary
                            tool.isDestructive -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                            else -> Color.Transparent
                        },
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "ctx_dock_bg_${tool.name}"
                    )
                    val contentColor = when {
                        selected -> MaterialTheme.colorScheme.onPrimary
                        tool.isDestructive -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Surface(
                        onClick = {
                            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                            onSelectTool(tool)
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = bgColor,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 58.dp, minHeight = 50.dp)
                            .testTag(tool.testTag)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Icon(
                                imageVector = tool.icon,
                                contentDescription = tool.label,
                                tint = contentColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = tool.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = contentColor,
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
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            initialOffsetY = { it / 2 }
        ) + fadeIn(),
        exit = slideOutVertically(
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            targetOffsetY = { it / 2 }
        ) + fadeOut(),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
            tonalElevation = 8.dp,
            shadowElevation = 18.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.34f)),
            modifier = Modifier
                .widthIn(max = 780.dp)
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .testTag(testTag)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = KimoSpacing.md, vertical = 10.dp)
            ) {
                // Top floating handle pill
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(34.dp)
                        .height(3.5.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                )
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!subtitle.isNullOrBlank()) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    StudioIconButton(
                        icon = Icons.Default.Close,
                        contentDescription = "Close floating tool panel",
                        onClick = onDismiss,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_floating_panel_close"
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 265.dp)
                        .verticalScroll(rememberScrollState()),
                    content = content
                )
            }
        }
    }
}
