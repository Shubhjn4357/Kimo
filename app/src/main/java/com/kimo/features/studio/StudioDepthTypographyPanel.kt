package com.kimo.features.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.model.DepthRevealAnimation
import com.kimo.core.model.DepthTypographySpec
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.components.EditsUnderlineTabRow
import com.kimo.design.components.KimoColorPaletteRow
import com.kimo.design.components.StudioAlertDialog
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioSettingSwitchRow
import com.kimo.design.components.StudioSlider
import com.kimo.design.tokens.KimoHaptics
import java.util.Locale
import kotlin.math.roundToInt

private enum class DepthEditorMode(val label: String) {
    EASY("Easy"),
    FINE_TUNE("Fine-Tune")
}

private data class DepthQuickLook(
    val id: String,
    val label: String,
    val fontId: String,
    val gradientId: String,
    val primaryHex: Long,
    val accentHex: Long,
    val glowEnabled: Boolean,
    val glowIntensity: Float,
    val animation: DepthRevealAnimation,
    val letterSpacingEm: Float
)

private val DEPTH_QUICK_LOOKS = listOf(
    DepthQuickLook(
        id = "editorial",
        label = "Editorial",
        fontId = "anton",
        gradientId = "editorial",
        primaryHex = 0xFFFFFFFFL,
        accentHex = 0xFFCBD5E1L,
        glowEnabled = false,
        glowIntensity = 0.25f,
        animation = DepthRevealAnimation.RISE_BEHIND,
        letterSpacingEm = 0.04f
    ),
    DepthQuickLook(
        id = "viral_pop",
        label = "Viral Pop",
        fontId = "bebas_neue",
        gradientId = "sunset",
        primaryHex = 0xFFFDE047L,
        accentHex = 0xFFFB7185L,
        glowEnabled = true,
        glowIntensity = 0.50f,
        animation = DepthRevealAnimation.KINETIC_ZOOM,
        letterSpacingEm = 0.06f
    ),
    DepthQuickLook(
        id = "cinema_gold",
        label = "Cinema Gold",
        fontId = "playfair_display",
        gradientId = "gold",
        primaryHex = 0xFFFEF08AL,
        accentHex = 0xFFF59E0BL,
        glowEnabled = true,
        glowIntensity = 0.35f,
        animation = DepthRevealAnimation.SPLIT_HORIZON,
        letterSpacingEm = 0.08f
    ),
    DepthQuickLook(
        id = "neon_pulse",
        label = "Neon Pulse",
        fontId = "syne",
        gradientId = "cyber",
        primaryHex = 0xFF38BDF8L,
        accentHex = 0xFFA855F7L,
        glowEnabled = true,
        glowIntensity = 0.72f,
        animation = DepthRevealAnimation.MASKED_SLIDE,
        letterSpacingEm = 0.05f
    ),
    DepthQuickLook(
        id = "minimal",
        label = "Minimal",
        fontId = "space_grotesk",
        gradientId = "solid",
        primaryHex = 0xFFFFFFFFL,
        accentHex = 0xFFFFFFFFL,
        glowEnabled = false,
        glowIntensity = 0.2f,
        animation = DepthRevealAnimation.RISE_BEHIND,
        letterSpacingEm = 0.12f
    )
)

private val DEPTH_PRIMARY_SWATCHES = listOf(
    0xFFFFFFFFL,
    0xFFFDE047L,
    0xFF38BDF8L,
    0xFFFB7185L,
    0xFF34D399L,
    0xFFA78BFAL,
    0xFFFF8A65L,
    0xFF111827L
)

private val DEPTH_ACCENT_SWATCHES = listOf(
    0xFF60A5FAL,
    0xFFEC4899L,
    0xFFF59E0BL,
    0xFF22D3EEL,
    0xFFA855F7L,
    0xFF4ADE80L,
    0xFFFF5252L,
    0xFFFFFFFFL
)

/**
 * Dedicated, simplified Depth Text Studio.
 * Default "Easy" view exposes a live preview card, 1-tap Look presets, Behind/Front placement toggle,
 * headline input, font row, and 3 essential sliders. Advanced precision knobs live cleanly under "Fine-Tune".
 */
