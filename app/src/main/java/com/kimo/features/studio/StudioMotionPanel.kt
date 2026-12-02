package com.kimo.features.studio
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import coil.compose.AsyncImage
import com.kimo.R
import com.kimo.core.model.EasingSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.motion.MotionCurveEvaluator
import com.kimo.core.motion.MotionPresetEngine
import com.kimo.core.motion.MotionPresetId
import com.kimo.core.motion.NamedMotionCurve
import com.kimo.core.motion.VisualEffectPresetId
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioSlider
import androidx.compose.ui.draw.rotate
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.KeyframeButtonState
import com.kimo.core.timeline.TimelineEngine
import com.kimo.design.components.KimoLiveFilterTile
import com.kimo.design.components.StudioIconButton
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private data class KeyframePropertyChoice(
    val property: KeyframeProperty,
    val label: String
)

private val KEYFRAME_PROPERTY_CHOICES = listOf(
    KeyframePropertyChoice(KeyframeProperty.SCALE, "Scale"),
    KeyframePropertyChoice(KeyframeProperty.TRANSLATE_X, "Pos X"),
    KeyframePropertyChoice(KeyframeProperty.TRANSLATE_Y, "Pos Y"),
    KeyframePropertyChoice(KeyframeProperty.ROTATION, "Rotate"),
    KeyframePropertyChoice(KeyframeProperty.OPACITY, "Opacity"),
    KeyframePropertyChoice(KeyframeProperty.BLUR, "Blur"),
    KeyframePropertyChoice(KeyframeProperty.VOLUME, "Volume"),
    KeyframePropertyChoice(KeyframeProperty.ANCHOR_X, "Anchor X"),
    KeyframePropertyChoice(KeyframeProperty.ANCHOR_Y, "Anchor Y")
)

