package com.kimo.features.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kimo.core.model.AutoReframePacing
import com.kimo.core.model.EditorClip
import com.kimo.core.model.PrivacyBlurRegion
import com.kimo.core.model.PrivacyBlurShape
import com.kimo.core.model.PrivacyBlurStyle
import com.kimo.core.model.TrackType
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.components.StudioSlider
import com.kimo.design.tokens.KimoHaptics
import kotlin.math.roundToInt

/**
 * Compact 2D Motion Tracking control card shown inside the `Animate / Motion` tool panel.
 * Lets creators pin Text, Stickers, Doodles, or Overlay clips onto any moving face/object
 * in the underlying video using the glowing emerald on-canvas Target Reticle.
 */
@Composable
fun StudioMotionTrackingCard(
    selectedClip: EditorClip?,
    selectedTrackType: TrackType?,
    isTrackingReticleOpen: Boolean,
    trackingProgress: Float?,
    hapticsEnabled: Boolean,
    onToggleReticle: (Boolean) -> Unit,
    onUpdateTrackSmoothness: (Float) -> Unit,
    onClearTrack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val binding = selectedClip?.motionTrackBinding
    val emerald = Color(0xFF34D399)
    val canPinOverlay = selectedClip != null &&
        selectedTrackType != TrackType.VIDEO &&
        selectedTrackType?.isVisualTrack == true

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF141821),
        border = BorderStroke(
            width = 1.dp,
            color = if (binding != null || isTrackingReticleOpen) emerald.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.1f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_motion_tracking_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "2D Object / Face Tracking",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Text(
                        text = when {
                            trackingProgress != null -> "Analyzing frames ${(trackingProgress * 100f).roundToInt()}%…"
                            binding != null -> "Pinned via ${binding.mode.label}"
                            canPinOverlay -> "Lock this layer to any moving subject"
                            else -> "Select Text, Sticker, or Overlay to pin"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (binding != null) emerald else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (binding != null) {
                        StudioSelectableChip(
                            label = "Clear",
                            selected = false,
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onClearTrack()
                            },
                            testTag = "motion_track_clear_chip"
                        )
                    }
                    Surface(
                        onClick = {
                            if (canPinOverlay && trackingProgress == null) {
                                KimoHaptics.performConfirm(view, hapticsEnabled)
                                onToggleReticle(!isTrackingReticleOpen)
                            }
                        },
                        shape = CircleShape,
                        color = when {
                            !canPinOverlay -> Color.White.copy(alpha = 0.06f)
                            isTrackingReticleOpen -> emerald
                            else -> emerald.copy(alpha = 0.2f)
                        },
                        border = BorderStroke(1.dp, if (canPinOverlay) emerald else Color.White.copy(alpha = 0.12f)),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 34.dp)
                            .testTag("motion_track_reticle_toggle_btn")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Sparkle,
                                contentDescription = "Toggle tracking target reticle",
                                tint = when {
                                    !canPinOverlay -> Color.White.copy(alpha = 0.4f)
                                    isTrackingReticleOpen -> Color(0xFF062018)
                                    else -> emerald
                                },
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (isTrackingReticleOpen) "Reticle ON" else "Track Subject",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    !canPinOverlay -> Color.White.copy(alpha = 0.45f)
                                    isTrackingReticleOpen -> Color(0xFF062018)
                                    else -> Color.White
                                }
                            )
                        }
                    }
                }
            }

            if (trackingProgress != null) {
                LinearProgressIndicator(
                    progress = { trackingProgress.coerceIn(0f, 1f) },
                    color = emerald,
                    trackColor = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                )
            } else if (binding != null) {
                StudioSlider(
                    label = "Track Smooth",
                    value = binding.smoothness,
                    valueRange = 0f..1f,
                    valueText = "${(binding.smoothness * 100f).roundToInt()}%",
                    onValueChange = onUpdateTrackSmoothness,
                    testTag = "motion_track_smoothness_slider"
                )
            }
        }
    }
}

/**
 * 1-Tap Smart Auto-Reframe panel embedded cleanly inside the `Canvas / Format` tool panel.
 */
@Composable
fun StudioAutoReframeSection(
    targetAspectLabel: String,
    selectedPacing: AutoReframePacing,
    progress: Float?,
    hapticsEnabled: Boolean,
    onSelectPacing: (AutoReframePacing) -> Unit,
    onRunAutoReframe: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF141821),
        border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_auto_reframe_section")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Smart Auto-Reframe",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Text(
                        text = "Keep faces & action centered for $targetAspectLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StudioBorderlessButton(
                    text = if (progress != null) "${(progress * 100f).roundToInt()}%" else "Auto-Reframe",
                    leadingIcon = AppIcons.Sparkle,
                    selected = progress == null,
                    enabled = progress == null,
                    onClick = {
                        KimoHaptics.performConfirm(view, hapticsEnabled)
                        onRunAutoReframe()
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "format_auto_reframe_run_btn"
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                AutoReframePacing.entries.forEach { pacing ->
                    StudioSelectableChip(
                        label = pacing.label,
                        selected = pacing == selectedPacing,
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onSelectPacing(pacing)
                        },
                        testTag = "auto_reframe_pacing_${pacing.name.lowercase()}"
                    )
                }
            }

            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    color = Color(0xFF34D399),
                    trackColor = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                )
            }
        }
    }
}

