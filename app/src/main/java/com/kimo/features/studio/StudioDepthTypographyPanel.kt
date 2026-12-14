package com.kimo.features.studio

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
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

private enum class DepthPanelTab(val label: String) {
    TEXT("Text"),
    STYLE("Style"),
    MOTION("Motion"),
    DEPTH("Depth Mask")
}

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
 * Dedicated Behind-Subject Depth Typography & Depth Mask Studio panel.
 * Cleanly separates Text, Style, Motion/Layout, and Depth Mask precision controls into
 * lightweight tabs so every customization is easy to reach without clutter.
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
    var activeTab by rememberSaveable { mutableStateOf(DepthPanelTab.TEXT) }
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
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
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
            Text(
                text = "Enable Depth Text to place bold animated typography behind your subject with customizable depth masking.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return
        }

        EditsUnderlineTabRow(
            items = DepthPanelTab.entries,
            selectedItem = activeTab,
            labelProvider = { it.label },
            onSelect = { activeTab = it },
            hapticsEnabled = hapticsEnabled,
            testTagPrefix = "depth_panel_tab"
        )

        when (activeTab) {
            DepthPanelTab.TEXT -> {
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
                }

                Text(
                    text = "Tip: Drag, pinch, or twist directly on the preview canvas to position.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            DepthPanelTab.STYLE -> {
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
            }

            DepthPanelTab.MOTION -> {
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
                    label = "Vertical Position",
                    valueText = "${(depthTypography.verticalBias * 100f).roundToInt()}%",
                    value = depthTypography.verticalBias.coerceIn(0.10f, 0.84f),
                    onValueChange = { onUpdateDepthTypography(depthTypography.copy(verticalBias = it)) },
                    valueRange = 0.10f..0.84f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_text_vertical_slider"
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

            DepthPanelTab.DEPTH -> {
                StudioSettingSwitchRow(
                    title = "Place Behind Subject",
                    leadingIcon = EditorIcons.Cutout,
                    checked = depthTypography.cutoutOcclusionEnabled,
                    onCheckedChange = {
                        onUpdateDepthTypography(depthTypography.copy(cutoutOcclusionEnabled = it))
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "depth_mask_occlusion_switch"
                )

                if (depthTypography.cutoutOcclusionEnabled) {
                    StudioSlider(
                        label = "Mask Precision",
                        valueText = "${(depthTypography.confidenceThreshold * 100f).roundToInt()}%",
                        value = depthTypography.confidenceThreshold.coerceIn(0.20f, 0.85f),
                        onValueChange = {
                            onUpdateDepthTypography(depthTypography.copy(confidenceThreshold = it))
                        },
                        valueRange = 0.20f..0.85f,
                        compact = true,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "depth_mask_threshold_slider"
                    )

                    StudioSlider(
                        label = "Edge Softness",
                        valueText = "${(depthTypography.edgeFeather * 100f).roundToInt()}%",
                        value = depthTypography.edgeFeather.coerceIn(0.02f, 0.45f),
                        onValueChange = {
                            onUpdateDepthTypography(depthTypography.copy(edgeFeather = it))
                        },
                        valueRange = 0.02f..0.45f,
                        compact = true,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "depth_mask_feather_slider"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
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
                } else {
                    Text(
                        text = "Turn on 'Place Behind Subject' to tuck the headline smoothly behind people in the foreground.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
