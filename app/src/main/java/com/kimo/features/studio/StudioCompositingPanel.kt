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
import androidx.compose.material3.minimumInteractiveComponentSize
import com.kimo.design.components.LocalStudioBorderless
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
import com.kimo.design.components.EditsCustomActionPill
import com.kimo.design.components.EditsCustomChip
import com.kimo.design.components.EditsCustomSegmentedBar
import com.kimo.design.components.EditsCustomSlider
import com.kimo.design.components.EditsUnderlineTabRow
import com.kimo.design.tokens.KimoDesign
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
 * Integrated Edits-style Pro Compositing Panel:
 * - Blend tab: visual dual-circle blend preview cards + live opacity scrub
 * - Mask tab: 6 parametric shapes + Invert + Keyframe + Feather/Rotation/Corner sliders
 * - Chroma tab: on-canvas eyedropper loupe toggle + preset swatches + Strength/Feather/Spill + B&W Matte view
 * - Global "+ Adjust" quick pill to drop an Adjustment Layer across all tracks below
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EditsCustomSegmentedBar(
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

            EditsCustomActionPill(
                text = "Adjust",
                leadingIcon = AppIcons.Add,
                selected = true,
                onClick = {
                    KimoHaptics.performConfirm(view, hapticsEnabled)
                    onAddAdjustmentLayer()
                },
                hapticsEnabled = hapticsEnabled,
                testTag = "composite_add_adjustment_layer_btn"
            )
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
    val blendCircleA = MaterialTheme.colorScheme.primary
    val blendCircleB = MaterialTheme.colorScheme.tertiary
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    ) {
        ClipBlendMode.entries.forEach { mode ->
            val selected = mode == currentMode
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .width(68.dp)
                    .defaultMinSize(minHeight = 56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (selected) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
                    )
                    .clickable {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onUpdateBlendMode(mode, null)
                    }
                    .padding(vertical = 7.dp, horizontal = 4.dp)
                    .testTag("blend_mode_card_${mode.name.lowercase()}")
            ) {
                Canvas(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                ) {
                    val r = size.minDimension * 0.34f
                    drawCircle(
                        color = blendCircleA,
                        radius = r,
                        center = Offset(size.width * 0.38f, size.height * 0.52f)
                    )
                    drawCircle(
                        color = blendCircleB,
                        radius = r,
                        center = Offset(size.width * 0.64f, size.height * 0.48f),
                        blendMode = mode.toComposeBlendMode()
                    )
                }
                Text(
                    text = mode.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
        }
    }

    EditsCustomSlider(
        label = "Layer Opacity",
        value = currentOpacity,
        valueRange = 0f..1f,
        valueText = "${(currentOpacity * 100f).roundToInt()}%",
        onValueChange = { next -> onUpdateBlendMode(currentMode, next) },
        hapticsEnabled = hapticsEnabled,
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
            val fgColor = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .width(62.dp)
                    .defaultMinSize(minHeight = 52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (selected) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
                    )
                    .clickable {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        val next = if (shape == VideoMaskShape.NONE) {
                            VideoMaskSpec(shape = VideoMaskShape.NONE)
                        } else if (!mask.isActive) {
                            VideoMaskSpec(shape = shape)
                        } else {
                            mask.copy(shape = shape)
                        }
                        onUpdateVideoMask(next, true)
                    }
                    .padding(vertical = 7.dp, horizontal = 4.dp)
                    .testTag("video_mask_shape_${shape.name.lowercase()}")
            ) {
                Canvas(modifier = Modifier.size(22.dp)) {
                    val stroke = Stroke(width = 1.8.dp.toPx())
                    when (shape) {
                        VideoMaskShape.NONE -> {
                            drawCircle(color = fgColor.copy(alpha = 0.6f), radius = size.minDimension * 0.4f, style = stroke)
                            drawLine(color = fgColor, start = Offset(4f, size.height - 4f), end = Offset(size.width - 4f, 4f), strokeWidth = 1.8.dp.toPx())
                        }
                        VideoMaskShape.LINEAR -> {
                            drawLine(color = fgColor, start = Offset(2f, size.height * 0.5f), end = Offset(size.width - 2f, size.height * 0.5f), strokeWidth = 2.dp.toPx())
                            drawRect(color = fgColor.copy(alpha = 0.25f), topLeft = Offset(2f, 2f), size = Size(size.width - 4f, size.height * 0.5f - 2f))
                        }
                        VideoMaskShape.MIRROR -> {
                            drawLine(color = fgColor, start = Offset(2f, size.height * 0.28f), end = Offset(size.width - 2f, size.height * 0.28f), strokeWidth = 1.8.dp.toPx())
                            drawLine(color = fgColor, start = Offset(2f, size.height * 0.72f), end = Offset(size.width - 2f, size.height * 0.72f), strokeWidth = 1.8.dp.toPx())
                        }
                        VideoMaskShape.CIRCLE -> {
                            drawCircle(color = fgColor, radius = size.minDimension * 0.42f, style = stroke)
                        }
                        VideoMaskShape.RECTANGLE -> {
                            drawRoundRect(color = fgColor, topLeft = Offset(3f, 5f), size = Size(size.width - 6f, size.height - 10f), cornerRadius = CornerRadius(4f, 4f), style = stroke)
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
                            drawPath(path = p, color = fgColor, style = stroke)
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
                            drawPath(path = p, color = fgColor, style = stroke)
                        }
                    }
                }
                Text(
                    text = shape.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = fgColor,
                    maxLines = 1
                )
            }
        }
    }

    if (mask.isActive) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            EditsCustomChip(
                label = if (mask.inverted) "Invert: ON" else "Invert",
                selected = mask.inverted,
                onClick = { onUpdateVideoMask(mask.copy(inverted = !mask.inverted), true) },
                hapticsEnabled = hapticsEnabled,
                testTag = "mask_panel_invert_chip"
            )
            if (showFineTune) {
                EditsCustomChip(
                    label = if (hasMaskKeyframeAtPlayhead) "Keyed ◆" else "Keyframe ◇",
                    selected = hasMaskKeyframeAtPlayhead,
                    onClick = onToggleMaskKeyframe,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "mask_panel_keyframe_chip"
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            EditsCustomChip(
                label = "Reset",
                selected = false,
                onClick = { onUpdateVideoMask(VideoMaskSpec(shape = mask.shape), true) },
                hapticsEnabled = hapticsEnabled,
                testTag = "mask_panel_reset_chip"
            )
        }

        EditsCustomSlider(
            label = "Feather",
            value = mask.feather,
            valueRange = 0f..1f,
            valueText = "${(mask.feather * 100f).roundToInt()}%",
            onValueChange = { next -> onUpdateVideoMask(mask.copy(feather = next), true) },
            hapticsEnabled = hapticsEnabled,
            testTag = "mask_panel_feather_slider"
        )
        if (showFineTune) {
            EditsCustomSlider(
                label = "Rotation",
                value = mask.rotationDegrees,
                valueRange = -180f..180f,
                bipolar = true,
                valueText = "${mask.rotationDegrees.roundToInt()}°",
                onValueChange = { next -> onUpdateVideoMask(mask.copy(rotationDegrees = next), true) },
                hapticsEnabled = hapticsEnabled,
                testTag = "mask_panel_rotation_slider"
            )
            if (mask.shape == VideoMaskShape.RECTANGLE) {
                EditsCustomSlider(
                    label = "Corner Radius",
                    value = mask.cornerRadius,
                    valueRange = 0f..0.5f,
                    valueText = "${(mask.cornerRadius * 200f).roundToInt()}%",
                    onValueChange = { next -> onUpdateVideoMask(mask.copy(cornerRadius = next), true) },
                    hapticsEnabled = hapticsEnabled,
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
        EditsCustomChip(
            label = if (chromaKey.enabled) "Chroma ON" else "Chroma OFF",
            selected = chromaKey.enabled,
            onClick = { onUpdateChromaKey(chromaKey.copy(enabled = !chromaKey.enabled), true) },
            hapticsEnabled = hapticsEnabled,
            testTag = "chroma_enable_chip"
        )
        EditsCustomChip(
            label = if (isEyedropperActive) "Picking…" else "Pick Color",
            selected = isEyedropperActive,
            onClick = {
                if (!chromaKey.enabled) {
                    onUpdateChromaKey(chromaKey.copy(enabled = true), true)
                }
                onToggleEyedropper(!isEyedropperActive)
            },
            hapticsEnabled = hapticsEnabled,
            testTag = "chroma_eyedropper_chip"
        )
        if (showFineTune) {
            EditsCustomChip(
                label = if (chromaKey.showAlphaMatte) "Matte: B&W" else "Matte View",
                selected = chromaKey.showAlphaMatte,
                onClick = {
                    onUpdateChromaKey(
                        chromaKey.copy(enabled = true, showAlphaMatte = !chromaKey.showAlphaMatte),
                        true
                    )
                },
                hapticsEnabled = hapticsEnabled,
                testTag = "chroma_matte_view_chip"
            )
        }
    }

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
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clickable {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onToggleEyedropper(!isEyedropperActive)
                }
                .testTag("chroma_current_color_swatch")
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color(chromaKey.keyColorHex))
            )
        }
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
                border = if (selected) {
                    BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface)
                } else if (!LocalStudioBorderless.current) {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                } else {
                    null
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(28.dp)
                    .testTag("chroma_preset_${name.lowercase()}")
            ) {}
        }
    }

    if (chromaKey.enabled) {
        EditsCustomSlider(
            label = "Strength",
            value = chromaKey.strength,
            valueRange = 0.02f..1f,
            valueText = "${(chromaKey.strength * 100f).roundToInt()}%",
            onValueChange = { next -> onUpdateChromaKey(chromaKey.copy(strength = next), true) },
            hapticsEnabled = hapticsEnabled,
            testTag = "chroma_strength_slider"
        )
        if (showFineTune) {
            EditsCustomSlider(
                label = "Edge Feather",
                value = chromaKey.feather,
                valueRange = 0f..1f,
                valueText = "${(chromaKey.feather * 100f).roundToInt()}%",
                onValueChange = { next -> onUpdateChromaKey(chromaKey.copy(feather = next), true) },
                hapticsEnabled = hapticsEnabled,
                testTag = "chroma_feather_slider"
            )
            EditsCustomSlider(
                label = "Spill Suppress",
                value = chromaKey.spillSuppression,
                valueRange = 0f..1f,
                valueText = "${(chromaKey.spillSuppression * 100f).roundToInt()}%",
                onValueChange = { next -> onUpdateChromaKey(chromaKey.copy(spillSuppression = next), true) },
                hapticsEnabled = hapticsEnabled,
                testTag = "chroma_spill_slider"
            )
        }
    }
}