/**
 * Tracked Privacy Blur & Mosaic sub-panel inside `StudioCompositingPanel`.
 */
@Composable
internal fun PrivacyBlurSubPanel(
    regions: List<PrivacyBlurRegion>,
    selectedRegionId: String?,
    isEditMode: Boolean,
    showFineTune: Boolean = true,
    trackingProgress: Float?,
    hapticsEnabled: Boolean,
    onToggleEditMode: (Boolean) -> Unit,
    onSelectRegion: (String) -> Unit,
    onAddBlurBox: () -> Unit,
    onAutoDetectFaces: () -> Unit,
    onTrackSelectedBox: (PrivacyBlurRegion) -> Unit,
    onUpdateRegion: (PrivacyBlurRegion, Boolean) -> Unit,
    onRemoveRegion: (String) -> Unit
) {
    val view = LocalView.current
    val activeRegion = regions.firstOrNull { it.id == selectedRegionId } ?: regions.firstOrNull()
    val cyan = Color(0xFF38BDF8)

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    ) {
        StudioSelectableChip(
            label = if (trackingProgress != null) "Scanning ${(trackingProgress * 100f).roundToInt()}%" else "Auto-Blur Faces",
            selected = trackingProgress != null,
            onClick = {
                if (trackingProgress == null) {
                    KimoHaptics.performConfirm(view, hapticsEnabled)
                    onAutoDetectFaces()
                }
            },
            testTag = "privacy_auto_faces_chip"
        )
        StudioSelectableChip(
            label = "+ Blur Box",
            selected = false,
            onClick = {
                KimoHaptics.performConfirm(view, hapticsEnabled)
                onAddBlurBox()
            },
            testTag = "privacy_add_box_chip"
        )
        if (regions.isNotEmpty()) {
            StudioSelectableChip(
                label = if (isEditMode) "Edit Box ON" else "Edit on Canvas",
                selected = isEditMode,
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onToggleEditMode(!isEditMode)
                },
                testTag = "privacy_toggle_canvas_edit_chip"
            )
        }
    }

    if (trackingProgress != null) {
        LinearProgressIndicator(
            progress = { trackingProgress.coerceIn(0f, 1f) },
            color = cyan,
            trackColor = Color.White.copy(alpha = 0.12f),
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
        )
    }

    if (regions.isEmpty()) {
        Text(
            text = "Tap Auto-Blur Faces to mask every face across frames, or + Blur Box to pixelate/blur a custom area.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 4.dp)
        )
        return
    }

    // Region selector pills
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    ) {
        regions.forEach { reg ->
            val selected = activeRegion?.id == reg.id
            val trackedSuffix = if (reg.keyframes.size > 1) " • Tracked" else ""
            StudioSelectableChip(
                label = "${reg.label}$trackedSuffix",
                selected = selected,
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onSelectRegion(reg.id)
                },
                testTag = "privacy_region_pill_${reg.id}"
            )
        }
    }

    if (activeRegion != null) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            if (showFineTune) {
                PrivacyBlurStyle.entries.forEach { style ->
                    StudioSelectableChip(
                        label = style.label,
                        selected = activeRegion.style == style,
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onUpdateRegion(activeRegion.copy(style = style), true)
                        },
                        testTag = "privacy_style_${style.name.lowercase()}"
                    )
                }
                PrivacyBlurShape.entries.forEach { shape ->
                    StudioSelectableChip(
                        label = shape.label,
                        selected = activeRegion.shape == shape,
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onUpdateRegion(activeRegion.copy(shape = shape), true)
                        },
                        testTag = "privacy_shape_${shape.name.lowercase()}"
                    )
                }
                StudioSelectableChip(
                    label = "Track Box",
                    selected = activeRegion.keyframes.size > 1,
                    onClick = {
                        if (trackingProgress == null) {
                            KimoHaptics.performConfirm(view, hapticsEnabled)
                            onTrackSelectedBox(activeRegion)
                        }
                    },
                    testTag = "privacy_track_selected_chip"
                )
            }
            StudioSelectableChip(
                label = "Remove",
                selected = false,
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onRemoveRegion(activeRegion.id)
                },
                testTag = "privacy_remove_selected_chip"
            )
        }

        StudioSlider(
            label = if (activeRegion.style == PrivacyBlurStyle.MOSAIC) "Mosaic Block Size" else "Blur Strength",
            value = activeRegion.intensity,
            valueRange = 0.08f..1f,
            valueText = "${(activeRegion.intensity * 100f).roundToInt()}%",
            onValueChange = { next -> onUpdateRegion(activeRegion.copy(intensity = next), true) },
            testTag = "privacy_intensity_slider"
        )
        if (showFineTune) {
            StudioSlider(
                label = "Edge Feather",
                value = activeRegion.feather,
                valueRange = 0f..1f,
                valueText = "${(activeRegion.feather * 100f).roundToInt()}%",
                onValueChange = { next -> onUpdateRegion(activeRegion.copy(feather = next), true) },
                testTag = "privacy_feather_slider"
            )
        }
    }
}
