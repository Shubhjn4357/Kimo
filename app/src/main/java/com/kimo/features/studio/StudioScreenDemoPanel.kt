package com.kimo.features.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.kimo.design.components.StudioExpressiveSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import com.kimo.design.components.LocalStudioBorderless
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.core.model.CursorHighlightStyle
import com.kimo.core.model.ScreenDemoSpec
import com.kimo.core.model.ScreenDemoWallpaperPreset
import com.kimo.core.screendemo.ScreenDemoEngine
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.EditsCustomActionPill
import com.kimo.design.components.EditsCustomSectionContainer
import com.kimo.design.components.EditsCustomSlider
import com.kimo.design.tokens.KimoHaptics
import java.util.Locale
import kotlin.math.roundToInt

private val DEMO_CURSOR_COLORS = listOf(
    0xFF38BDF8L to "Sky",
    0xFFFFFFFFL to "White",
    0xFFF43F5EL to "Coral",
    0xFF34D399L to "Mint",
    0xFFF59E0BL to "Amber",
    0xFFA855F7L to "Violet"
)

@Composable
internal fun StudioScreenDemoPanel(
    spec: ScreenDemoSpec,
    playheadUs: Long,
    isFocusPickMode: Boolean,
    hapticsEnabled: Boolean,
    onToggleFocusPickMode: (Boolean) -> Unit,
    onUpdateSpec: (ScreenDemoSpec, Boolean) -> Unit,
    onAutoGenerateZooms: () -> Unit,
    onAddZoomAtPlayhead: () -> Unit,
    onAddTapAtPlayhead: () -> Unit,
    onSeekToUs: (Long) -> Unit,
    onOpenScreenRecorder: () -> Unit
) {
    val view = LocalView.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("studio_screen_demo_panel"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header: Enable switch + Record Screen + Reset
        EditsCustomSectionContainer(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            imageVector = MediaIcons.Monitor,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "Screen Demo Studio",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Wallpaper frame, auto-zooms, cursor & motion blur",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    StudioExpressiveSwitch(
                        checked = spec.enabled,
                        hapticsEnabled = hapticsEnabled,
                        onCheckedChange = { checked ->
                            onUpdateSpec(spec.copy(enabled = checked), true)
                        },
                        testTag = "screen_demo_enable_switch"
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EditsCustomActionPill(
                        text = "Record Screen",
                        leadingIcon = CameraIcons.VideoCamera,
                        selected = false,
                        onClick = onOpenScreenRecorder,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "screen_demo_record_button"
                    )
                    EditsCustomActionPill(
                        text = "Auto-Zooms",
                        leadingIcon = AppIcons.Sparkle,
                        selected = spec.enabled && spec.zoomRegions.isNotEmpty(),
                        onClick = onAutoGenerateZooms,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "screen_demo_auto_zoom_button"
                    )
                    if (spec.enabled) {
                        EditsCustomActionPill(
                            text = "Reset",
                            leadingIcon = AppIcons.Reset,
                            onClick = {
                                onToggleFocusPickMode(false)
                                onUpdateSpec(ScreenDemoSpec(), true)
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "screen_demo_reset_button"
                        )
                    }
                }
            }
        }

        // Rounded Screen Frame & Wallpaper Backdrop
        EditsCustomSectionContainer(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Wallpaper & Screen Frame",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ScreenDemoWallpaperPreset.entries.forEach { preset ->
                        val selected = spec.wallpaperPreset == preset
                        val (c1, c2, c3) = ScreenDemoEngine.resolveWallpaperColors(
                            spec.copy(wallpaperPreset = preset)
                        )
                        Surface(
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onUpdateSpec(
                                    spec.copy(enabled = true, wallpaperPreset = preset),
                                    true
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Transparent,
                            border = if (selected) {
                                BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                            } else if (!LocalStudioBorderless.current) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                            } else {
                                null
                            },
                            modifier = Modifier.testTag("screen_demo_wallpaper_${preset.name.lowercase()}")
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 58.dp, height = 38.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            Brush.linearGradient(
                                                colors = listOf(Color(c1), Color(c2), Color(c3))
                                            )
                                        )
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .size(width = 36.dp, height = 22.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Color.Black.copy(alpha = 0.65f))
                                            .border(
                                                0.8.dp,
                                                Color.White.copy(alpha = 0.32f),
                                                RoundedCornerShape(4.dp)
                                            )
                                    )
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                EditsCustomSlider(
                    value = spec.paddingFraction.coerceIn(0f, 0.24f),
                    onValueChange = { next ->
                        onUpdateSpec(spec.copy(enabled = true, paddingFraction = next), false)
                    },
                    onValueChangeFinished = {
                        onUpdateSpec(spec.copy(enabled = true), true)
                    },
                    valueRange = 0f..0.24f,
                    label = "Frame Padding",
                    valueText = "${(spec.paddingFraction * 100f).roundToInt()}%",
                    testTag = "screen_demo_padding_slider"
                )

                EditsCustomSlider(
                    value = spec.cornerRadiusDp.coerceIn(0f, 36f),
                    onValueChange = { next ->
                        onUpdateSpec(spec.copy(enabled = true, cornerRadiusDp = next), false)
                    },
                    onValueChangeFinished = {
                        onUpdateSpec(spec.copy(enabled = true), true)
                    },
                    valueRange = 0f..36f,
                    label = "Corner Radius",
                    valueText = "${spec.cornerRadiusDp.roundToInt()}dp",
                    testTag = "screen_demo_corner_slider"
                )

                EditsCustomSlider(
                    value = spec.shadowElevation.coerceIn(0f, 1f),
                    onValueChange = { next ->
                        onUpdateSpec(spec.copy(enabled = true, shadowElevation = next), false)
                    },
                    onValueChangeFinished = {
                        onUpdateSpec(spec.copy(enabled = true), true)
                    },
                    valueRange = 0f..1f,
                    label = "Drop Shadow",
                    valueText = "${(spec.shadowElevation * 100f).roundToInt()}%",
                    testTag = "screen_demo_shadow_slider"
                )

                EditsCustomSlider(
                    value = spec.motionBlurStrength.coerceIn(0f, 1f),
                    onValueChange = { next ->
                        onUpdateSpec(spec.copy(enabled = true, motionBlurStrength = next), false)
                    },
                    onValueChangeFinished = {
                        onUpdateSpec(spec.copy(enabled = true), true)
                    },
                    valueRange = 0f..1f,
                    label = "Zoom Motion Blur",
                    valueText = "${(spec.motionBlurStrength * 100f).roundToInt()}%",
                    testTag = "screen_demo_blur_slider"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Frosted Device Bezel",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    StudioExpressiveSwitch(
                        checked = spec.showDeviceBezel,
                        hapticsEnabled = hapticsEnabled,
                        onCheckedChange = { checked ->
                            onUpdateSpec(spec.copy(enabled = true, showDeviceBezel = checked), true)
                        },
                        testTag = "screen_demo_bezel_switch"
                    )
                }
            }
        }

        // Smooth Auto-Zoom Regions
        EditsCustomSectionContainer(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Auto-Zoom Regions (${spec.zoomRegions.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        EditsCustomActionPill(
                            text = if (isFocusPickMode) "Tap Canvas" else "Aim Focus",
                            selected = isFocusPickMode,
                            onClick = { onToggleFocusPickMode(!isFocusPickMode) },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "screen_demo_pick_focus_button"
                        )
                        EditsCustomActionPill(
                            text = "Add Zoom",
                            leadingIcon = AppIcons.Add,
                            onClick = onAddZoomAtPlayhead,
                            hapticsEnabled = hapticsEnabled,
                            testTag = "screen_demo_add_zoom_button"
                        )
                    }
                }

                if (spec.zoomRegions.isEmpty()) {
                    Text(
                        text = "Tap Auto-Zooms or Add Zoom at the playhead to smoothly zoom & pan into key UI moments.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    spec.zoomRegions.forEachIndexed { idx, region ->
                        val isPlayheadInside = playheadUs in region.startUs..region.endUs
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isPlayheadInside) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLowest
                            },
                            border = if (isPlayheadInside) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                            } else if (!LocalStudioBorderless.current) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.24f))
                            } else {
                                null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { onSeekToUs(region.startUs) }
                                    ) {
                                        Text(
                                            text = "${region.label.ifBlank { "Zoom ${idx + 1}" }} • ${formatDemoRange(region.startUs, region.endUs)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Focus (${(region.focusX * 100).roundToInt()}%, ${(region.focusY * 100).roundToInt()}%) • Tap to jump",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            onUpdateSpec(
                                                spec.copy(zoomRegions = spec.zoomRegions.filterNot { it.id == region.id }),
                                                true
                                            )
                                        },
                                        modifier = Modifier
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Delete,
                                            contentDescription = "Remove zoom region",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                EditsCustomSlider(
                                    value = region.scale.coerceIn(1.2f, 3.0f),
                                    onValueChange = { newScale ->
                                        onUpdateSpec(
                                            spec.copy(
                                                zoomRegions = spec.zoomRegions.map {
                                                    if (it.id == region.id) it.copy(scale = newScale) else it
                                                }
                                            ),
                                            false
                                        )
                                    },
                                    onValueChangeFinished = {
                                        onUpdateSpec(spec, true)
                                    },
                                    valueRange = 1.2f..3.0f,
                                    label = "Zoom",
                                    valueText = String.format(Locale.US, "%.2fx", region.scale)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Cursor & Tap Highlights
        EditsCustomSectionContainer(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Cursor & Tap Highlights",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    StudioExpressiveSwitch(
                        checked = spec.cursorEnabled,
                        hapticsEnabled = hapticsEnabled,
                        onCheckedChange = { checked ->
                            onUpdateSpec(spec.copy(enabled = true, cursorEnabled = checked), true)
                        },
                        testTag = "screen_demo_cursor_switch"
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CursorHighlightStyle.entries.forEach { style ->
                        EditsCustomActionPill(
                            text = style.label,
                            selected = spec.cursorStyle == style,
                            onClick = {
                                onUpdateSpec(
                                    spec.copy(enabled = true, cursorEnabled = true, cursorStyle = style),
                                    true
                                )
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "screen_demo_cursor_style_${style.name.lowercase()}"
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DEMO_CURSOR_COLORS.forEach { (hex, _) ->
                        val selected = spec.cursorColorHex == hex
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.45f),
                                    shape = CircleShape
                                )
                                .clickable {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onUpdateSpec(spec.copy(cursorColorHex = hex), true)
                                }
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    EditsCustomActionPill(
                        text = "Add Tap",
                        leadingIcon = AppIcons.Add,
                        onClick = onAddTapAtPlayhead,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "screen_demo_add_tap_button"
                    )
                }

                EditsCustomSlider(
                    value = spec.cursorSizeDp.coerceIn(14f, 44f),
                    onValueChange = { next ->
                        onUpdateSpec(spec.copy(cursorSizeDp = next), false)
                    },
                    onValueChangeFinished = {
                        onUpdateSpec(spec, true)
                    },
                    valueRange = 14f..44f,
                    label = "Cursor Size",
                    valueText = "${spec.cursorSizeDp.roundToInt()}dp"
                )

                if (spec.tapEvents.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        spec.tapEvents.forEachIndexed { idx, tap ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = if (!LocalStudioBorderless.current) BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)) else null
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clickable { onSeekToUs(tap.timeUs) }
                                        .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                                ) {
                                    Text(
                                        text = "Tap ${idx + 1} (${formatDemoTime(tap.timeUs)})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clickable {
                                                onUpdateSpec(
                                                    spec.copy(tapEvents = spec.tapEvents.filterNot { it.id == tap.id }),
                                                    true
                                                )
                                            }
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Close,
                                            contentDescription = "Delete tap",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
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

private fun formatDemoRange(startUs: Long, endUs: Long): String {
    return "${formatDemoTime(startUs)}–${formatDemoTime(endUs)}"
}

private fun formatDemoTime(us: Long): String {
    val totalTenths = (us.coerceAtLeast(0L) / 100_000L).toInt()
    val sec = totalTenths / 10
    val tenths = totalTenths % 10
    return String.format(Locale.US, "%d.%ds", sec, tenths)
}
