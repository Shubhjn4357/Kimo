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
    depthTypography: com.kimo.core.model.DepthTypographySpec = com.kimo.core.model.DepthTypographySpec(),
    onUpdateDepthTypography: (com.kimo.core.model.DepthTypographySpec) -> Unit = {},
    onAiStyleDepthTypography: () -> Unit = {},
    projectDurationUs: Long = 10_000_000L,
    onSaveAsCustomTemplate: ((String) -> Unit)? = null
) {
    val view = LocalView.current
    var showSaveTemplateDialog by rememberSaveable { mutableStateOf(false) }
    var templateNameDraft by rememberSaveable { mutableStateOf("") }

    if (showSaveTemplateDialog && onSaveAsCustomTemplate != null) {
        com.kimo.design.components.StudioAlertDialog(
            title = "Save Look as Template",
            body = "Saves your behind-subject typography, color look, and caption styling to the 9:16 Templates deck.",
            confirmLabel = "Save Template",
            dismissLabel = "Cancel",
            onConfirm = {
                val cleanName = templateNameDraft.trim().ifBlank {
                    depthTypography.headline.takeIf { it.isNotBlank() } ?: "My Studio Look"
                }
                onSaveAsCustomTemplate(cleanName)
                templateNameDraft = ""
                showSaveTemplateDialog = false
            },
            onDismiss = { showSaveTemplateDialog = false },
            hapticsEnabled = hapticsEnabled
        ) {
            OutlinedTextField(
                value = templateNameDraft,
                onValueChange = { templateNameDraft = it.take(28) },
                label = { Text("Template name") },
                placeholder = { Text("e.g. Neon Podcast Hook") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save_custom_template_name_input")
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Behind-Subject Typography Cutout section (works on any video/photo project)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("cutouts_depth_typography_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudioSettingSwitchRow(
                        title = "Behind-Subject Title",
                        leadingIcon = AppIcons.Sparkle,
                        checked = depthTypography.enabled,
                        onCheckedChange = { enabled ->
                            onUpdateDepthTypography(
                                depthTypography.copy(
                                    enabled = enabled,
                                    headline = depthTypography.headline.ifBlank { "MAKE IT COUNT" }
                                )
                            )
                        },
                        hapticsEnabled = hapticsEnabled,
                        modifier = Modifier.weight(1f),
                        testTag = "cutouts_depth_type_switch"
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    StudioBorderlessButton(
                        text = "AI Style",
                        leadingIcon = AppIcons.Sparkle,
                        selected = true,
                        onClick = {
                            KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                            onAiStyleDepthTypography()
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "cutouts_depth_type_ai_button"
                    )
                }

                if (depthTypography.enabled) {
                    Text(
                        text = "Drag, pinch, or twist directly on the video canvas to place your title.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = depthTypography.headline,
                        onValueChange = { next ->
                            onUpdateDepthTypography(depthTypography.copy(headline = next.uppercase().take(28)))
                        },
                        label = { Text("Headline behind subject") },
                        placeholder = { Text("MAKE IT COUNT") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cutouts_depth_headline_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        com.kimo.core.model.DepthRevealAnimation.entries.forEach { anim ->
                            StudioBorderlessButton(
                                text = anim.label,
                                selected = depthTypography.revealAnimation == anim,
                                onClick = {
                                    onUpdateDepthTypography(depthTypography.copy(revealAnimation = anim))
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "cutouts_depth_anim_${anim.name.lowercase()}"
                            )
                        }
                    }

                    val fontChoices = remember {
                        listOf(
                            "anton" to "Anton",
                            "oswald" to "Oswald",
                            "syne" to "Syne",
                            "playfair_display" to "Playfair",
                            "bebas_neue" to "Bebas"
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        fontChoices.forEach { (id, label) ->
                            StudioBorderlessButton(
                                text = label,
                                selected = depthTypography.fontId.equals(id, ignoreCase = true),
                                onClick = {
                                    onUpdateDepthTypography(depthTypography.copy(fontId = id))
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "cutouts_depth_font_$id"
                            )
                        }
                    }

                    val gradientChoices = remember {
                        listOf(
                            "editorial" to "Editorial",
                            "sunset" to "Sunset",
                            "cyber" to "Cyber",
                            "gold" to "Gold",
                            "solid" to "Solid"
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        gradientChoices.forEach { (id, label) ->
                            StudioBorderlessButton(
                                text = label,
                                selected = depthTypography.gradientStyleId.equals(id, ignoreCase = true),
                                onClick = {
                                    onUpdateDepthTypography(depthTypography.copy(gradientStyleId = id))
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "cutouts_depth_gradient_$id"
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StudioSettingSwitchRow(
                            title = "Luminous Glow",
                            checked = depthTypography.glowEnabled,
                            onCheckedChange = { onUpdateDepthTypography(depthTypography.copy(glowEnabled = it)) },
                            hapticsEnabled = hapticsEnabled,
                            modifier = Modifier.weight(1f),
                            testTag = "cutouts_depth_glow_switch"
                        )
                        StudioBorderlessButton(
                            text = "Reset Pos",
                            selected = false,
                            onClick = {
                                onUpdateDepthTypography(
                                    depthTypography.copy(
                                        horizontalBias = 0.5f,
                                        verticalBias = 0.28f,
                                        scaleFactor = 1.0f,
                                        rotationDegrees = 0f
                                    )
                                )
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "cutouts_depth_reset_pos_button"
                        )
                    }

                    val maxSec = (projectDurationUs.coerceAtLeast(3_000_000L) / 1_000_000f).coerceIn(3f, 120f)
                    val startSec = (depthTypography.startUs / 1_000_000f).coerceIn(0f, (maxSec - 0.5f).coerceAtLeast(0f))
                    val endSec = (depthTypography.endUs / 1_000_000f).coerceIn((startSec + 0.5f).coerceAtMost(maxSec), maxSec)

                    StudioSlider(
                        label = "Reveal Start",
                        valueText = String.format("%.1fs", startSec),
                        value = startSec,
                        onValueChange = { nextStart ->
                            val newStartUs = (nextStart * 1_000_000f).toLong().coerceAtLeast(0L)
                            val newEndUs = depthTypography.endUs.coerceAtLeast(newStartUs + 500_000L)
                            onUpdateDepthTypography(depthTypography.copy(startUs = newStartUs, endUs = newEndUs))
                        },
                        valueRange = 0f..(maxSec - 0.5f).coerceAtLeast(0.5f),
                        compact = true,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "cutouts_depth_start_slider"
                    )

                    StudioSlider(
                        label = "Reveal End",
                        valueText = String.format("%.1fs", endSec),
                        value = endSec,
                        onValueChange = { nextEnd ->
                            val newEndUs = (nextEnd * 1_000_000f).toLong()
                                .coerceAtLeast(depthTypography.startUs + 500_000L)
                            onUpdateDepthTypography(depthTypography.copy(endUs = newEndUs))
                        },
                        valueRange = (startSec + 0.5f).coerceAtMost(maxSec)..maxSec,
                        compact = true,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "cutouts_depth_end_slider"
                    )
                }

                if (onSaveAsCustomTemplate != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        StudioBorderlessButton(
                            text = "Save Look as Template",
                            leadingIcon = EditorIcons.Layers,
                            selected = false,
                            onClick = {
                                KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                                showSaveTemplateDialog = true
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "cutouts_save_template_button"
                        )
                    }
                }
            }
        }

        if (clip == null) {
            Text(
                text = "Select a video or photo clip to adjust subject mask sensitivity and backdrop.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return
        }

        val cutout = clip.cutout
        StudioSettingSwitchRow(
            title = "Enable Subject / Key Cutout",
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
            testTag = "cutouts_enable_switch"
        )

        val selectableModes = remember {
            CutoutMode.entries.filter { it != CutoutMode.NONE }
        }
        StudioExpressiveButtonGroup(
            items = selectableModes,
            selectedItem = if (cutout.mode == CutoutMode.NONE) CutoutMode.AUTO_SUBJECT else cutout.mode,
            labelFor = { it.label },
            onSelect = { mode ->
                onUpdateCutout(cutout.copy(enabled = true, mode = mode))
            },
            hapticsEnabled = hapticsEnabled,
            testTagPrefix = "cutouts_mode"
        )

        StudioSlider(
            label = "Sensitivity",
            valueText = "${(cutout.sensitivity * 100f).roundToInt()}%",
            value = cutout.sensitivity.coerceIn(0.1f, 1f),
            onValueChange = { sens ->
                onUpdateCutout(cutout.copy(enabled = true, sensitivity = sens))
            },
            valueRange = 0.1f..1f,
            compact = true,
            hapticsEnabled = hapticsEnabled,
            testTag = "cutouts_sensitivity_slider"
        )

        StudioSlider(
            label = "Edge Feather",
            valueText = "${(cutout.feather * 100f).roundToInt()}%",
            value = cutout.feather.coerceIn(0f, 1f),
            onValueChange = { feather ->
                onUpdateCutout(cutout.copy(enabled = true, feather = feather))
            },
            valueRange = 0f..1f,
            compact = true,
            hapticsEnabled = hapticsEnabled,
            testTag = "cutouts_feather_slider"
        )

        KimoColorPaletteRow(
            selectedHex = cutout.backgroundColorHex,
            onSelectHex = { hex ->
                onUpdateCutout(cutout.copy(enabled = true, backgroundColorHex = hex))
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
