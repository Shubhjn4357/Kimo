package com.kimo.features.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kimo.core.model.ChromaKeySpec
import com.kimo.core.model.ClipBlendMode
import com.kimo.core.model.EditorClip
import com.kimo.core.model.VideoMaskShape
import com.kimo.core.model.VideoMaskSpec
import com.kimo.core.rendering.StudioCompositingEngine.toComposeBlendMode
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.components.EditsUnderlineTabRow
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.components.StudioSlider
import com.kimo.design.tokens.KimoHaptics
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class StudioCompositeTab(val label: String) {
    BLEND("Blend"),
    MASK("Mask"),
    CHROMA("Chroma"),
    PRIVACY("Privacy")
}

enum class CompositeDetailTier(val label: String) {
    ESSENTIALS("Essentials"),
    FINE_TUNE("Fine Tune")
}

private val CHROMA_PRESET_COLORS = listOf(
    "Green" to 0xFF00D464L,
    "Blue" to 0xFF0066FFL,
    "Magenta" to 0xFFE11D84L,
    "Amber" to 0xFFF59E0BL
)

/**
 * CapCut + LumaFusion hybrid Phase 1 Pro Compositing Panel:
 * - Blend tab: visual dual-circle blend preview cards + live opacity scrub
 * - Mask tab: 6 parametric shapes + Invert + Keyframe + Feather/Rotation/Corner sliders (synced live with canvas)
 * - Chroma tab: 4x on-canvas eyedropper loupe toggle + preset swatches + Strength/Feather/Spill + B&W Matte view
 * - Global "+ Adjust Layer" quick button to drop an Adjustment Layer across all tracks below
 */
