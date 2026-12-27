package com.kimo.features.studio

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import com.kimo.design.components.LocalStudioBorderless
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.core.model.ClipCutoutSpec
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.CutoutMode
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.ProjectLinkSpec
import com.kimo.core.model.ProjectLinkType
import com.kimo.core.rendering.RestylePresetCatalog
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.components.EditsPreviewTileCard
import com.kimo.design.components.EditsSheetHeader
import com.kimo.design.components.KimoColorPaletteRow
import com.kimo.design.components.KimoGpuFilteredPreviewFrame
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSettingSwitchRow
import com.kimo.design.components.StudioSlider
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import java.util.UUID
import kotlin.math.roundToInt

@Composable
fun StudioLinksPanel(
    links: List<ProjectLinkSpec>,
    hapticsEnabled: Boolean,
    onSaveLink: (ProjectLinkSpec) -> Unit,
    onTogglePin: (String) -> Unit,
    onRemoveLink: (String) -> Unit
) {
    val view = LocalView.current
    var selectedType by rememberSaveable { mutableStateOf(ProjectLinkType.URL) }
    var titleInput by rememberSaveable { mutableStateOf("") }
    var urlInput by rememberSaveable { mutableStateOf("") }
    var showOnCanvas by rememberSaveable { mutableStateOf(true) }
    var accentHex by rememberSaveable { mutableStateOf(0xFF38BDF8L) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ProjectLinkType.entries.forEach { linkType ->
                val selected = selectedType == linkType
                StudioBorderlessButton(
                    text = linkType.label,
                    selected = selected,
                    onClick = { selectedType = linkType },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "links_type_${linkType.name.lowercase()}"
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = titleInput,
                onValueChange = { titleInput = it },
                label = { Text("Link label") },
                placeholder = { Text("e.g. Original audio or @creator") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("links_title_input")
            )
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                label = { Text("URL / Handle") },
                placeholder = { Text("https:// or @tag") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("links_url_input")
            )
        }

        KimoColorPaletteRow(
            selectedHex = accentHex,
            onSelectHex = { accentHex = it },
            label = "Pill Tint",
            hapticsEnabled = hapticsEnabled,
            testTagPrefix = "links_accent"
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StudioSettingSwitchRow(
                title = "Show pill on video canvas",
                checked = showOnCanvas,
                onCheckedChange = { showOnCanvas = it },
                hapticsEnabled = hapticsEnabled,
                modifier = Modifier.weight(1f),
                testTag = "links_show_on_canvas_switch"
            )
            Spacer(modifier = Modifier.width(8.dp))
            StudioPrimaryPillButton(
                text = "Add Link",
                leadingIcon = AppIcons.Link,
                enabled = titleInput.isNotBlank(),
                onClick = {
                    val created = ProjectLinkSpec(
                        id = "link_${UUID.randomUUID().toString().take(8)}",
                        title = titleInput.trim(),
                        subtitle = selectedType.label,
                        url = urlInput.trim(),
                        type = selectedType,
                        showOnCanvas = showOnCanvas,
                        accentHex = accentHex
                    )
                    onSaveLink(created)
                    titleInput = ""
                    urlInput = ""
                },
                hapticsEnabled = hapticsEnabled,
                testTag = "links_add_button"
            )
        }

        if (links.isNotEmpty()) {
            Spacer(modifier = Modifier.height(2.dp))
            links.forEach { item ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("links_item_${item.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(item.accentHex))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = listOfNotNull(
                                    item.type.label,
                                    item.url.takeIf { it.isNotBlank() }
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        StudioBorderlessButton(
                            text = if (item.showOnCanvas) "Pinned" else "Hidden",
                            selected = item.showOnCanvas,
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onTogglePin(item.id)
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "links_toggle_pin_${item.id}"
                        )
                        StudioIconButton(
                            icon = AppIcons.Delete,
                            contentDescription = "Remove link",
                            onClick = { onRemoveLink(item.id) },
                            tint = KimoDesign.colors.destructive,
                            hapticsEnabled = hapticsEnabled,
                            testTag = "links_delete_${item.id}"
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StudioCutoutsPanel(
    clip: EditorClip?,
    hapticsEnabled: Boolean,
    onUpdateCutout: (ClipCutoutSpec) -> Unit,
    onOpenDepthText: (() -> Unit)? = null,
    manualBrushIsAdd: Boolean = true,
    manualBrushRadiusNorm: Float = 0.065f,
    onManualBrushIsAddChange: (Boolean) -> Unit = {},
    onManualBrushRadiusChange: (Float) -> Unit = {},
    onUndoManualStroke: () -> Unit = {},
    onClearManualStrokes: () -> Unit = {}
) {
    val view = LocalView.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("studio_cutouts_panel"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (clip == null) {
            Text(
                text = "Select a video or photo clip to cut out the subject.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (onOpenDepthText != null) {
                StudioBorderlessButton(
                    text = "Open Depth Text",
                    leadingIcon = EditorIcons.Layers,
                    onClick = onOpenDepthText,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "cutouts_open_depth_text_button"
                )
            }
            return
        }

        val cutout = clip.cutout
        val activeSimpleMode = when (cutout.mode) {
            CutoutMode.MANUAL_BRUSH -> CutoutMode.MANUAL_BRUSH
            else -> CutoutMode.AUTO_SUBJECT
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StudioSettingSwitchRow(
                title = "Subject Cutout",
                leadingIcon = EditorIcons.Cutout,
                checked = cutout.enabled,
                onCheckedChange = { enabled ->
                    val nextMode = if (enabled && cutout.mode == CutoutMode.NONE) {
                        CutoutMode.AUTO_SUBJECT
                    } else {
                        cutout.mode
                    }
                    onUpdateCutout(cutout.copy(enabled = enabled, mode = nextMode))
                },
                hapticsEnabled = hapticsEnabled,
                modifier = Modifier.weight(1f),
                testTag = "cutouts_enable_switch"
            )
            if (cutout.enabled) {
                Spacer(modifier = Modifier.width(6.dp))
                StudioBorderlessButton(
                    text = "Off",
                    leadingIcon = AppIcons.Reset,
                    onClick = { onUpdateCutout(ClipCutoutSpec()) },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "cutouts_reset_button"
                )
            }
        }

        // ONLY 2 clean options: Auto (instant AI subject cutout) & Manual (+/- brush draw with tracking)
        val simpleModes = remember { listOf(CutoutMode.AUTO_SUBJECT, CutoutMode.MANUAL_BRUSH) }
        StudioExpressiveButtonGroup(
            items = simpleModes,
            selectedItem = activeSimpleMode,
            labelFor = { mode ->
                when (mode) {
                    CutoutMode.MANUAL_BRUSH -> "Manual (+/-)"
                    else -> "Auto"
                }
            },
            onSelect = { mode ->
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onUpdateCutout(cutout.copy(enabled = true, mode = mode))
            },
            hapticsEnabled = hapticsEnabled,
            testTagPrefix = "cutouts_mode"
        )

        if (activeSimpleMode == CutoutMode.MANUAL_BRUSH) {
            // Manual +/- Gesture Brush Controls
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = if (!LocalStudioBorderless.current) BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)) else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cutout_manual_controls_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // + Add to Subject brush
                        Surface(
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onManualBrushIsAddChange(true)
                                if (!cutout.enabled || cutout.mode != CutoutMode.MANUAL_BRUSH) {
                                    onUpdateCutout(cutout.copy(enabled = true, mode = CutoutMode.MANUAL_BRUSH))
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (manualBrushIsAdd) Color(0xFF10B981).copy(alpha = 0.22f)
                            else MaterialTheme.colorScheme.surfaceContainer,
                            border = if (manualBrushIsAdd) {
                                BorderStroke(1.4.dp, Color(0xFF34D399))
                            } else if (!LocalStudioBorderless.current) {
                                BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
                            } else {
                                null
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("cutout_manual_brush_add")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "+  Add",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (manualBrushIsAdd) Color(0xFF6EE7B7)
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // - Remove from Subject brush
                        Surface(
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onManualBrushIsAddChange(false)
                                if (!cutout.enabled || cutout.mode != CutoutMode.MANUAL_BRUSH) {
                                    onUpdateCutout(cutout.copy(enabled = true, mode = CutoutMode.MANUAL_BRUSH))
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (!manualBrushIsAdd) Color(0xFFEF4444).copy(alpha = 0.22f)
                            else MaterialTheme.colorScheme.surfaceContainer,
                            border = if (!manualBrushIsAdd) {
                                BorderStroke(1.4.dp, Color(0xFFF87171))
                            } else if (!LocalStudioBorderless.current) {
                                BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
                            } else {
                                null
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("cutout_manual_brush_remove")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "−  Remove",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (!manualBrushIsAdd) Color(0xFFFCA5A5)
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Text(
                        text = if (manualBrushIsAdd) {
                            "Draw on the video to add subject areas — tracks automatically during playback."
                        } else {
                            "Draw on the video to erase background areas — tracks automatically during playback."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    StudioSlider(
                        label = "Brush Size",
                        valueText = "${(manualBrushRadiusNorm * 1000f).roundToInt()}",
                        value = manualBrushRadiusNorm.coerceIn(0.025f, 0.16f),
                        onValueChange = { onManualBrushRadiusChange(it) },
                        valueRange = 0.025f..0.16f,
                        compact = true,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "cutout_manual_brush_size_slider"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StudioSettingSwitchRow(
                            title = "Auto-Track Subject",
                            checked = cutout.trackSubjectMotion,
                            onCheckedChange = { track ->
                                onUpdateCutout(cutout.copy(enabled = true, mode = CutoutMode.MANUAL_BRUSH, trackSubjectMotion = track))
                            },
                            hapticsEnabled = hapticsEnabled,
                            modifier = Modifier.weight(1f),
                            testTag = "cutout_manual_track_switch"
                        )
                        if (cutout.manualStrokes.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                StudioBorderlessButton(
                                    text = "Undo",
                                    onClick = onUndoManualStroke,
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "cutout_manual_undo_btn"
                                )
                                StudioBorderlessButton(
                                    text = "Clear (${cutout.manualStrokes.size})",
                                    onClick = onClearManualStrokes,
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "cutout_manual_clear_btn"
                                )
                            }
                        }
                    }

                    StudioSettingSwitchRow(
                        title = "Start from Auto Cutout",
                        checked = cutout.baseOnAutoMask,
                        onCheckedChange = { useAuto ->
                            onUpdateCutout(cutout.copy(enabled = true, mode = CutoutMode.MANUAL_BRUSH, baseOnAutoMask = useAuto))
                        },
                        hapticsEnabled = hapticsEnabled,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "cutout_manual_auto_base_switch"
                    )
                }
            }
        } else {
            // Simple Auto mode: just clean edge softness
            StudioSlider(
                label = "Edge Softness",
                valueText = "${(cutout.feather * 100f).roundToInt()}%",
                value = cutout.feather.coerceIn(0f, 0.6f),
                onValueChange = { feather ->
                    onUpdateCutout(cutout.copy(enabled = true, mode = CutoutMode.AUTO_SUBJECT, feather = feather))
                },
                valueRange = 0f..0.6f,
                compact = true,
                hapticsEnabled = hapticsEnabled,
                testTag = "cutouts_feather_slider"
            )
        }

        KimoColorPaletteRow(
            selectedHex = cutout.backgroundColorHex,
            onSelectHex = { hex ->
                onUpdateCutout(cutout.copy(enabled = true, mode = activeSimpleMode, backgroundColorHex = hex))
            },
            allowNone = true,
            onClearNone = {
                onUpdateCutout(cutout.copy(backgroundColorHex = null))
            },
            label = "Backdrop",
            swatches = listOf(
                0xFF0A0B0EL,
                0xFF00B140L,
                0xFF0047BBL,
                0xFF7C3AEDL,
                0xFFDC2626L,
                0xFFFFFFFFL
            ),
            hapticsEnabled = hapticsEnabled,
            testTagPrefix = "cutouts_backdrop"
        )

        if (onOpenDepthText != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                StudioBorderlessButton(
                    text = "Text Behind Subject →",
                    leadingIcon = EditorIcons.Layers,
                    onClick = onOpenDepthText,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "cutouts_open_depth_text_button"
                )
            }
        }
    }
}

@Composable
fun StudioRestylePanel(
    clip: EditorClip?,
    previewModel: Any?,
    hapticsEnabled: Boolean,
    onUpdateRestyle: (presetId: String?, intensity: Float) -> Unit
) {
    if (clip == null) {
        Text(
            text = "Add or select a video or photo clip to apply Meta Edits Restyle.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }

    val activeId = clip.restylePresetId
    var sliderIntensity by remember(clip.id, activeId) {
        mutableFloatStateOf(clip.restyleIntensity.coerceIn(0.1f, 1f))
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            item(key = "restyle_off") {
                val selected = activeId.isNullOrBlank()
                EditsPreviewTileCard(
                    selected = selected,
                    onClick = { onUpdateRestyle(null, sliderIntensity) },
                    cornerRadius = 12.dp,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "restyle_preset_none",
                    modifier = Modifier.size(width = 70.dp, height = 88.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Cancel,
                            contentDescription = "Original look",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Original",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            items(RestylePresetCatalog.presets, key = { it.id }) { preset ->
                val selected = activeId == preset.id
                val coverFraction by animateFloatAsState(
                    targetValue = if (selected) 1f else 0.30f,
                    animationSpec = spring(
                        dampingRatio = 0.78f,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "restyle_cover_${preset.id}"
                )
                val previewGrade = remember(preset.id) {
                    when (preset.id) {
                        "cyber_anime" -> ColorGradeSpec(enabled = true, contrast = 0.25f, saturation = 0.55f, temperature = -0.35f)
                        "clay_3d" -> ColorGradeSpec(enabled = true, brightness = 0.12f, temperature = 0.28f, saturation = -0.15f)
                        "ink_noir" -> ColorGradeSpec(enabled = true, saturation = -1f, contrast = 0.52f)
                        "vhs_dream" -> ColorGradeSpec(enabled = true, tint = 0.45f, fade = 0.22f, saturation = 0.2f)
                        "oil_sketch" -> ColorGradeSpec(enabled = true, contrast = 0.22f, temperature = 0.42f, saturation = 0.35f)
                        "watercolor" -> ColorGradeSpec(enabled = true, brightness = 0.14f, fade = 0.18f, temperature = -0.15f)
                        "holo_chrome" -> ColorGradeSpec(enabled = true, saturation = -0.35f, contrast = 0.30f, temperature = -0.45f)
                        else -> ColorGradeSpec(enabled = true, contrast = 0.35f, saturation = 0.65f)
                    }
                }
                EditsPreviewTileCard(
                    selected = selected,
                    onClick = {
                        val nextId = if (selected) null else preset.id
                        onUpdateRestyle(nextId, sliderIntensity)
                    },
                    cornerRadius = 12.dp,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "restyle_preset_${preset.id}",
                    modifier = Modifier.size(width = 76.dp, height = 88.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        KimoGpuFilteredPreviewFrame(
                            gradeSpec = previewGrade,
                            contentDescription = preset.name,
                            previewModel = previewModel,
                            accentHintColor = Color(preset.accentHex),
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .fillMaxHeight(coverFraction)
                                .background(Color(preset.secondaryHex).copy(alpha = if (selected) 0.78f else 0.72f))
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(horizontal = 6.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = preset.badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(preset.accentHex),
                                maxLines = 1
                            )
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        if (!activeId.isNullOrBlank()) {
            val activeSpec = RestylePresetCatalog.findById(activeId)
            StudioSlider(
                label = activeSpec?.name ?: "Restyle",
                valueText = "${(sliderIntensity * 100f).roundToInt()}%",
                value = sliderIntensity,
                onValueChange = { v ->
                    sliderIntensity = v
                    onUpdateRestyle(activeId, v)
                },
                valueRange = 0.1f..1f,
                compact = true,
                hapticsEnabled = hapticsEnabled,
                testTag = "restyle_intensity_slider"
            )
        }
    }
}

private data class ProjectSearchHit(
    val id: String,
    val badge: String,
    val title: String,
    val subtitle: String,
    val timestampUs: Long,
    val trackId: String? = null,
    val clipId: String? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioProjectSearchSheet(
    project: EditorProject,
    hapticsEnabled: Boolean,
    onJumpToMatch: (timestampUs: Long, trackId: String?, clipId: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by rememberSaveable { mutableStateOf("") }

    val results = remember(project, query) {
        val q = query.trim().lowercase()
        val hits = mutableListOf<ProjectSearchHit>()
        project.tracks.forEach { track ->
            track.clips.forEach { clip ->
                val clipName = clip.label.ifBlank { track.name }
                if (q.isBlank() || clipName.lowercase().contains(q) || track.name.lowercase().contains(q)) {
                    hits += ProjectSearchHit(
                        id = "clip_${clip.id}",
                        badge = track.type.displayLabel,
                        title = clipName,
                        subtitle = "${track.name} • ${formatSearchSeconds(clip.timelineStartUs)}",
                        timestampUs = clip.timelineStartUs,
                        trackId = track.id,
                        clipId = clip.id
                    )
                }
            }
        }
        project.subtitles.forEach { cue ->
            val combined = listOfNotNull(cue.originalText, cue.translatedText).joinToString(" / ")
            if (q.isBlank() || combined.lowercase().contains(q)) {
                hits += ProjectSearchHit(
                    id = "sub_${cue.id}",
                    badge = "Caption",
                    title = cue.originalText,
                    subtitle = cue.translatedText ?: formatSearchSeconds(cue.startUs),
                    timestampUs = cue.startUs
                )
            }
        }
        project.links.forEach { link ->
            if (q.isBlank() || link.title.lowercase().contains(q) || link.url.lowercase().contains(q)) {
                hits += ProjectSearchHit(
                    id = "link_${link.id}",
                    badge = link.type.label,
                    title = link.title,
                    subtitle = link.url.ifBlank { "Pinned project link" },
                    timestampUs = 0L
                )
            }
        }
        if (project.notes.isNotBlank() && (q.isBlank() || project.notes.lowercase().contains(q))) {
            hits += ProjectSearchHit(
                id = "notes",
                badge = "Notes",
                title = project.notes.lines().firstOrNull().orEmpty(),
                subtitle = "Project script notes",
                timestampUs = 0L
            )
        }
        hits
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EditsSheetHeader(
                title = "Search Timeline",
                subtitle = "${results.size} item(s)",
                confirmIcon = AppIcons.Close,
                confirmContentDescription = "Close search",
                onConfirmOrDismiss = onDismiss,
                hapticsEnabled = hapticsEnabled,
                confirmTestTag = "studio_search_close_button"
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search clips, text, captions, links, notes…") },
                leadingIcon = {
                    Icon(
                        imageVector = AppIcons.Search,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("studio_project_search_input")
            )
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
            ) {
                items(results, key = { it.id }) { hit ->
                    Surface(
                        onClick = {
                            onJumpToMatch(hit.timestampUs, hit.trackId, hit.clipId)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("studio_search_result_${hit.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = hit.badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = hit.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = hit.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = AudioIcons.Waveform,
                                contentDescription = "Jump to item",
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

private fun formatSearchSeconds(timeUs: Long): String {
    val totalMs = (timeUs / 1000L).coerceAtLeast(0L)
    val mins = totalMs / 60_000L
    val secs = (totalMs % 60_000L) / 1000L
    return String.format("%02d:%02d", mins, secs)
}
