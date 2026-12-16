package com.kimo.features.studio

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.kimo.core.model.TrackingMode
import com.kimo.core.model.TrackingSelectionMode
import com.kimo.core.model.TrackingTargetType
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.components.EditsCustomActionPill
import com.kimo.design.components.EditsCustomChip
import com.kimo.design.components.EditsCustomSectionContainer
import com.kimo.design.components.EditsCustomSlider
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import kotlin.math.roundToInt

/**
 * Compact 2D Motion Tracking control card shown inside the `Animate / Motion` tool panel.
 * Lets creators pin Text, Stickers, Doodles, or Overlay clips onto any moving face/object
 * in the underlying video using the on-canvas Target Reticle.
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
    val binding = selectedClip?.motionTrackBinding
    val trackAccent = KimoDesign.colors.success
    val canPinOverlay = selectedClip != null &&
        selectedTrackType != TrackType.VIDEO &&
        selectedTrackType?.isVisualTrack == true

    EditsCustomSectionContainer(
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_motion_tracking_card")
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
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = when {
                        trackingProgress != null -> "Analyzing frames ${(trackingProgress * 100f).roundToInt()}%…"
                        binding != null -> "Pinned via ${binding.mode.label}"
                        canPinOverlay -> "Lock this layer to any moving subject"
                        else -> "Select Text, Sticker, or Overlay to pin"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (binding != null) trackAccent else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (binding != null) {
                    EditsCustomChip(
                        label = "Clear",
                        selected = false,
                        onClick = onClearTrack,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "motion_track_clear_chip"
                    )
                }
                EditsCustomActionPill(
                    text = if (isTrackingReticleOpen) "Reticle ON" else "Track Subject",
                    leadingIcon = AppIcons.Sparkle,
                    selected = canPinOverlay && isTrackingReticleOpen,
                    enabled = canPinOverlay && trackingProgress == null,
                    onClick = { onToggleReticle(!isTrackingReticleOpen) },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "motion_track_reticle_toggle_btn"
                )
            }
        }

        if (trackingProgress != null) {
            LinearProgressIndicator(
                progress = { trackingProgress.coerceIn(0f, 1f) },
                color = trackAccent,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape)
            )
        } else if (binding != null) {
            EditsCustomSlider(
                label = "Track Smooth",
                value = binding.smoothness,
                valueRange = 0f..1f,
                valueText = "${(binding.smoothness * 100f).roundToInt()}%",
                onValueChange = onUpdateTrackSmoothness,
                hapticsEnabled = hapticsEnabled,
                testTag = "motion_track_smoothness_slider"
            )
        }
    }
}

/**
 * Dedicated Face & Subject Tracking panel with selectable Face / Subject target type and
 * Auto / Manual tracking workflows for both Video follow-cam and Text/Overlay pinning.
 */