@Composable
fun StudioCompositingPanel(
    selectedClip: EditorClip?,
    evaluatedMask: VideoMaskSpec,
    hasMaskKeyframeAtPlayhead: Boolean,
    activeTab: StudioCompositeTab,
    isChromaEyedropperActive: Boolean,
    hapticsEnabled: Boolean,
    onTabChange: (StudioCompositeTab) -> Unit,
    onUpdateBlendMode: (ClipBlendMode, Float?) -> Unit,
    onUpdateVideoMask: (VideoMaskSpec, Boolean) -> Unit,
    onToggleMaskKeyframe: () -> Unit,
    onUpdateChromaKey: (ChromaKeySpec, Boolean) -> Unit,
    onToggleChromaEyedropper: (Boolean) -> Unit,
    onAddAdjustmentLayer: () -> Unit,
    selectedPrivacyRegionId: String? = null,
    isPrivacyEditMode: Boolean = false,
    privacyTrackingProgress: Float? = null,
    onTogglePrivacyEditMode: (Boolean) -> Unit = {},
    onSelectPrivacyRegion: (String) -> Unit = {},
    onAddPrivacyBlurBox: () -> Unit = {},
    onAutoDetectPrivacyFaces: () -> Unit = {},
    onTrackPrivacyRegion: (com.kimo.core.model.PrivacyBlurRegion) -> Unit = {},
    onUpdatePrivacyRegion: (com.kimo.core.model.PrivacyBlurRegion, Boolean) -> Unit = { _, _ -> },
    onRemovePrivacyRegion: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var detailTier by rememberSaveable { mutableStateOf(CompositeDetailTier.ESSENTIALS) }
    val showFineTune = detailTier == CompositeDetailTier.FINE_TUNE

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_compositing_panel")
    ) {
        // Header row: 4-way segmented pill + "+ Adjust" Global Adjustment Layer shortcut
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StudioExpressiveButtonGroup(
                items = StudioCompositeTab.entries,
                selectedItem = activeTab,
                labelFor = { it.label },
                onSelect = { next ->
                    if (next != StudioCompositeTab.CHROMA && isChromaEyedropperActive) {
                        onToggleChromaEyedropper(false)
                    }
                    onTabChange(next)
                },
                scrollable = false,
                hapticsEnabled = hapticsEnabled,
                modifier = Modifier.weight(1f),
                testTagPrefix = "composite_tab"
            )

            Surface(
                onClick = {
                    KimoHaptics.performConfirm(view, hapticsEnabled)
                    onAddAdjustmentLayer()
                },
                shape = CircleShape,
                color = Color(0xFF4F46E5).copy(alpha = 0.24f),
                border = BorderStroke(1.dp, Color(0xFF818CF8)),
                modifier = Modifier
                    .defaultMinSize(minHeight = 36.dp)
                    .testTag("composite_add_adjustment_layer_btn")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.Add,
                        contentDescription = "Add adjustment layer",
                        tint = Color(0xFFA5B4FC),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Adjust",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFE0E7FF)
                    )
                }
            }
        }

        if (selectedClip == null) {
            Text(
                text = "Select a video, photo, or overlay clip to edit Blend, Mask, or Chroma Key — or tap + Adjust to grade all tracks below.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            return@Column
        }

        if (activeTab != StudioCompositeTab.BLEND) {
            EditsUnderlineTabRow(
                items = CompositeDetailTier.entries,
                selectedItem = detailTier,
                labelProvider = { it.label },
                onSelect = { detailTier = it },
                hapticsEnabled = hapticsEnabled,
                testTagPrefix = "composite_detail_tier_tab"
            )
        }

        when (activeTab) {
            StudioCompositeTab.BLEND -> {
                BlendModeSubPanel(
                    currentMode = selectedClip.blendMode,
                    currentOpacity = selectedClip.transform.opacity,
                    hapticsEnabled = hapticsEnabled,
                    onUpdateBlendMode = onUpdateBlendMode
                )
            }
            StudioCompositeTab.MASK -> {
                VideoMaskSubPanel(
                    mask = evaluatedMask,
                    hasMaskKeyframeAtPlayhead = hasMaskKeyframeAtPlayhead,
                    showFineTune = showFineTune,
                    hapticsEnabled = hapticsEnabled,
                    onUpdateVideoMask = onUpdateVideoMask,
                    onToggleMaskKeyframe = onToggleMaskKeyframe
                )
            }
            StudioCompositeTab.CHROMA -> {
                ChromaKeySubPanel(
                    chromaKey = selectedClip.chromaKey,
                    isEyedropperActive = isChromaEyedropperActive,
                    showFineTune = showFineTune,
                    hapticsEnabled = hapticsEnabled,
                    onUpdateChromaKey = onUpdateChromaKey,
                    onToggleEyedropper = onToggleChromaEyedropper
                )
            }
            StudioCompositeTab.PRIVACY -> {
                PrivacyBlurSubPanel(
                    regions = selectedClip.privacyBlurRegions,
                    selectedRegionId = selectedPrivacyRegionId,
                    isEditMode = isPrivacyEditMode,
                    showFineTune = showFineTune,
                    trackingProgress = privacyTrackingProgress,
                    hapticsEnabled = hapticsEnabled,
                    onToggleEditMode = onTogglePrivacyEditMode,
                    onSelectRegion = onSelectPrivacyRegion,
                    onAddBlurBox = onAddPrivacyBlurBox,
                    onAutoDetectFaces = onAutoDetectPrivacyFaces,
                    onTrackSelectedBox = onTrackPrivacyRegion,
                    onUpdateRegion = onUpdatePrivacyRegion,
                    onRemoveRegion = onRemovePrivacyRegion
                )
            }
        }
    }
}