@Composable
fun StudioMotionPanel(
    selectedClip: EditorClip?,
    playheadUs: Long,
    hapticsEnabled: Boolean,
    onApplyMotionPreset: (MotionPresetId) -> Unit,
    onAddKeyframeAtPlayhead: (KeyframeProperty, Float, EasingSpec) -> Unit,
    onRemoveKeyframesNearPlayhead: () -> Unit,
    onSelectEasingCurve: (EasingSpec, String) -> Unit,
    onToggleEffect: (VisualEffectPresetId) -> Unit,
    onUpdateEffectIntensity: (String, Float) -> Unit,
    modifier: Modifier = Modifier,
    previewModel: Any? = null,
    showMotionSection: Boolean = true,
    showEffectsSection: Boolean = true,
    onPreviewMotionClip: ((Long) -> Unit)? = null,
    onSeekToUs: ((Long) -> Unit)? = null,
    onToggleKeyframeAtPlayhead: (() -> Unit)? = null,
    onCopyKeyframesAtPlayhead: (() -> Unit)? = null,
    onPasteKeyframesAtPlayhead: (() -> Unit)? = null,
    onDeleteKeyframeById: ((String) -> Unit)? = null,
    onResetKeyframeProperty: ((KeyframeProperty) -> Unit)? = null,
    onUpdateClipTransitions: ((com.kimo.core.model.ClipTransitionSpec, com.kimo.core.model.ClipTransitionSpec) -> Unit)? = null,
    copiedKeyframesCount: Int = 0
) {
    if (selectedClip == null) {
        Text(
            text = "Tap any video, photo, or text clip to add motion or color filters.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier
        )
        return
    }

    val detectedPreset = remember(selectedClip.id, selectedClip.keyframes) {
        MotionPresetEngine.detectAppliedPreset(selectedClip.keyframes)
    }
    var selectedPreset by remember(selectedClip.id, detectedPreset) { mutableStateOf(detectedPreset) }
    var selectedPropertyChoice by remember(selectedClip.id) { mutableStateOf(KEYFRAME_PROPERTY_CHOICES.first()) }
    val initialCurve = remember(selectedClip.id, selectedClip.keyframes) {
        val clipEasing = selectedClip.keyframes.firstOrNull()?.easing
        MotionCurveEvaluator.namedCurves.firstOrNull { it.easing == clipEasing }
            ?: MotionCurveEvaluator.namedCurves[1] // Ease Out default
    }
    var selectedCurve by remember(selectedClip.id, initialCurve.id) { mutableStateOf(initialCurve) }

    val localTimeUs = (playheadUs - selectedClip.timelineStartUs).coerceAtLeast(0L)
    val evaluatedTransform = remember(selectedClip, localTimeUs) {
        MotionCurveEvaluator.evaluateTransformAt(selectedClip, localTimeUs)
    }
    val hasKeyframeNearPlayhead = remember(selectedClip.keyframes, localTimeUs) {
        selectedClip.keyframes.any { abs(it.timeOffsetUs - localTimeUs) <= 180_000L }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
    ) {
        if (showMotionSection) {
            // 1. One-tap Motion Presets
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Motion Style",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (selectedClip.keyframes.isEmpty()) "No motion" else "${selectedClip.keyframes.size} motion point(s)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false
                )
            }

            val motionPreviewTransition = rememberInfiniteTransition(label = "motion_tiles_loop")
            val motionPhase by motionPreviewTransition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 2200, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "motion_tile_phase"
            )
            val view = LocalView.current

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MotionPresetId.entries.forEach { preset ->
                    LiveMotionPresetPreviewTile(
                        preset = preset,
                        previewModel = previewModel,
                        phase = motionPhase,
                        selected = selectedPreset == preset,
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            selectedPreset = preset
                            onApplyMotionPreset(preset)
                            if (preset != MotionPresetId.NONE) {
                                onPreviewMotionClip?.invoke(selectedClip.timelineStartUs)
                            }
                        }
                    )
                }
            }

            // 1b. Multi-Track Clip Transitions (In / Out) with live animated previews
            if (onUpdateClipTransitions != null) {
                var editingOutTransition by remember(selectedClip.id) { mutableStateOf(false) }
                val activeSpec = if (editingOutTransition) selectedClip.outTransition else selectedClip.inTransition
                val activeType = com.kimo.core.motion.TimelineTransitionType.fromId(activeSpec.type)
                val previewBmp = previewModel as? androidx.compose.ui.graphics.ImageBitmap
                val previewAsync = previewModel.takeUnless { it is androidx.compose.ui.graphics.ImageBitmap }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Clip Transition",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.kimo.design.components.StudioBorderlessButton(
                            text = "In",
                            selected = !editingOutTransition,
                            onClick = { editingOutTransition = false },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "transition_mode_in"
                        )
                        com.kimo.design.components.StudioBorderlessButton(
                            text = "Out",
                            selected = editingOutTransition,
                            onClick = { editingOutTransition = true },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "transition_mode_out"
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    com.kimo.core.motion.TimelineTransitionType.entries.forEach { trType ->
                        com.kimo.core.motion.TimelineTransitionPreviewTile(
                            transition = trType,
                            liveBitmap = previewBmp,
                            previewModel = previewAsync,
                            phase = motionPhase,
                            selected = activeType == trType,
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                val nextSpec = activeSpec.copy(type = trType.id)
                                if (editingOutTransition) {
                                    onUpdateClipTransitions(selectedClip.inTransition, nextSpec)
                                } else {
                                    onUpdateClipTransitions(nextSpec, selectedClip.outTransition)
                                }
                                if (trType != com.kimo.core.motion.TimelineTransitionType.NONE) {
                                    onPreviewMotionClip?.invoke(selectedClip.timelineStartUs)
                                }
                            }
                        )
                    }
                }

                if (activeType != com.kimo.core.motion.TimelineTransitionType.NONE) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Duration",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${activeSpec.durationMs} ms",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = activeSpec.durationMs.toFloat().coerceIn(150f, 1500f),
                        onValueChange = { ms ->
                            val nextSpec = activeSpec.copy(durationMs = ms.toLong())
                            if (editingOutTransition) {
                                onUpdateClipTransitions(selectedClip.inTransition, nextSpec)
                            } else {
                                onUpdateClipTransitions(nextSpec, selectedClip.outTransition)
                            }
                        },
                        valueRange = 150f..1500f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                            .testTag("transition_duration_slider")
                    )
                }
            }

            // 2. Dedicated Keyframe Inspector (Property list, mini keyframe timeline, prev/next, copy/paste, delete, reset)
            var showAdvancedCurve by remember(selectedClip.id) { mutableStateOf(false) }
            val propKeyframes = remember(selectedClip.keyframes, selectedPropertyChoice.property) {
                selectedClip.keyframes
                    .filter { it.enabled && it.property == selectedPropertyChoice.property }
                    .sortedBy { it.timeOffsetUs }
            }
            var selectedKfId by remember(selectedClip.id, selectedPropertyChoice.property) {
                mutableStateOf<String?>(null)
            }
            val activeSelectedKf = propKeyframes.firstOrNull { it.id == selectedKfId }
                ?: propKeyframes.firstOrNull { abs(it.timeOffsetUs - localTimeUs) <= 150_000L }
            val prevKfUs = MotionCurveEvaluator.findPrevKeyframeTimelineUs(selectedClip, playheadUs)
            val nextKfUs = MotionCurveEvaluator.findNextKeyframeTimelineUs(selectedClip, playheadUs)
            val kfState = MotionCurveEvaluator.evaluateKeyframeButtonState(selectedClip, playheadUs)
            val clipDurUs = TimelineEngine.clipDurationUs(selectedClip).coerceAtLeast(1L)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Keyframe Inspector",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = String.format("@ %.2fs • %d %s", localTimeUs / 1_000_000f, propKeyframes.size, selectedPropertyChoice.label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }

            StudioExpressiveButtonGroup(
                items = KEYFRAME_PROPERTY_CHOICES,
                selectedItem = selectedPropertyChoice,
                labelFor = { it.label },
                onSelect = { selectedPropertyChoice = it },
                hapticsEnabled = hapticsEnabled,
                testTagPrefix = "kf_property"
            )

            // Mini Keyframe Timeline Strip for selected property
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .testTag("motion_kf_mini_timeline")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    )
                    val playheadFrac = (localTimeUs.toFloat() / clipDurUs.toFloat()).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(playheadFrac.coerceAtLeast(0.005f))
                            .height(2.dp)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (propKeyframes.isEmpty()) {
                            Text(
                                text = "Tap + Keyframe or pinch/drag preview to animate",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            propKeyframes.forEachIndexed { idx, kf ->
                                val isSelectedDiamond = kf.id == activeSelectedKf?.id
                                Surface(
                                    onClick = {
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        selectedKfId = kf.id
                                        onSeekToUs?.invoke(selectedClip.timelineStartUs + kf.timeOffsetUs)
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isSelectedDiamond) {
                                        KimoDesign.colors.keyframeActive.copy(alpha = 0.22f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelectedDiamond) KimoDesign.colors.keyframeActive else KimoDesign.colors.keyframeIdle
                                    ),
                                    modifier = Modifier.testTag("motion_kf_item_$idx")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .rotate(45f)
                                                .background(if (isSelectedDiamond) KimoDesign.colors.keyframeActive else KimoDesign.colors.keyframeIdle)
                                        )
                                        Text(
                                            text = String.format("%.1fs", kf.timeOffsetUs / 1_000_000f),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            val evaluatedValue = when (selectedPropertyChoice.property) {
                KeyframeProperty.SCALE -> evaluatedTransform.scaleX
                KeyframeProperty.TRANSLATE_X -> evaluatedTransform.translateX
                KeyframeProperty.TRANSLATE_Y -> evaluatedTransform.translateY
                KeyframeProperty.ROTATION -> evaluatedTransform.rotationDegrees
                KeyframeProperty.OPACITY -> evaluatedTransform.opacity
                KeyframeProperty.BLUR -> MotionCurveEvaluator.evaluateBlurAt(selectedClip, localTimeUs)
                KeyframeProperty.VOLUME -> MotionCurveEvaluator.evaluateVolumeAt(selectedClip, localTimeUs)
                KeyframeProperty.ANCHOR_X -> evaluatedTransform.anchorX
                KeyframeProperty.ANCHOR_Y -> evaluatedTransform.anchorY
                else -> 1f
            }
            val valueRange = when (selectedPropertyChoice.property) {
                KeyframeProperty.SCALE -> 0.25f..3.0f
                KeyframeProperty.TRANSLATE_X, KeyframeProperty.TRANSLATE_Y -> -0.95f..0.95f
                KeyframeProperty.ROTATION -> -180f..180f
                KeyframeProperty.OPACITY -> 0f..1f
                KeyframeProperty.BLUR -> 0f..12f
                KeyframeProperty.VOLUME -> 0f..2f
                KeyframeProperty.ANCHOR_X, KeyframeProperty.ANCHOR_Y -> 0f..1f
                else -> 0f..1f
            }
            var draftKfValue by remember(selectedClip.id, selectedPropertyChoice.property, localTimeUs, evaluatedValue) {
                mutableFloatStateOf(evaluatedValue.coerceIn(valueRange.start, valueRange.endInclusive))
            }
            val formattedValue = when (selectedPropertyChoice.property) {
                KeyframeProperty.OPACITY -> "${(draftKfValue * 100).toInt()}%"
                KeyframeProperty.VOLUME -> "${(draftKfValue * 100).toInt()}%"
                KeyframeProperty.SCALE -> String.format("%.2fx", draftKfValue)
                KeyframeProperty.ROTATION -> "${draftKfValue.toInt()}°"
                KeyframeProperty.BLUR -> String.format("%.1fpx", draftKfValue)
                KeyframeProperty.ANCHOR_X, KeyframeProperty.ANCHOR_Y -> "${(draftKfValue * 100).toInt()}%"
                else -> String.format("%.2f", draftKfValue)
            }
            StudioSlider(
                label = "${selectedPropertyChoice.label} Value",
                valueText = formattedValue,
                value = draftKfValue,
                valueRange = valueRange,
                onValueChange = { draftKfValue = it },
                onValueChangeFinished = {
                    onAddKeyframeAtPlayhead(
                        selectedPropertyChoice.property,
                        draftKfValue,
                        selectedCurve.easing
                    )
                },
                testTag = "motion_kf_value_slider"
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioIconButton(
                    icon = AppIcons.ChevronLeft,
                    contentDescription = "Previous keyframe",
                    enabled = prevKfUs != null && onSeekToUs != null,
                    onClick = { prevKfUs?.let { onSeekToUs?.invoke(it) } },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "motion_kf_prev_button"
                )
                StudioBorderlessButton(
                    text = if (kfState == KeyframeButtonState.KEYFRAME_AT_CURRENT_TIME) "Remove ◆" else "+ Keyframe",
                    leadingIcon = if (kfState == KeyframeButtonState.KEYFRAME_AT_CURRENT_TIME) AppIcons.Sweep else AppIcons.Add,
                    selected = true,
                    tint = if (kfState == KeyframeButtonState.KEYFRAME_AT_CURRENT_TIME) KimoDesign.colors.destructive else null,
                    onClick = {
                        if (kfState == KeyframeButtonState.KEYFRAME_AT_CURRENT_TIME) {
                            onRemoveKeyframesNearPlayhead()
                        } else if (onToggleKeyframeAtPlayhead != null) {
                            onToggleKeyframeAtPlayhead()
                        } else {
                            onAddKeyframeAtPlayhead(
                                selectedPropertyChoice.property,
                                draftKfValue,
                                selectedCurve.easing
                            )
                        }
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "motion_add_keyframe_button"
                )
                StudioIconButton(
                    icon = AppIcons.ChevronRight,
                    contentDescription = "Next keyframe",
                    enabled = nextKfUs != null && onSeekToUs != null,
                    onClick = { nextKfUs?.let { onSeekToUs?.invoke(it) } },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "motion_kf_next_button"
                )
                if (onCopyKeyframesAtPlayhead != null) {
                    StudioBorderlessButton(
                        text = "Copy",
                        leadingIcon = AppIcons.Copy,
                        enabled = hasKeyframeNearPlayhead,
                        onClick = onCopyKeyframesAtPlayhead,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "motion_kf_copy_button"
                    )
                }
                if (onPasteKeyframesAtPlayhead != null) {
                    StudioBorderlessButton(
                        text = if (copiedKeyframesCount > 0) "Paste ($copiedKeyframesCount)" else "Paste",
                        leadingIcon = AppIcons.Paste,
                        enabled = copiedKeyframesCount > 0,
                        onClick = onPasteKeyframesAtPlayhead,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "motion_kf_paste_button"
                    )
                }
                if (activeSelectedKf != null && onDeleteKeyframeById != null) {
                    StudioBorderlessButton(
                        text = "Delete",
                        leadingIcon = AppIcons.Delete,
                        tint = KimoDesign.colors.destructive,
                        onClick = {
                            onDeleteKeyframeById(activeSelectedKf.id)
                            selectedKfId = null
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "motion_kf_delete_selected_button"
                    )
                }
                if (onResetKeyframeProperty != null) {
                    StudioBorderlessButton(
                        text = "Reset ${selectedPropertyChoice.label}",
                        leadingIcon = AppIcons.Reset,
                        onClick = { onResetKeyframeProperty(selectedPropertyChoice.property) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "motion_kf_reset_property_button"
                    )
                }
            }

            // 3. Interpolation Selector + Optional Collapsible Advanced Curve Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Interpolation",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                StudioBorderlessButton(
                    text = if (showAdvancedCurve) "Hide Curve" else "Curve Graph",
                    leadingIcon = if (showAdvancedCurve) AppIcons.ExpandLess else AppIcons.ExpandMore,
                    onClick = { showAdvancedCurve = !showAdvancedCurve },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "motion_toggle_advanced_curve"
                )
            }

            StudioExpressiveButtonGroup(
                items = MotionCurveEvaluator.namedCurves,
                selectedItem = selectedCurve,
                labelFor = { it.label },
                onSelect = { curve ->
                    selectedCurve = curve
                    onSelectEasingCurve(curve.easing, curve.label)
                },
                hapticsEnabled = hapticsEnabled,
                testTagPrefix = "easing_curve"
            )

            if (showAdvancedCurve) {
                MotionCurveGraphCard(
                    curve = selectedCurve,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (showEffectsSection) {
            // 4. GL Looks & Shaders + Live Intensity Sliders
        Spacer(modifier = Modifier.height(2.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = AppIcons.Sparkle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = stringResource(R.string.studio_effects_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        val effectsView = LocalView.current
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VisualEffectPresetId.entries.forEach { preset ->
                val isActive = selectedClip.effects.any { it.effectType == preset.effectType && it.enabled }
                LiveVisualEffectPreviewTile(
                    preset = preset,
                    previewModel = previewModel,
                    selected = isActive,
                    onClick = {
                        KimoHaptics.performSnapTick(effectsView, hapticsEnabled)
                        onToggleEffect(preset)
                    }
                )
            }
        }

        val activePresetEffects = selectedClip.effects.filter { spec ->
            spec.enabled && VisualEffectPresetId.entries.any { it.effectType == spec.effectType }
        }
        if (activePresetEffects.isNotEmpty()) {
            activePresetEffects.forEach { effect ->
                val presetName = VisualEffectPresetId.entries
                    .firstOrNull { it.effectType == effect.effectType }
                    ?.label ?: effect.effectType
                StudioSlider(
                    label = "$presetName Strength",
                    valueText = "${(effect.intensity * 100).toInt()}%",
                    value = effect.intensity.coerceIn(0.05f, 1f),
                    valueRange = 0.05f..1f,
                    onValueChange = { onUpdateEffectIntensity(effect.effectType, it) },
                    testTag = "effect_slider_${effect.effectType}"
                )
            }
        }
        }
    }
}

@Composable
private fun MotionCurveGraphCard(
    curve: NamedMotionCurve,
    modifier: Modifier = Modifier
) {
    val points = remember(curve.id) {
        MotionCurveEvaluator.sampleCurve(curve.easing, samples = 44)
    }
    val transition = rememberInfiniteTransition(label = "curve_preview_dot")
    val animProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "curve_dot_t"
    )
    val easedDotY = remember(curve.id, animProgress) {
        MotionCurveEvaluator.evaluateEasing(curve.easing, animProgress)
    }
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = KimoDesign.colors.mediaStageBackground,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
        modifier = modifier.testTag("motion_curve_graph")
    ) {
        Column(modifier = Modifier.padding(KimoSpacing.sm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = EditorIcons.Motion,
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = curve.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = KimoDesign.colors.mediaStageOnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(primaryColor.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = curve.easing.type.name.replace('_', ' '),
                        style = MaterialTheme.typography.labelSmall,
                        color = primaryColor,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
            ) {
                val padX = 14.dp.toPx()
                val padY = 18.dp.toPx()
                val plotW = (size.width - padX * 2f).coerceAtLeast(1f)
                val plotH = (size.height - padY * 2f).coerceAtLeast(1f)

                fun mapX(nx: Float): Float = padX + nx * plotW
                fun mapY(ny: Float): Float = padY + (1f - ny) * plotH

                // Reference baseline (y=0, y=0.5, y=1) and diagonal linear reference
                listOf(0f, 0.5f, 1f).forEach { yNorm ->
                    val yPx = mapY(yNorm)
                    drawLine(
                        color = gridColor,
                        start = Offset(padX, yPx),
                        end = Offset(padX + plotW, yPx),
                        strokeWidth = 1.dp.toPx()
                    )
                }
                drawLine(
                    color = gridColor,
                    start = Offset(mapX(0f), mapY(0f)),
                    end = Offset(mapX(1f), mapY(1f)),
                    strokeWidth = 1.dp.toPx()
                )

                val path = Path()
                points.forEachIndexed { idx, (px, py) ->
                    val cx = mapX(px)
                    val cy = mapY(py)
                    if (idx == 0) path.moveTo(cx, cy) else path.lineTo(cx, cy)
                }
                drawPath(
                    path = path,
                    color = primaryColor,
                    style = Stroke(
                        width = 2.8.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )

                // Start & End anchor dots
                drawCircle(
                    color = gridColor.copy(alpha = 0.75f),
                    radius = 3.5.dp.toPx(),
                    center = Offset(mapX(0f), mapY(0f))
                )
                drawCircle(
                    color = gridColor.copy(alpha = 0.75f),
                    radius = 3.5.dp.toPx(),
                    center = Offset(mapX(1f), mapY(1f))
                )

                // Animated traversal dot showing curve velocity
                drawCircle(
                    color = secondaryColor,
                    radius = 5.5.dp.toPx(),
                    center = Offset(mapX(animProgress), mapY(easedDotY))
                )
            }
        }
    }
}

@Composable
private fun LiveMotionPresetPreviewTile(
    preset: MotionPresetId,
    previewModel: Any?,
    phase: Float,
    selected: Boolean,
    onClick: () -> Unit
) {
    val wave = sin(phase * 2.0 * PI).toFloat()
    val smoothT = (1f - kotlin.math.cos(phase * PI).toFloat()) * 0.5f

    val animScale = when (preset) {
        MotionPresetId.KEN_BURNS -> 1.0f + 0.20f * smoothT
        MotionPresetId.ZOOM_IN_FOCUS -> 1.0f + 0.28f * smoothT
        MotionPresetId.ZOOM_OUT_REVEAL -> 1.28f - 0.26f * smoothT
        MotionPresetId.PAN_LEFT -> 1.18f
        MotionPresetId.SPRING_POP -> if (phase < 0.4f) 0.72f + (phase / 0.4f) * 0.36f else 1.0f + 0.04f * wave
        MotionPresetId.TILT_FLOAT -> 1.12f
        MotionPresetId.PULSE_SPOTLIGHT -> 1.04f + 0.12f * abs(wave)
        MotionPresetId.NONE -> 1.0f
    }
    val animTxPx = when (preset) {
        MotionPresetId.KEN_BURNS -> -8f + 16f * smoothT
        MotionPresetId.PAN_LEFT -> 12f - 24f * smoothT
        else -> 0f
    }
    val animTyPx = when (preset) {
        MotionPresetId.KEN_BURNS -> 4f - 8f * smoothT
        MotionPresetId.TILT_FLOAT -> 5f * wave
        else -> 0f
    }
    val animRot = when (preset) {
        MotionPresetId.TILT_FLOAT -> 4.5f * wave
        else -> 0f
    }
    val animAlpha = if (preset == MotionPresetId.SPRING_POP && phase < 0.25f) {
        (phase / 0.25f).coerceIn(0.2f, 1f)
    } else 1f

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.32f)
        ),
        modifier = Modifier
            .width(92.dp)
            .clickable(onClick = onClick)
            .testTag("motion_preset_${preset.label}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                    .background(Color(0xFF141821)),
                contentAlignment = Alignment.Center
            ) {
                val previewBmp = previewModel as? androidx.compose.ui.graphics.ImageBitmap
                val previewAsync = previewModel.takeUnless { it is androidx.compose.ui.graphics.ImageBitmap }
                val motionMod = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = animScale
                        scaleY = animScale
                        translationX = animTxPx
                        translationY = animTyPx
                        rotationZ = animRot
                        alpha = animAlpha
                    }
                when {
                    previewBmp != null -> {
                        androidx.compose.foundation.Image(
                            bitmap = previewBmp,
                            contentDescription = preset.label,
                            contentScale = ContentScale.Crop,
                            modifier = motionMod
                        )
                    }
                    previewAsync != null -> {
                        AsyncImage(
                            model = previewAsync,
                            contentDescription = preset.label,
                            contentScale = ContentScale.Crop,
                            modifier = motionMod
                        )
                    }
                    else -> {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .graphicsLayer {
                                    scaleX = animScale
                                    scaleY = animScale
                                    translationX = animTxPx
                                    translationY = animTyPx
                                    rotationZ = animRot
                                    alpha = animAlpha
                                }
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
                        )
                    }
                }

                if (selected) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(16.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = AppIcons.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 5.dp)
            ) {
                Text(
                    text = preset.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = preset.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun LiveVisualEffectPreviewTile(
    preset: VisualEffectPresetId,
    previewModel: Any?,
    selected: Boolean,
    onClick: () -> Unit
) {
    val gradeSpec = remember(preset) {
        when (preset) {
            VisualEffectPresetId.MONO_NOIR -> ColorGradeSpec(enabled = true, saturation = -1f, contrast = 0.16f)
            VisualEffectPresetId.VIVID_POP -> ColorGradeSpec(enabled = true, saturation = 0.55f, contrast = 0.12f)
            VisualEffectPresetId.CINEMA_CONTRAST -> ColorGradeSpec(enabled = true, contrast = 0.24f, vignette = 0.25f)
            VisualEffectPresetId.WARM_BLOOM -> ColorGradeSpec(enabled = true, temperature = 0.28f, brightness = 0.05f, fade = 0.12f)
            VisualEffectPresetId.COOL_STUDIO -> ColorGradeSpec(enabled = true, temperature = -0.28f, contrast = 0.08f)
            VisualEffectPresetId.SOFT_BLUR -> ColorGradeSpec(enabled = true, contrast = -0.05f)
        }
    }
    KimoLiveFilterTile(
        label = preset.label,
        gradeSpec = gradeSpec,
        selected = selected,
        previewModel = previewModel,
        blurRadius = if (preset == VisualEffectPresetId.SOFT_BLUR) 2.5.dp else 0.dp,
        tileWidth = 90.dp,
        previewHeight = 60.dp,
        onClick = onClick,
        testTag = "effect_chip_${preset.effectType}"
    )
}
