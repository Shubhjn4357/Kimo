package com.kimo.features.studio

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.material.icons.filled.Check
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
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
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
    KeyframePropertyChoice(KeyframeProperty.OPACITY, "Opacity")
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
    onPreviewMotionClip: ((Long) -> Unit)? = null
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

            // 2. Custom Animation Point Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Animate Property",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = String.format("@ %.2fs", localTimeUs / 1_000_000f),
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

            val evaluatedValue = when (selectedPropertyChoice.property) {
                KeyframeProperty.SCALE -> evaluatedTransform.scaleX
                KeyframeProperty.TRANSLATE_X -> evaluatedTransform.translateX
                KeyframeProperty.TRANSLATE_Y -> evaluatedTransform.translateY
                KeyframeProperty.ROTATION -> evaluatedTransform.rotationDegrees
                KeyframeProperty.OPACITY -> evaluatedTransform.opacity
                else -> 1f
            }
            val valueRange = when (selectedPropertyChoice.property) {
                KeyframeProperty.SCALE -> 0.4f..2.5f
                KeyframeProperty.TRANSLATE_X, KeyframeProperty.TRANSLATE_Y -> -0.6f..0.6f
                KeyframeProperty.ROTATION -> -180f..180f
                KeyframeProperty.OPACITY -> 0f..1f
                else -> 0f..1f
            }
            var draftKfValue by remember(selectedClip.id, selectedPropertyChoice.property, localTimeUs) {
                mutableFloatStateOf(evaluatedValue.coerceIn(valueRange.start, valueRange.endInclusive))
            }
            val formattedValue = when (selectedPropertyChoice.property) {
                KeyframeProperty.OPACITY -> "${(draftKfValue * 100).toInt()}%"
                KeyframeProperty.SCALE -> String.format("%.2fx", draftKfValue)
                KeyframeProperty.ROTATION -> "${draftKfValue.toInt()}°"
                else -> String.format("%.2f", draftKfValue)
            }
            StudioSlider(
                label = "${selectedPropertyChoice.label} Value",
                valueText = formattedValue,
                value = draftKfValue,
                valueRange = valueRange,
                onValueChange = { draftKfValue = it },
                testTag = "motion_kf_value_slider"
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioBorderlessButton(
                    text = stringResource(R.string.studio_add_keyframe),
                    leadingIcon = Icons.Default.Add,
                    selected = true,
                    onClick = {
                        onAddKeyframeAtPlayhead(
                            selectedPropertyChoice.property,
                            draftKfValue,
                            selectedCurve.easing
                        )
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "motion_add_keyframe_button"
                )
                StudioBorderlessButton(
                    text = "- Keyframe",
                    leadingIcon = Icons.Default.DeleteSweep,
                    enabled = hasKeyframeNearPlayhead,
                    tint = if (hasKeyframeNearPlayhead) KimoPalette.ErrorCoral else null,
                    onClick = onRemoveKeyframesNearPlayhead,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "motion_remove_keyframe_button"
                )
            }

            // 3. Motion Smoothness Selector
            Text(
                text = "Motion Smoothness",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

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

            MotionCurveGraphCard(
                curve = selectedCurve,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (showEffectsSection) {
            // 4. GL Looks & Shaders + Live Intensity Sliders
        Spacer(modifier = Modifier.height(2.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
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
        color = KimoPalette.StudioVoid,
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
                        imageVector = Icons.Default.Animation,
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = curve.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = KimoPalette.TextPrimary,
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
                    color = KimoPalette.TextSecondary,
                    radius = 3.5.dp.toPx(),
                    center = Offset(mapX(0f), mapY(0f))
                )
                drawCircle(
                    color = KimoPalette.TextSecondary,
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
        color = KimoPalette.StudioVoid,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) KimoPalette.IceCyan else MaterialTheme.colorScheme.outline.copy(alpha = 0.32f)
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
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF1A2438), Color(0xFF283A5A))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (previewModel != null) {
                    AsyncImage(
                        model = previewModel,
                        contentDescription = preset.label,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = animScale
                                scaleY = animScale
                                translationX = animTxPx
                                translationY = animTyPx
                                rotationZ = animRot
                                alpha = animAlpha
                            }
                    )
                } else {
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
                            .background(KimoPalette.IceCyan.copy(alpha = 0.65f))
                    )
                }

                if (selected) {
                    Surface(
                        shape = CircleShape,
                        color = KimoPalette.IceCyan,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(16.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = KimoPalette.StudioVoid,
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
                    color = if (selected) KimoPalette.IceCyan else KimoPalette.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = preset.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = KimoPalette.TextSecondary.copy(alpha = 0.78f),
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
    val colorMatrix = remember(preset) {
        when (preset) {
            VisualEffectPresetId.MONO_NOIR -> ColorMatrix().apply { setToSaturation(0f) }
            VisualEffectPresetId.VIVID_POP -> ColorMatrix().apply { setToSaturation(1.55f) }
            VisualEffectPresetId.CINEMA_CONTRAST -> ColorMatrix(
                floatArrayOf(
                    1.22f, 0f, 0f, 0f, -20f,
                    0f, 1.18f, 0f, 0f, -18f,
                    0f, 0f, 1.25f, 0f, -15f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            VisualEffectPresetId.WARM_BLOOM -> ColorMatrix(
                floatArrayOf(
                    1.15f, 0f, 0f, 0f, 14f,
                    0f, 1.04f, 0f, 0f, 4f,
                    0f, 0f, 0.88f, 0f, -10f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            VisualEffectPresetId.COOL_STUDIO -> ColorMatrix(
                floatArrayOf(
                    0.88f, 0f, 0f, 0f, -8f,
                    0f, 1.02f, 0f, 0f, 4f,
                    0f, 0f, 1.18f, 0f, 16f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            VisualEffectPresetId.SOFT_BLUR -> ColorMatrix().apply { setToSaturation(0.95f) }
        }
    }
    val tintScrim = when (preset) {
        VisualEffectPresetId.WARM_BLOOM -> Color(0xFFFFA726).copy(alpha = 0.16f)
        VisualEffectPresetId.COOL_STUDIO -> Color(0xFF42A5F5).copy(alpha = 0.18f)
        VisualEffectPresetId.CINEMA_CONTRAST -> Color(0xFF1A237E).copy(alpha = 0.14f)
        VisualEffectPresetId.VIVID_POP -> Color(0xFFE040FB).copy(alpha = 0.10f)
        VisualEffectPresetId.SOFT_BLUR -> Color.White.copy(alpha = 0.08f)
        VisualEffectPresetId.MONO_NOIR -> Color.Black.copy(alpha = 0.12f)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = KimoPalette.StudioVoid,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) KimoPalette.IceCyan else MaterialTheme.colorScheme.outline.copy(alpha = 0.32f)
        ),
        modifier = Modifier
            .width(92.dp)
            .clickable(onClick = onClick)
            .testTag("effect_chip_${preset.effectType}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF23324D), Color(0xFF3A4E74))
                        )
                    )
            ) {
                val blurMod = if (preset == VisualEffectPresetId.SOFT_BLUR) Modifier.blur(2.dp) else Modifier
                if (previewModel != null) {
                    AsyncImage(
                        model = previewModel,
                        contentDescription = preset.label,
                        contentScale = ContentScale.Crop,
                        colorFilter = ColorFilter.colorMatrix(colorMatrix),
                        modifier = Modifier
                            .fillMaxSize()
                            .then(blurMod)
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(tintScrim)
                )
                if (selected) {
                    Surface(
                        shape = CircleShape,
                        color = KimoPalette.IceCyan,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(16.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = KimoPalette.StudioVoid,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }
                }
            }
            Text(
                text = preset.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) KimoPalette.IceCyan else KimoPalette.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
            )
        }
    }
}