@Composable
private fun BlendModeSubPanel(
    currentMode: ClipBlendMode,
    currentOpacity: Float,
    hapticsEnabled: Boolean,
    onUpdateBlendMode: (ClipBlendMode, Float?) -> Unit
) {
    val view = LocalView.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    ) {
        ClipBlendMode.entries.forEach { mode ->
            val selected = mode == currentMode
            Surface(
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onUpdateBlendMode(mode, null)
                },
                shape = RoundedCornerShape(12.dp),
                color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else Color(0xFF171A21),
                border = BorderStroke(
                    width = if (selected) 1.4.dp else 0.7.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.12f)
                ),
                modifier = Modifier
                    .width(68.dp)
                    .testTag("blend_mode_card_${mode.name.lowercase()}")
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp)
                ) {
                    Canvas(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF0E1118))
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    ) {
                        val r = size.minDimension * 0.34f
                        drawCircle(
                            color = Color(0xFF38BDF8),
                            radius = r,
                            center = Offset(size.width * 0.38f, size.height * 0.52f)
                        )
                        drawCircle(
                            color = Color(0xFFF59E0B),
                            radius = r,
                            center = Offset(size.width * 0.64f, size.height * 0.48f),
                            blendMode = mode.toComposeBlendMode()
                        )
                    }
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.85f),
                        maxLines = 1
                    )
                }
            }
        }
    }

    StudioSlider(
        label = "Layer Opacity",
        value = currentOpacity,
        valueRange = 0f..1f,
        valueText = "${(currentOpacity * 100f).roundToInt()}%",
        onValueChange = { next -> onUpdateBlendMode(currentMode, next) },
        testTag = "composite_blend_opacity_slider"
    )
}

