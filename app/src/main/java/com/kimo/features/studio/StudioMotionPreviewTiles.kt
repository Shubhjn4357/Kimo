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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.kimo.design.components.LocalStudioBorderless
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kimo.R
import com.kimo.core.model.ClipTransitionSpec
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.EasingSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.KeyframeButtonState
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.motion.MotionCurveEvaluator
import com.kimo.core.motion.MotionPresetEngine
import com.kimo.core.motion.MotionPresetId
import com.kimo.core.motion.MotionRecipeCatalog
import com.kimo.core.motion.MotionRecipeCategory
import com.kimo.core.motion.MotionRecipeEngine
import com.kimo.core.motion.MotionRecipeSpec
import com.kimo.core.motion.TimelineTransitionPreviewTile
import com.kimo.core.motion.TimelineTransitionType
import com.kimo.core.motion.VisualEffectPresetId
import com.kimo.core.timeline.TimelineEngine
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.components.EditsCustomActionPill
import com.kimo.design.components.EditsCustomChip
import com.kimo.design.components.EditsCustomSectionContainer
import com.kimo.design.components.EditsCustomSegmentedBar
import com.kimo.design.components.EditsCustomSlider
import com.kimo.design.components.EditsUnderlineTabRow
import com.kimo.design.components.KimoGpuFilteredPreviewFrame
import com.kimo.design.components.KimoLiveFilterTile
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.kimoPressScale
import com.kimo.design.components.resolveOnboardingPreviewDrawable
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
import com.kimo.features.studio.motion.KimoBezierCurveEditor
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin


@Composable
internal fun LiveMotionRecipeGridCard(
    recipe: MotionRecipeSpec,
    previewModel: Any?,
    phaseProvider: () -> Float,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = if (selected) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else if (!LocalStudioBorderless.current) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
        } else {
            null
        },
        modifier = modifier
            .fillMaxWidth()
            .kimoPressScale(interactionSource = interactionSource, pressedScale = 0.95f)
            .testTag("motion_recipe_${recipe.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                    .background(KimoDesign.colors.mediaStageBackground)
            ) {
                KimoGpuFilteredPreviewFrame(
                    gradeSpec = ColorGradeSpec(enabled = false),
                    contentDescription = recipe.name,
                    previewModel = previewModel,
                    fallbackDrawableRes = resolveOnboardingPreviewDrawable(recipe.index),
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val state = MotionRecipeEngine.evaluateRecipeFrame(
                                recipeId = recipe.id,
                                progress = phaseProvider(),
                                intensity = recipe.defaultIntensity,
                                speed = recipe.defaultSpeed
                            )
                            scaleX = state.scaleX
                            scaleY = state.scaleY
                            translationX = state.translateXFraction * size.width
                            translationY = state.translateYFraction * size.height
                            rotationZ = state.rotationDegrees
                            alpha = state.alpha
                        }
                )

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val state = MotionRecipeEngine.evaluateRecipeFrame(
                        recipeId = recipe.id,
                        progress = phaseProvider(),
                        intensity = recipe.defaultIntensity,
                        speed = recipe.defaultSpeed
                    )
                    with(MotionRecipeEngine) {
                        drawMotionRecipeOverlay(
                            state = state,
                            intensity = recipe.defaultIntensity,
                            label = recipe.name
                        )
                    }
                }

                // Category badge cleanly anchored at TopStart (never overlaps centered artwork)
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.56f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = "#${recipe.index} ${recipe.badge}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                if (selected) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(18.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = AppIcons.Check,
                                contentDescription = "Selected recipe",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Text(
                    text = recipe.name,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = recipe.subtitle,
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
internal fun LiveMotionPresetPreviewTile(
    preset: MotionPresetId,
    previewModel: Any?,
    phaseProvider: () -> Float,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = if (selected) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else if (!LocalStudioBorderless.current) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.32f))
        } else {
            null
        },
        modifier = modifier
            .kimoPressScale(interactionSource = interactionSource, pressedScale = 0.95f)
            .testTag("motion_preset_${preset.label}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                    .background(KimoDesign.colors.mediaStageBackground),
                contentAlignment = Alignment.Center
            ) {
                KimoGpuFilteredPreviewFrame(
                    gradeSpec = ColorGradeSpec(enabled = false),
                    contentDescription = preset.label,
                    previewModel = previewModel,
                    fallbackDrawableRes = resolveOnboardingPreviewDrawable(preset.ordinal),
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val phase = phaseProvider()
                            val wave = sin(phase * 2.0 * PI).toFloat()
                            val smoothT = (1f - cos(phase * PI).toFloat()) * 0.5f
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
                            scaleX = animScale
                            scaleY = animScale
                            translationX = when (preset) {
                                MotionPresetId.KEN_BURNS -> -8f + 16f * smoothT
                                MotionPresetId.PAN_LEFT -> 12f - 24f * smoothT
                                else -> 0f
                            }
                            translationY = when (preset) {
                                MotionPresetId.KEN_BURNS -> 4f - 8f * smoothT
                                MotionPresetId.TILT_FLOAT -> 5f * wave
                                else -> 0f
                            }
                            rotationZ = if (preset == MotionPresetId.TILT_FLOAT) 4.5f * wave else 0f
                            alpha = if (preset == MotionPresetId.SPRING_POP && phase < 0.25f) {
                                (phase / 0.25f).coerceIn(0.2f, 1f)
                            } else 1f
                        }
                )

                if (selected) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(18.dp)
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
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Text(
                    text = preset.label,
                    style = MaterialTheme.typography.labelMedium,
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
internal fun LiveVisualEffectPreviewTile(
    preset: VisualEffectPresetId,
    previewModel: Any?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val gradeSpec = remember(preset) {
        when (preset) {
            VisualEffectPresetId.MONO_NOIR -> ColorGradeSpec(enabled = true, saturation = -1f, contrast = 0.16f)
            VisualEffectPresetId.VIVID_POP -> ColorGradeSpec(enabled = true, saturation = 0.55f, contrast = 0.12f)
            VisualEffectPresetId.CINEMA_CONTRAST -> ColorGradeSpec(enabled = true, contrast = 0.24f, vignette = 0.25f)
            VisualEffectPresetId.WARM_BLOOM -> ColorGradeSpec(enabled = true, temperature = 0.28f, brightness = 0.05f, fade = 0.12f)
            VisualEffectPresetId.COOL_STUDIO -> ColorGradeSpec(enabled = true, temperature = -0.28f, contrast = 0.08f)
            VisualEffectPresetId.SOFT_BLUR -> ColorGradeSpec(enabled = true, contrast = -0.08f, fade = 0.22f)
            VisualEffectPresetId.FILM_HALATION -> ColorGradeSpec(enabled = true, temperature = 0.24f, brightness = 0.06f, fade = 0.16f)
            VisualEffectPresetId.FILM_GRAIN_35MM -> ColorGradeSpec(enabled = true, contrast = 0.12f, fade = 0.20f, saturation = -0.12f)
            VisualEffectPresetId.CINEMA_VIGNETTE -> ColorGradeSpec(enabled = true, contrast = 0.14f, vignette = 0.58f)
            VisualEffectPresetId.SPLIT_TONE -> ColorGradeSpec(
                enabled = true,
                shadowsWheel = com.kimo.core.model.ColorWheelOffset(195f, 0.35f),
                highlightsWheel = com.kimo.core.model.ColorWheelOffset(34f, 0.30f)
            )
            VisualEffectPresetId.CINE_MIST -> ColorGradeSpec(enabled = true, contrast = -0.10f, brightness = 0.07f, fade = 0.24f, temperature = 0.08f)
            VisualEffectPresetId.SKIN_RETOUCH -> ColorGradeSpec(enabled = true, brightness = 0.05f, temperature = 0.06f, contrast = -0.06f)
        }
    }
    KimoLiveFilterTile(
        label = preset.label,
        gradeSpec = gradeSpec,
        selected = selected,
        previewModel = previewModel,
        tileWidth = Dp.Unspecified,
        previewHeight = 88.dp,
        blurRadius = when (preset) {
            VisualEffectPresetId.SOFT_BLUR -> 1.5.dp
            VisualEffectPresetId.CINE_MIST -> 0.8.dp
            VisualEffectPresetId.SKIN_RETOUCH -> 0.5.dp
            else -> 0.dp
        },
        fallbackDrawableRes = resolveOnboardingPreviewDrawable(preset.ordinal),
        onClick = onClick,
        modifier = modifier,
        testTag = "effect_chip_${preset.effectType}"
    )
}