@Composable
fun StudioDepthTypographyPanel(
    depthTypography: DepthTypographySpec,
    projectDurationUs: Long,
    hapticsEnabled: Boolean,
    onUpdateDepthTypography: (DepthTypographySpec) -> Unit,
    onAiStyleDepthTypography: () -> Unit,
    onSaveAsCustomTemplate: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var editorMode by rememberSaveable { mutableStateOf(DepthEditorMode.EASY) }
    var showSaveTemplateDialog by rememberSaveable { mutableStateOf(false) }
    var templateNameDraft by rememberSaveable { mutableStateOf("") }

    if (showSaveTemplateDialog && onSaveAsCustomTemplate != null) {
        StudioAlertDialog(
            title = "Save Look as Template",
            body = "Saves your depth typography, color look, and caption styling to the Templates deck.",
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

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_depth_typography_panel"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header: Enable switch + AI Style + Save
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StudioSettingSwitchRow(
                title = "Depth Text",
                leadingIcon = EditorIcons.Layers,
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
                testTag = "depth_text_enable_switch"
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
                testTag = "depth_text_ai_style_button"
            )
            if (onSaveAsCustomTemplate != null) {
                Spacer(modifier = Modifier.width(4.dp))
                StudioBorderlessButton(
                    text = "Save",
                    leadingIcon = EditorIcons.Layers,
                    onClick = {
                        KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                        showSaveTemplateDialog = true
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_save_template_button"
                )
            }
        }

        if (!depthTypography.enabled) {
            // Friendly empty-state quick start card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        KimoHaptics.performConfirm(view, hapticsEnabled)
                        onUpdateDepthTypography(
                            depthTypography.copy(
                                enabled = true,
                                headline = depthTypography.headline.ifBlank { "MAKE IT COUNT" },
                                cutoutOcclusionEnabled = true
                            )
                        )
                    }
                    .padding(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                    ) {
                        Icon(
                            imageVector = EditorIcons.Layers,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Tap to place text behind your subject",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Pick a look card, type your hook, and drag it right on the video.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            return
        }

        // Live mini preview card so edits feel instant and visual
        DepthTextLivePreviewCard(
            spec = depthTypography,
            modifier = Modifier.fillMaxWidth()
        )

        // Two simple modes: Easy (default) vs Fine-Tune
        EditsUnderlineTabRow(
            items = DepthEditorMode.entries,
            selectedItem = editorMode,
            labelProvider = { it.label },
            onSelect = { editorMode = it },
            hapticsEnabled = hapticsEnabled,
            testTagPrefix = "depth_editor_mode"
        )

        when (editorMode) {
            DepthEditorMode.EASY -> {
                // 1) Headline input
                OutlinedTextField(
                    value = depthTypography.headline,
                    onValueChange = { next ->
                        onUpdateDepthTypography(depthTypography.copy(headline = next.take(36)))
                    },
                    label = { Text("Headline") },
                    placeholder = { Text("MAKE IT COUNT") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("depth_text_headline_input")
                )

                // 2) Placement toggle: Behind Subject vs In Front
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlacementChoicePill(
                        label = "Behind Subject",
                        selected = depthTypography.cutoutOcclusionEnabled,
                        icon = EditorIcons.Cutout,
                        onClick = {
                            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                            onUpdateDepthTypography(depthTypography.copy(cutoutOcclusionEnabled = true))
                        },
                        testTag = "depth_place_behind_btn",
                        modifier = Modifier.weight(1f)
                    )
                    PlacementChoicePill(
                        label = "In Front",
                        selected = !depthTypography.cutoutOcclusionEnabled,
                        icon = EditorIcons.Text,
                        onClick = {
                            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                            onUpdateDepthTypography(depthTypography.copy(cutoutOcclusionEnabled = false))
                        },
                        testTag = "depth_place_front_btn",
                        modifier = Modifier.weight(1f)
                    )
                }

                // 3) 1-tap Look Presets
                Text(
                    text = "Quick Looks",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DEPTH_QUICK_LOOKS.forEach { look ->
                        val isActive = depthTypography.gradientStyleId.equals(look.gradientId, true) &&
                            depthTypography.fontId.equals(look.fontId, true)
                        Surface(
                            onClick = {
                                KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                                onUpdateDepthTypography(
                                    depthTypography.copy(
                                        fontId = look.fontId,
                                        gradientStyleId = look.gradientId,
                                        primaryColorHex = look.primaryHex,
                                        accentColorHex = look.accentHex,
                                        glowEnabled = look.glowEnabled,
                                        glowIntensity = look.glowIntensity,
                                        revealAnimation = look.animation,
                                        letterSpacingEm = look.letterSpacingEm
                                    )
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isActive) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                width = if (isActive) 1.5.dp else 1.dp,
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                }
                            ),
                            modifier = Modifier
                                .defaultMinSize(minWidth = 88.dp, minHeight = 52.dp)
                                .testTag("depth_quick_look_${look.id}")
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(42.dp)
                                        .height(6.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(Color(look.primaryHex), Color(look.accentHex))
                                            )
                                        )
                                )
                                Spacer(modifier = Modifier.height(5.dp))
                                Text(
                                    text = look.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // 4) Font quick strip
                val fontChoices = remember {
                    listOf(
                        "anton" to "Anton",
                        "oswald" to "Oswald",
                        "syne" to "Syne",
                        "playfair_display" to "Playfair",
                        "bebas_neue" to "Bebas",
                        "instrument_serif" to "Serif",
                        "space_grotesk" to "Grotesk"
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
                            onClick = { onUpdateDepthTypography(depthTypography.copy(fontId = id)) },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "depth_text_font_$id"
                        )
                    }
                }

                // 5) Just the 3 core sliders
                StudioSlider(
                    label = "Size",
                    valueText = "${(depthTypography.scaleFactor * 100f).roundToInt()}%",
                    value = depthTypography.scaleFactor.coerceIn(0.55f, 1.85f),
                    onValueChange = { onUpdateDepthTypography(depthTypography.copy(scaleFactor = it)) },
                    valueRange = 0.55f..1.85f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_scale_slider"
                )

                StudioSlider(
                    label = "Height",
                    valueText = "${(depthTypography.verticalBias * 100f).roundToInt()}%",
                    value = depthTypography.verticalBias.coerceIn(0.10f, 0.84f),
                    onValueChange = { onUpdateDepthTypography(depthTypography.copy(verticalBias = it)) },
                    valueRange = 0.10f..0.84f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_vertical_slider"
                )

                if (depthTypography.cutoutOcclusionEnabled) {
                    StudioSlider(
                        label = "Edge Softness",
                        valueText = "${(depthTypography.edgeFeather * 100f).roundToInt()}%",
                        value = depthTypography.edgeFeather.coerceIn(0.02f, 0.45f),
                        onValueChange = { onUpdateDepthTypography(depthTypography.copy(edgeFeather = it)) },
                        valueRange = 0.02f..0.45f,
                        compact = true,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "depth_mask_feather_slider"
                    )
                }

                Text(
                    text = "Tip: Drag or pinch directly on the video preview to move your text.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            DepthEditorMode.FINE_TUNE -> {
                OutlinedTextField(
                    value = depthTypography.kicker,
                    onValueChange = { next ->
                        onUpdateDepthTypography(depthTypography.copy(kicker = next.take(32)))
                    },
                    label = { Text("Kicker / Subhead (optional)") },
                    placeholder = { Text("CHAPTER 01") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("depth_text_kicker_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StudioBorderlessButton(
                        text = "CAPS",
                        selected = depthTypography.uppercase,
                        onClick = { onUpdateDepthTypography(depthTypography.copy(uppercase = !depthTypography.uppercase)) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "depth_text_caps_toggle"
                    )
                    StudioBorderlessButton(
                        text = "Reset Pos",
                        leadingIcon = AppIcons.Reset,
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
                        testTag = "depth_text_reset_pos"
                    )
                    StudioBorderlessButton(
                        text = "Reset Mask",
                        leadingIcon = AppIcons.Reset,
                        onClick = {
                            onUpdateDepthTypography(
                                depthTypography.copy(
                                    confidenceThreshold = 0.52f,
                                    edgeFeather = 0.18f
                                )
                            )
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "depth_mask_reset_button"
                    )
                }

                KimoColorPaletteRow(
                    selectedHex = depthTypography.primaryColorHex,
                    onSelectHex = { hex ->
                        onUpdateDepthTypography(depthTypography.copy(primaryColorHex = hex))
                    },
                    label = "Primary",
                    swatches = DEPTH_PRIMARY_SWATCHES,
                    hapticsEnabled = hapticsEnabled,
                    testTagPrefix = "depth_text_primary_color"
                )

                KimoColorPaletteRow(
                    selectedHex = depthTypography.accentColorHex,
                    onSelectHex = { hex ->
                        onUpdateDepthTypography(depthTypography.copy(accentColorHex = hex))
                    },
                    label = "Accent",
                    swatches = DEPTH_ACCENT_SWATCHES,
                    hapticsEnabled = hapticsEnabled,
                    testTagPrefix = "depth_text_accent_color"
                )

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
                            onClick = { onUpdateDepthTypography(depthTypography.copy(gradientStyleId = id)) },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "depth_text_gradient_$id"
                        )
                    }
                }

                StudioSettingSwitchRow(
                    title = "Luminous Glow",
                    checked = depthTypography.glowEnabled,
                    onCheckedChange = { onUpdateDepthTypography(depthTypography.copy(glowEnabled = it)) },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_glow_switch"
                )
                if (depthTypography.glowEnabled) {
                    StudioSlider(
                        label = "Glow Intensity",
                        valueText = "${(depthTypography.glowIntensity * 100f).roundToInt()}%",
                        value = depthTypography.glowIntensity.coerceIn(0.1f, 1f),
                        onValueChange = { onUpdateDepthTypography(depthTypography.copy(glowIntensity = it)) },
                        valueRange = 0.1f..1f,
                        compact = true,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "depth_text_glow_slider"
                    )
                }

                StudioSlider(
                    label = "Letter Spacing",
                    valueText = String.format(Locale.US, "%.2fem", depthTypography.letterSpacingEm),
                    value = depthTypography.letterSpacingEm.coerceIn(-0.02f, 0.25f),
                    onValueChange = { onUpdateDepthTypography(depthTypography.copy(letterSpacingEm = it)) },
                    valueRange = -0.02f..0.25f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_spacing_slider"
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DepthRevealAnimation.entries.forEach { anim ->
                        StudioBorderlessButton(
                            text = anim.label,
                            selected = depthTypography.revealAnimation == anim,
                            onClick = { onUpdateDepthTypography(depthTypography.copy(revealAnimation = anim)) },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "depth_text_anim_${anim.name.lowercase()}"
                        )
                    }
                }

                StudioSlider(
                    label = "Reveal Speed",
                    valueText = String.format(Locale.US, "%.1fx", depthTypography.revealSpeed),
                    value = depthTypography.revealSpeed.coerceIn(0.4f, 2.5f),
                    onValueChange = { onUpdateDepthTypography(depthTypography.copy(revealSpeed = it)) },
                    valueRange = 0.4f..2.5f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_speed_slider"
                )

                StudioSlider(
                    label = "Rotation",
                    valueText = "${depthTypography.rotationDegrees.roundToInt()}°",
                    value = depthTypography.rotationDegrees.coerceIn(-35f, 35f),
                    onValueChange = { onUpdateDepthTypography(depthTypography.copy(rotationDegrees = it)) },
                    valueRange = -35f..35f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_rotation_slider"
                )

                if (depthTypography.cutoutOcclusionEnabled) {
                    StudioSlider(
                        label = "Mask Precision",
                        valueText = "${(depthTypography.confidenceThreshold * 100f).roundToInt()}%",
                        value = depthTypography.confidenceThreshold.coerceIn(0.20f, 0.85f),
                        onValueChange = { onUpdateDepthTypography(depthTypography.copy(confidenceThreshold = it)) },
                        valueRange = 0.20f..0.85f,
                        compact = true,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "depth_mask_threshold_slider"
                    )
                }

                val maxSec = (projectDurationUs.coerceAtLeast(3_000_000L) / 1_000_000f).coerceIn(3f, 120f)
                val startSec = (depthTypography.startUs / 1_000_000f).coerceIn(0f, (maxSec - 0.5f).coerceAtLeast(0f))
                val endSec = (depthTypography.endUs / 1_000_000f).coerceIn((startSec + 0.5f).coerceAtMost(maxSec), maxSec)

                StudioSlider(
                    label = "Start Time",
                    valueText = String.format(Locale.US, "%.1fs", startSec),
                    value = startSec,
                    onValueChange = { nextStart ->
                        val newStartUs = (nextStart * 1_000_000f).toLong().coerceAtLeast(0L)
                        val newEndUs = depthTypography.endUs.coerceAtLeast(newStartUs + 500_000L)
                        onUpdateDepthTypography(depthTypography.copy(startUs = newStartUs, endUs = newEndUs))
                    },
                    valueRange = 0f..(maxSec - 0.5f).coerceAtLeast(0.5f),
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_start_slider"
                )

                StudioSlider(
                    label = "End Time",
                    valueText = String.format(Locale.US, "%.1fs", endSec),
                    value = endSec,
                    onValueChange = { nextEnd ->
                        val newEndUs = (nextEnd * 1_000_000f).toLong()
                            .coerceAtLeast(depthTypography.startUs + 500_000L)
                        onUpdateDepthTypography(depthTypography.copy(endUs = newEndUs))
                    },
                    valueRange = (startSec + 0.5f).coerceAtMost(maxSec)..maxSec,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_end_slider"
                )
            }
        }
    }
}

@Composable
private fun DepthTextLivePreviewCard(
    spec: DepthTypographySpec,
    modifier: Modifier = Modifier
) {
    val displayHeadline = (spec.headline.ifBlank { "MAKE IT COUNT" }).let {
        if (spec.uppercase) it.uppercase(Locale.getDefault()) else it
    }
    val primary = Color(spec.primaryColorHex)
    val accent = Color(spec.accentColorHex)
    val textBrush = if (spec.gradientStyleId.equals("solid", true)) {
        Brush.horizontalGradient(listOf(primary, primary))
    } else {
        Brush.horizontalGradient(listOf(primary, accent))
    }
    Box(
        modifier = modifier
            .height(64.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF0E121A), Color(0xFF1A2232))
                )
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Column(modifier = Modifier.fillMaxWidth(0.74f)) {
            if (spec.kicker.isNotBlank()) {
                Text(
                    text = if (spec.uppercase) spec.kicker.uppercase(Locale.getDefault()) else spec.kicker,
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 1.6.sp,
                        color = accent.copy(alpha = 0.88f)
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = displayHeadline,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Black,
                    brush = textBrush,
                    letterSpacing = (spec.letterSpacingEm * 12f).sp,
                    shadow = if (spec.glowEnabled) {
                        Shadow(
                            color = accent.copy(alpha = 0.65f * spec.glowIntensity),
                            offset = Offset.Zero,
                            blurRadius = 18f * spec.glowIntensity.coerceIn(0.2f, 1f)
                        )
                    } else null
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Surface(
            shape = CircleShape,
            color = if (spec.cutoutOcclusionEnabled) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
            } else {
                Color.White.copy(alpha = 0.12f)
            },
            border = BorderStroke(
                width = 0.8.dp,
                color = if (spec.cutoutOcclusionEnabled) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                } else {
                    Color.White.copy(alpha = 0.28f)
                }
            ),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            Text(
                text = if (spec.cutoutOcclusionEnabled) "BEHIND" else "FRONT",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (spec.cutoutOcclusionEnabled) MaterialTheme.colorScheme.primary else Color.White,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun PlacementChoicePill(
    label: String,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (selected) 1.4.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            }
        ),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