@Composable
private fun VideoMaskSubPanel(
    mask: VideoMaskSpec,
    hasMaskKeyframeAtPlayhead: Boolean,
    showFineTune: Boolean,
    hapticsEnabled: Boolean,
    onUpdateVideoMask: (VideoMaskSpec, Boolean) -> Unit,
    onToggleMaskKeyframe: () -> Unit
) {
    val view = LocalView.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    ) {
        VideoMaskShape.entries.forEach { shape ->
            val selected = mask.shape == shape
            Surface(
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    val next = if (shape == VideoMaskShape.NONE) {
                        VideoMaskSpec(shape = VideoMaskShape.NONE)
                    } else if (!mask.isActive) {
                        VideoMaskSpec(shape = shape)
                    } else {
                        mask.copy(shape = shape)
                    }
                    onUpdateVideoMask(next, true)
                },
                shape = RoundedCornerShape(12.dp),
                color = if (selected) Color(0xFFF5C451).copy(alpha = 0.18f) else Color(0xFF171A21),
                border = BorderStroke(
                    width = if (selected) 1.4.dp else 0.7.dp,
                    color = if (selected) Color(0xFFF5C451) else Color.White.copy(alpha = 0.12f)
                ),
                modifier = Modifier
                    .width(62.dp)
                    .testTag("video_mask_shape_${shape.name.lowercase()}")
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp)
                ) {
                    Canvas(modifier = Modifier.size(22.dp)) {
                        val stroke = Stroke(width = 1.8.dp.toPx())
                        val tint = if (selected) Color(0xFFF5C451) else Color.White.copy(alpha = 0.78f)
                        when (shape) {
                            VideoMaskShape.NONE -> {
                                drawCircle(color = tint.copy(alpha = 0.6f), radius = size.minDimension * 0.4f, style = stroke)
                                drawLine(color = tint, start = Offset(4f, size.height - 4f), end = Offset(size.width - 4f, 4f), strokeWidth = 1.8.dp.toPx())
                            }
                            VideoMaskShape.LINEAR -> {
                                drawLine(color = tint, start = Offset(2f, size.height * 0.5f), end = Offset(size.width - 2f, size.height * 0.5f), strokeWidth = 2.dp.toPx())
                                drawRect(color = tint.copy(alpha = 0.25f), topLeft = Offset(2f, 2f), size = Size(size.width - 4f, size.height * 0.5f - 2f))
                            }
                            VideoMaskShape.MIRROR -> {
                                drawLine(color = tint, start = Offset(2f, size.height * 0.28f), end = Offset(size.width - 2f, size.height * 0.28f), strokeWidth = 1.8.dp.toPx())
                                drawLine(color = tint, start = Offset(2f, size.height * 0.72f), end = Offset(size.width - 2f, size.height * 0.72f), strokeWidth = 1.8.dp.toPx())
                            }
                            VideoMaskShape.CIRCLE -> {
                                drawCircle(color = tint, radius = size.minDimension * 0.42f, style = stroke)
                            }
                            VideoMaskShape.RECTANGLE -> {
                                drawRoundRect(color = tint, topLeft = Offset(3f, 5f), size = Size(size.width - 6f, size.height - 10f), cornerRadius = CornerRadius(4f, 4f), style = stroke)
                            }
                            VideoMaskShape.HEART -> {
                                val p = Path().apply {
                                    val steps = 24
                                    for (i in 0..steps) {
                                        val t = (i.toFloat() / steps) * 2.0 * PI
                                        val hx = (16.0 * sin(t) * sin(t) * sin(t)) / 18.0
                                        val hy = -(13.0 * cos(t) - 5.0 * cos(2.0 * t) - 2.0 * cos(3.0 * t) - cos(4.0 * t)) / 18.0
                                        val px = size.width * 0.5f + (hx * size.width * 0.44f).toFloat()
                                        val py = size.height * 0.5f + (hy * size.height * 0.44f).toFloat()
                                        if (i == 0) moveTo(px, py) else lineTo(px, py)
                                    }
                                    close()
                                }
                                drawPath(path = p, color = tint, style = stroke)
                            }
                            VideoMaskShape.STAR -> {
                                val p = Path().apply {
                                    for (i in 0 until 10) {
                                        val a = -PI / 2.0 + i * (PI / 5.0)
                                        val r = if (i % 2 == 0) 0.46f else 0.2f
                                        val px = size.width * 0.5f + (cos(a) * r * size.width).toFloat()
                                        val py = size.height * 0.5f + (sin(a) * r * size.height).toFloat()
                                        if (i == 0) moveTo(px, py) else lineTo(px, py)
                                    }
                                    close()
                                }
                                drawPath(path = p, color = tint, style = stroke)
                            }
                        }
                    }
                    Text(
                        text = shape.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) Color(0xFFF5C451) else Color.White.copy(alpha = 0.82f),
                        maxLines = 1
                    )
                }
            }
        }
    }

    if (mask.isActive) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            StudioSelectableChip(
                label = if (mask.inverted) "Invert: ON" else "Invert",
                selected = mask.inverted,
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onUpdateVideoMask(mask.copy(inverted = !mask.inverted), true)
                },
                testTag = "mask_panel_invert_chip"
            )
            if (showFineTune) {
                StudioSelectableChip(
                    label = if (hasMaskKeyframeAtPlayhead) "Keyed ◆" else "Keyframe ◇",
                    selected = hasMaskKeyframeAtPlayhead,
                    onClick = {
                        KimoHaptics.performConfirm(view, hapticsEnabled)
                        onToggleMaskKeyframe()
                    },
                    testTag = "mask_panel_keyframe_chip"
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            StudioSelectableChip(
                label = "Reset",
                selected = false,
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onUpdateVideoMask(VideoMaskSpec(shape = mask.shape), true)
                },
                testTag = "mask_panel_reset_chip"
            )
        }

        StudioSlider(
            label = "Feather",
            value = mask.feather,
            valueRange = 0f..1f,
            valueText = "${(mask.feather * 100f).roundToInt()}%",
            onValueChange = { next -> onUpdateVideoMask(mask.copy(feather = next), true) },
            testTag = "mask_panel_feather_slider"
        )
        if (showFineTune) {
            StudioSlider(
                label = "Rotation",
                value = mask.rotationDegrees,
                valueRange = -180f..180f,
                valueText = "${mask.rotationDegrees.roundToInt()}°",
                onValueChange = { next -> onUpdateVideoMask(mask.copy(rotationDegrees = next), true) },
                testTag = "mask_panel_rotation_slider"
            )
            if (mask.shape == VideoMaskShape.RECTANGLE) {
                StudioSlider(
                    label = "Corner Radius",
                    value = mask.cornerRadius,
                    valueRange = 0f..0.5f,
                    valueText = "${(mask.cornerRadius * 200f).roundToInt()}%",
                    onValueChange = { next -> onUpdateVideoMask(mask.copy(cornerRadius = next), true) },
                    testTag = "mask_panel_corner_slider"
                )
            }
        }
    }
}