@Composable
fun StudioTrackingPanel(
    effectiveVisualClip: EditorClip?,
    selectedTrackType: TrackType?,
    draft: TrackingReticleDraft,
    isTrackingReticleOpen: Boolean,
    trackingProgress: Float?,
    hapticsEnabled: Boolean,
    onDraftChange: (TrackingReticleDraft) -> Unit,
    onToggleReticle: (Boolean) -> Unit,
    onAutoRescan: () -> Unit,
    onStartTrack: (TrackingReticleDraft) -> Unit,
    onUpdateTrackSmoothness: (Float) -> Unit,
    onClearTrack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val binding = effectiveVisualClip?.motionTrackBinding
    val trackAccent = KimoDesign.colors.success
    val isOverlayClip = effectiveVisualClip != null &&
        selectedTrackType != TrackType.VIDEO &&
        selectedTrackType?.isVisualTrack == true
    val canTrack = effectiveVisualClip != null && trackingProgress == null

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_tracking_panel")
    ) {
        EditsCustomSectionContainer(
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isOverlayClip) "Pin Layer to Target" else "Face & Subject Tracking",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when {
                            trackingProgress != null -> "Tracking ${draft.targetType.label.lowercase()} ${(trackingProgress * 100f).roundToInt()}%…"
                            binding != null -> "${binding.targetType.label} • ${binding.selectionMode.label} active"
                            draft.selectionMode == TrackingSelectionMode.AUTO ->
                                "Auto-detects ${draft.targetType.label.lowercase()} and locks smoothly across frames"
                            else -> "Drag & pinch the green reticle on canvas to select your target"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (binding != null) trackAccent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (binding != null) {
                    EditsCustomChip(
                        label = "Clear",
                        selected = false,
                        onClick = onClearTrack,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "tracking_clear_button"
                    )
                }
            }

            // Target selector: Face vs Subject
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                Text(
                    text = "Target",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TrackingTargetType.entries.forEach { target ->
                    val selected = draft.targetType == target
                    EditsCustomChip(
                        label = target.label,
                        selected = selected,
                        onClick = {
                            val nextMode = if (target == TrackingTargetType.FACE) {
                                TrackingMode.FACE_LOCK
                            } else {
                                TrackingMode.PATCH_2D
                            }
                            onDraftChange(draft.copy(targetType = target, mode = nextMode))
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = if (target == TrackingTargetType.FACE) {
                            "tracking_target_face"
                        } else {
                            "tracking_target_subject"
                        }
                    )
                }
            }

            // Selection mode: Auto vs Manual
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                Text(
                    text = "Mode",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TrackingSelectionMode.entries.forEach { selMode ->
                    val selected = draft.selectionMode == selMode
                    EditsCustomChip(
                        label = selMode.label,
                        selected = selected,
                        onClick = {
                            onDraftChange(draft.copy(selectionMode = selMode))
                            onToggleReticle(true)
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = if (selMode == TrackingSelectionMode.AUTO) {
                            "tracking_mode_auto"
                        } else {
                            "tracking_mode_manual"
                        }
                    )
                }
            }

            // Primary action bar tailored to Auto vs Manual
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                if (draft.selectionMode == TrackingSelectionMode.AUTO) {
                    EditsCustomActionPill(
                        text = "Auto-Track ${draft.targetType.label}",
                        leadingIcon = AppIcons.Sparkle,
                        selected = true,
                        enabled = canTrack,
                        onClick = {
                            KimoHaptics.performConfirm(view, hapticsEnabled)
                            onStartTrack(draft)
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "tracking_auto_start_button"
                    )
                    EditsCustomChip(
                        label = "Re-Scan",
                        selected = false,
                        enabled = canTrack,
                        onClick = {
                            onToggleReticle(true)
                            onAutoRescan()
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "tracking_auto_rescan_button"
                    )
                } else {
                    EditsCustomChip(
                        label = if (isTrackingReticleOpen) "Box ON" else "Show Box",
                        selected = isTrackingReticleOpen,
                        enabled = canTrack,
                        onClick = { onToggleReticle(!isTrackingReticleOpen) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "tracking_manual_reticle_toggle"
                    )
                    EditsCustomActionPill(
                        text = "Track Selected Box",
                        leadingIcon = AppIcons.Sparkle,
                        selected = true,
                        enabled = canTrack,
                        onClick = {
                            KimoHaptics.performConfirm(view, hapticsEnabled)
                            onStartTrack(draft)
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "tracking_manual_start_button"
                    )
                }
            }

            if (trackingProgress != null) {
                LinearProgressIndicator(
                    progress = { trackingProgress.coerceIn(0f, 1f) },
                    color = trackAccent,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                )
            }
        }

        // Behavior & smoothness fine-tuning
        EditsCustomSectionContainer(
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                EditsCustomChip(
                    label = if (isOverlayClip) "Follow Position" else "Center Subject",
                    selected = draft.pinPosition,
                    onClick = { onDraftChange(draft.copy(pinPosition = !draft.pinPosition)) },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "tracking_pin_position_chip"
                )
                EditsCustomChip(
                    label = if (isOverlayClip) "Match Scale" else "Dynamic Zoom",
                    selected = draft.pinScale,
                    onClick = { onDraftChange(draft.copy(pinScale = !draft.pinScale)) },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "tracking_pin_scale_chip"
                )
            }

            val smoothValue = binding?.smoothness ?: draft.smoothness
            EditsCustomSlider(
                label = "Track Smooth",
                value = smoothValue,
                valueRange = 0f..1f,
                valueText = "${(smoothValue * 100f).roundToInt()}%",
                onValueChange = { next ->
                    onDraftChange(draft.copy(smoothness = next))
                    if (binding != null) {
                        onUpdateTrackSmoothness(next)
                    }
                },
                hapticsEnabled = hapticsEnabled,
                testTag = "tracking_smoothness_slider"
            )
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
    EditsCustomSectionContainer(
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_auto_reframe_section")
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
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Keep faces & action centered for $targetAspectLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            EditsCustomActionPill(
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
                EditsCustomChip(
                    label = pacing.label,
                    selected = pacing == selectedPacing,
                    onClick = { onSelectPacing(pacing) },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "auto_reframe_pacing_${pacing.name.lowercase()}"
                )
            }
        }

        if (progress != null) {
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape)
            )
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

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    ) {
        EditsCustomChip(
            label = if (trackingProgress != null) "Scanning ${(trackingProgress * 100f).roundToInt()}%" else "Auto-Blur Faces",
            selected = trackingProgress != null,
            onClick = {
                if (trackingProgress == null) {
                    KimoHaptics.performConfirm(view, hapticsEnabled)
                    onAutoDetectFaces()
                }
            },
            hapticsEnabled = hapticsEnabled,
            testTag = "privacy_auto_faces_chip"
        )
        EditsCustomChip(
            label = "+ Blur Box",
            selected = false,
            onClick = {
                KimoHaptics.performConfirm(view, hapticsEnabled)
                onAddBlurBox()
            },
            hapticsEnabled = hapticsEnabled,
            testTag = "privacy_add_box_chip"
        )
        if (regions.isNotEmpty()) {
            EditsCustomChip(
                label = if (isEditMode) "Edit Box ON" else "Edit on Canvas",
                selected = isEditMode,
                onClick = { onToggleEditMode(!isEditMode) },
                hapticsEnabled = hapticsEnabled,
                testTag = "privacy_toggle_canvas_edit_chip"
            )
        }
    }

    if (trackingProgress != null) {
        LinearProgressIndicator(
            progress = { trackingProgress.coerceIn(0f, 1f) },
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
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
            EditsCustomChip(
                label = "${reg.label}$trackedSuffix",
                selected = selected,
                onClick = { onSelectRegion(reg.id) },
                hapticsEnabled = hapticsEnabled,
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
                    EditsCustomChip(
                        label = style.label,
                        selected = activeRegion.style == style,
                        onClick = { onUpdateRegion(activeRegion.copy(style = style), true) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "privacy_style_${style.name.lowercase()}"
                    )
                }
                PrivacyBlurShape.entries.forEach { shape ->
                    EditsCustomChip(
                        label = shape.label,
                        selected = activeRegion.shape == shape,
                        onClick = { onUpdateRegion(activeRegion.copy(shape = shape), true) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "privacy_shape_${shape.name.lowercase()}"
                    )
                }
                EditsCustomChip(
                    label = "Track Box",
                    selected = activeRegion.keyframes.size > 1,
                    onClick = {
                        if (trackingProgress == null) {
                            KimoHaptics.performConfirm(view, hapticsEnabled)
                            onTrackSelectedBox(activeRegion)
                        }
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "privacy_track_selected_chip"
                )
            }
            EditsCustomChip(
                label = "Remove",
                selected = false,
                onClick = { onRemoveRegion(activeRegion.id) },
                hapticsEnabled = hapticsEnabled,
                testTag = "privacy_remove_selected_chip"
            )
        }

        EditsCustomSlider(
            label = if (activeRegion.style == PrivacyBlurStyle.MOSAIC) "Mosaic Block Size" else "Blur Strength",
            value = activeRegion.intensity,
            valueRange = 0.08f..1f,
            valueText = "${(activeRegion.intensity * 100f).roundToInt()}%",
            onValueChange = { next -> onUpdateRegion(activeRegion.copy(intensity = next), true) },
            hapticsEnabled = hapticsEnabled,
            testTag = "privacy_intensity_slider"
        )
        if (showFineTune) {
            EditsCustomSlider(
                label = "Edge Feather",
                value = activeRegion.feather,
                valueRange = 0f..1f,
                valueText = "${(activeRegion.feather * 100f).roundToInt()}%",
                onValueChange = { next -> onUpdateRegion(activeRegion.copy(feather = next), true) },
                hapticsEnabled = hapticsEnabled,
                testTag = "privacy_feather_slider"
            )
        }
    }
}