@Composable
private fun ChromaKeySubPanel(
    chromaKey: ChromaKeySpec,
    isEyedropperActive: Boolean,
    showFineTune: Boolean,
    hapticsEnabled: Boolean,
    onUpdateChromaKey: (ChromaKeySpec, Boolean) -> Unit,
    onToggleEyedropper: (Boolean) -> Unit
) {
    val view = LocalView.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    ) {
        StudioSelectableChip(
            label = if (chromaKey.enabled) "Chroma ON" else "Chroma OFF",
            selected = chromaKey.enabled,
            onClick = {
                KimoHaptics.performConfirm(view, hapticsEnabled)
                onUpdateChromaKey(chromaKey.copy(enabled = !chromaKey.enabled), true)
            },
            testTag = "chroma_enable_chip"
        )
        StudioSelectableChip(
            label = if (isEyedropperActive) "Picking…" else "Pick Color",
            selected = isEyedropperActive,
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                if (!chromaKey.enabled) {
                    onUpdateChromaKey(chromaKey.copy(enabled = true), true)
                }
                onToggleEyedropper(!isEyedropperActive)
            },
            testTag = "chroma_eyedropper_chip"
        )
        if (showFineTune) {
            StudioSelectableChip(
                label = if (chromaKey.showAlphaMatte) "Matte: B&W" else "Matte View",
                selected = chromaKey.showAlphaMatte,
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onUpdateChromaKey(
                        chromaKey.copy(enabled = true, showAlphaMatte = !chromaKey.showAlphaMatte),
                        true
                    )
                },
                testTag = "chroma_matte_view_chip"
            )
        }
    }

    // Swatch strip: current sampled color + quick Green/Blue/Magenta/Amber presets
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "Key",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(Color(chromaKey.keyColorHex))
                .clickable {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onToggleEyedropper(!isEyedropperActive)
                }
                .testTag("chroma_current_color_swatch")
        )
        Spacer(modifier = Modifier.width(4.dp))
        CHROMA_PRESET_COLORS.forEach { (name, hex) ->
            val selected = chromaKey.enabled && chromaKey.keyColorHex == hex
            Surface(
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onUpdateChromaKey(chromaKey.copy(enabled = true, keyColorHex = hex), true)
                },
                shape = CircleShape,
                color = Color(hex),
                border = BorderStroke(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) Color.White else Color.White.copy(alpha = 0.25f)
                ),
                modifier = Modifier
                    .size(26.dp)
                    .testTag("chroma_preset_${name.lowercase()}")
            ) {}
        }
    }

    if (chromaKey.enabled) {
        StudioSlider(
            label = "Strength",
            value = chromaKey.strength,
            valueRange = 0.02f..1f,
            valueText = "${(chromaKey.strength * 100f).roundToInt()}%",
            onValueChange = { next -> onUpdateChromaKey(chromaKey.copy(strength = next), true) },
            testTag = "chroma_strength_slider"
        )
        if (showFineTune) {
            StudioSlider(
                label = "Edge Feather",
                value = chromaKey.feather,
                valueRange = 0f..1f,
                valueText = "${(chromaKey.feather * 100f).roundToInt()}%",
                onValueChange = { next -> onUpdateChromaKey(chromaKey.copy(feather = next), true) },
                testTag = "chroma_feather_slider"
            )
            StudioSlider(
                label = "Spill Suppress",
                value = chromaKey.spillSuppression,
                valueRange = 0f..1f,
                valueText = "${(chromaKey.spillSuppression * 100f).roundToInt()}%",
                onValueChange = { next -> onUpdateChromaKey(chromaKey.copy(spillSuppression = next), true) },
                testTag = "chroma_spill_slider"
            )
        }
    }
}
