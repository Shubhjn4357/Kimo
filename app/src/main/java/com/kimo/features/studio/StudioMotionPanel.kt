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
import com.kimo.design.components.EditsUnderlineTabRow
import com.kimo.design.components.KimoGpuFilteredPreviewFrame
import com.kimo.design.components.KimoLiveFilterTile
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioSlider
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

private enum class MotionStudioSection(val label: String) {
    PRESETS("Presets"),
    PRO("Motion Pro")
}

private enum class MotionBrowserCategory(val label: String) {
    ALL("All"),
    PRESETS("Presets"),
    KINETIC_TEXT("Kinetic Text"),
    CAMERA_25D("2.5D Camera"),
    UI_MOCKUPS("UI Mockups"),
    DATA_AUDIO("Data & Audio"),
    TRANSITIONS("Transitions")
}

private enum class MotionBrowserFilter(val label: String) {
    ALL("All Items"),
    APPLIED_ONLY("Applied Only"),
    HIGH_INTENSITY("High Intensity"),
    SUBTLE_CLEAN("Subtle & Clean")
}

private enum class LooksFilterMode(val label: String) {
    ALL("All Looks"),
    APPLIED_ONLY("Applied Only"),
    COLOR_TONE("Warm & Cool"),
    MONO_AND_BLUR("Noir & Soft Blur")
}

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
    onApplyMotionRecipe: (String?) -> Unit = {},
    onUpdateMotionRecipeParams: (Float, Float) -> Unit = { _, _ -> },
    onPreviewMotionClip: ((Long) -> Unit)? = null,
    onSeekToUs: ((Long) -> Unit)? = null,
    onToggleKeyframeAtPlayhead: (() -> Unit)? = null,
    onCopyKeyframesAtPlayhead: (() -> Unit)? = null,
    onPasteKeyframesAtPlayhead: (() -> Unit)? = null,
    onDeleteKeyframeById: ((String) -> Unit)? = null,
    onResetKeyframeProperty: ((KeyframeProperty) -> Unit)? = null,
    onUpdateClipTransitions: ((ClipTransitionSpec, ClipTransitionSpec) -> Unit)? = null,
    onPreviewMotionRecipeParams: ((Float, Float) -> Unit)? = null,
    onPreviewClipTransitions: ((ClipTransitionSpec, ClipTransitionSpec) -> Unit)? = null,
    onPreviewEffectIntensity: ((String, Float) -> Unit)? = null,
    copiedKeyframesCount: Int = 0,
    animateLiveTiles: Boolean = true,
    trackingContent: (@Composable () -> Unit)? = null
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

    val view = LocalView.current
    val detectedPreset = remember(selectedClip.id, selectedClip.keyframes) {
        MotionPresetEngine.detectAppliedPreset(selectedClip.keyframes)
    }
    var selectedPreset by remember(selectedClip.id, detectedPreset) { mutableStateOf(detectedPreset) }
    var selectedPropertyChoice by remember(selectedClip.id) { mutableStateOf(KEYFRAME_PROPERTY_CHOICES.first()) }
    val initialCurve = remember(selectedClip.id, selectedClip.keyframes) {
        val clipEasing = selectedClip.keyframes.firstOrNull()?.easing
        MotionCurveEvaluator.namedCurves.firstOrNull { it.easing == clipEasing }
            ?: MotionCurveEvaluator.namedCurves[1]
    }
    var selectedCurve by remember(selectedClip.id, initialCurve.id) { mutableStateOf(initialCurve) }
    var activeEasingSpec by remember(selectedClip.id, initialCurve.id) {
        mutableStateOf(selectedClip.keyframes.firstOrNull()?.easing ?: initialCurve.easing)
    }
    var activeEasingLabel by remember(selectedClip.id, initialCurve.id) {
        mutableStateOf(initialCurve.label)
    }

    val localTimeUs = (playheadUs - selectedClip.timelineStartUs).coerceAtLeast(0L)
    val evaluatedTransform = remember(selectedClip, localTimeUs) {
        MotionCurveEvaluator.evaluateTransformAt(selectedClip, localTimeUs)
    }
    val hasKeyframeNearPlayhead = remember(selectedClip.keyframes, localTimeUs) {
        selectedClip.keyframes.any { abs(it.timeOffsetUs - localTimeUs) <= 180_000L }
    }

    val phaseProvider: () -> Float = if (showMotionSection && animateLiveTiles) {
        val motionPreviewTransition = rememberInfiniteTransition(label = "motion_tiles_loop")
        val motionPhaseState = motionPreviewTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "motion_tile_phase"
        )
        remember(motionPhaseState) { { (motionPhaseState.value * 48f).roundToInt() / 48f } }
    } else {
        remember { { 0.36f } }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
    ) {
        if (showMotionSection) {
            var activeMotionTab by rememberSaveable(selectedClip.id) { mutableStateOf(MotionStudioSection.PRESETS) }
            var activeCategory by rememberSaveable { mutableStateOf(MotionBrowserCategory.ALL) }
            var activeFilter by rememberSaveable { mutableStateOf(MotionBrowserFilter.ALL) }
            var showFilterMenu by remember { mutableStateOf(false) }

            val activeRecipeSpec = remember(selectedClip.motionRecipeId) {
                MotionRecipeCatalog.findById(selectedClip.motionRecipeId)
            }

            EditsUnderlineTabRow(
                items = MotionStudioSection.entries,
                selectedItem = activeMotionTab,
                labelProvider = { it.label },
                onSelect = { activeMotionTab = it },
                darkChrome = false,
                hapticsEnabled = hapticsEnabled,
                testTagPrefix = "motion_tab"
            )

            when (activeMotionTab) {
                MotionStudioSection.PRESETS -> {
                    // Clean Header + Compact Filter Pill
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Animation & Presets",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = activeRecipeSpec?.name
                                    ?: if (selectedPreset != MotionPresetId.NONE) {
                                        selectedPreset.label
                                    } else if (selectedClip.keyframes.isEmpty()) {
                                        "Tap any style to animate"
                                    } else {
                                        "${selectedClip.keyframes.size} keyframe(s)"
                                    },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Box {
                            val hasFilter = activeFilter != MotionBrowserFilter.ALL
                            Surface(
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    showFilterMenu = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (hasFilter) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(
                                    1.dp,
                                    if (hasFilter) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                                ),
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 40.dp)
                                    .testTag("motion_filter_menu_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Filter,
                                        contentDescription = "Filter motion effects",
                                        tint = if (hasFilter) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (hasFilter) activeFilter.label else "Filter",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (hasFilter) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = showFilterMenu,
                                onDismissRequest = { showFilterMenu = false }
                            ) {
                                MotionBrowserFilter.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option.label) },
                                        trailingIcon = if (activeFilter == option) {
                                            {
                                                Icon(
                                                    imageVector = AppIcons.Check,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        } else null,
                                        onClick = {
                                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                                            activeFilter = option
                                            showFilterMenu = false
                                        },
                                        modifier = Modifier.testTag("motion_filter_option_${option.name.lowercase()}")
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Reset Filters") },
                                    onClick = {
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        activeFilter = MotionBrowserFilter.ALL
                                        activeCategory = MotionBrowserCategory.ALL
                                        showFilterMenu = false
                                    },
                                    modifier = Modifier.testTag("motion_filter_option_reset")
                                )
                            }
                        }
                    }

                    val visibleCategories = remember(onUpdateClipTransitions) {
                        if (onUpdateClipTransitions != null) {
                            MotionBrowserCategory.entries
                        } else {
                            MotionBrowserCategory.entries.filter { it != MotionBrowserCategory.TRANSITIONS }
                        }
                    }
                    EditsUnderlineTabRow(
                        items = visibleCategories,
                        selectedItem = activeCategory,
                        labelProvider = { it.label },
                        onSelect = { activeCategory = it },
                        darkChrome = false,
                        hapticsEnabled = hapticsEnabled,
                        testTagPrefix = "motion_cat"
                    )

                    // Active recipe quick customization sliders upfront
                    if (activeRecipeSpec != null) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${activeRecipeSpec.name} • ${activeRecipeSpec.category.label}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    StudioBorderlessButton(
                                        text = "Clear",
                                        onClick = { onApplyMotionRecipe(null) },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "motion_recipe_clear_button"
                                    )
                                }
                                var draftRecipeIntensity by remember(selectedClip.id, selectedClip.motionRecipeIntensity) {
                                    mutableFloatStateOf(selectedClip.motionRecipeIntensity.coerceIn(0.15f, 1.5f))
                                }
                                var draftRecipeSpeed by remember(selectedClip.id, selectedClip.motionRecipeSpeed) {
                                    mutableFloatStateOf(selectedClip.motionRecipeSpeed.coerceIn(0.35f, 2.5f))
                                }
                                StudioSlider(
                                    label = "Intensity",
                                    valueText = "${(draftRecipeIntensity * 100).toInt()}%",
                                    value = draftRecipeIntensity,
                                    valueRange = 0.15f..1.5f,
                                    compact = true,
                                    onValueChange = { nextIntensity ->
                                        draftRecipeIntensity = nextIntensity
                                        (onPreviewMotionRecipeParams ?: onUpdateMotionRecipeParams)(nextIntensity, draftRecipeSpeed)
                                    },
                                    onValueChangeFinished = {
                                        if (onPreviewMotionRecipeParams != null) {
                                            onUpdateMotionRecipeParams(draftRecipeIntensity, draftRecipeSpeed)
                                        }
                                    },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "motion_recipe_intensity_slider"
                                )
                                StudioSlider(
                                    label = "Speed",
                                    valueText = String.format(Locale.US, "%.2fx", draftRecipeSpeed),
                                    value = draftRecipeSpeed,
                                    valueRange = 0.35f..2.5f,
                                    compact = true,
                                    onValueChange = { nextSpeed ->
                                        draftRecipeSpeed = nextSpeed
                                        (onPreviewMotionRecipeParams ?: onUpdateMotionRecipeParams)(draftRecipeIntensity, nextSpeed)
                                    },
                                    onValueChangeFinished = {
                                        if (onPreviewMotionRecipeParams != null) {
                                            onUpdateMotionRecipeParams(draftRecipeIntensity, draftRecipeSpeed)
                                        }
                                    },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "motion_recipe_speed_slider"
                                )
                            }
                        }
                    }

                    // Section A: One-tap Motion Presets (horizontal LazyRow carousel)
                    val showPresetsGrid = activeCategory == MotionBrowserCategory.ALL || activeCategory == MotionBrowserCategory.PRESETS
                    if (showPresetsGrid) {
                        val filteredPresets = remember(activeFilter, selectedPreset) {
                            MotionPresetId.entries.filter { preset ->
                                when (activeFilter) {
                                    MotionBrowserFilter.ALL -> true
                                    MotionBrowserFilter.APPLIED_ONLY -> preset == selectedPreset
                                    MotionBrowserFilter.HIGH_INTENSITY -> preset == MotionPresetId.ZOOM_IN_FOCUS || preset == MotionPresetId.SPRING_POP || preset == MotionPresetId.PULSE_SPOTLIGHT
                                    MotionBrowserFilter.SUBTLE_CLEAN -> preset == MotionPresetId.NONE || preset == MotionPresetId.KEN_BURNS || preset == MotionPresetId.TILT_FLOAT || preset == MotionPresetId.ZOOM_OUT_REVEAL
                                }
                            }
                        }
                        if (activeCategory == MotionBrowserCategory.ALL && filteredPresets.isNotEmpty()) {
                            Text(
                                text = "Quick Presets",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (filteredPresets.isNotEmpty()) {
                            LazyRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("motion_quick_presets_strip"),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(horizontal = 2.dp)
                            ) {
                                items(filteredPresets, key = { it.name }) { preset ->
                                    LiveMotionPresetPreviewTile(
                                        preset = preset,
                                        previewModel = previewModel,
                                        phaseProvider = phaseProvider,
                                        selected = selectedPreset == preset,
                                        onClick = {
                                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                                            selectedPreset = preset
                                            onApplyMotionPreset(preset)
                                            if (preset != MotionPresetId.NONE) {
                                                onPreviewMotionClip?.invoke(selectedClip.timelineStartUs)
                                            }
                                        },
                                        modifier = Modifier.width(104.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Section B: 60 Named Motion Recipes (compact bounded 2-col grid)
                    val recipeCategoryFilter: MotionRecipeCategory? = when (activeCategory) {
                        MotionBrowserCategory.KINETIC_TEXT -> MotionRecipeCategory.KINETIC_TEXT
                        MotionBrowserCategory.CAMERA_25D -> MotionRecipeCategory.CAMERA_25D
                        MotionBrowserCategory.UI_MOCKUPS -> MotionRecipeCategory.UI_MOCKUPS
                        MotionBrowserCategory.DATA_AUDIO -> MotionRecipeCategory.DATA_MATH_AUDIO
                        MotionBrowserCategory.ALL -> null
                        MotionBrowserCategory.PRESETS, MotionBrowserCategory.TRANSITIONS -> null
                    }
                    val showRecipesGrid = activeCategory != MotionBrowserCategory.PRESETS && activeCategory != MotionBrowserCategory.TRANSITIONS
                    if (showRecipesGrid) {
                        val filteredRecipes = remember(recipeCategoryFilter, activeFilter, selectedClip.motionRecipeId) {
                            MotionRecipeCatalog.allRecipes.filter { recipe ->
                                val catMatch = recipeCategoryFilter == null || recipe.category == recipeCategoryFilter
                                val filterMatch = when (activeFilter) {
                                    MotionBrowserFilter.ALL -> true
                                    MotionBrowserFilter.APPLIED_ONLY -> recipe.id == selectedClip.motionRecipeId
                                    MotionBrowserFilter.HIGH_INTENSITY -> recipe.defaultIntensity >= 0.86f
                                    MotionBrowserFilter.SUBTLE_CLEAN -> recipe.defaultIntensity < 0.86f
                                }
                                catMatch && filterMatch
                            }
                        }

                        if (activeCategory == MotionBrowserCategory.ALL) {
                            Text(
                                text = "Motion Recipes (${filteredRecipes.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (filteredRecipes.isEmpty()) {
                            Text(
                                text = "No recipes match the current filter.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        } else {
                            val recipeGridState = rememberLazyGridState()
                            val gridPhaseProvider = remember(phaseProvider, recipeGridState) {
                                { if (recipeGridState.isScrollInProgress) 0.36f else phaseProvider() }
                            }
                            LazyVerticalGrid(
                                state = recipeGridState,
                                columns = GridCells.Fixed(2),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 190.dp, max = 320.dp)
                                    .testTag("motion_recipes_grid"),
                                contentPadding = PaddingValues(vertical = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(filteredRecipes, key = { it.id }) { recipe ->
                                    val isSelected = selectedClip.motionRecipeId == recipe.id
                                    LiveMotionRecipeGridCard(
                                        recipe = recipe,
                                        previewModel = previewModel,
                                        phaseProvider = gridPhaseProvider,
                                        selected = isSelected,
                                        onClick = {
                                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                                            val nextId = if (isSelected) null else recipe.id
                                            onApplyMotionRecipe(nextId)
                                            if (nextId != null) {
                                                onPreviewMotionClip?.invoke(selectedClip.timelineStartUs)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Section C: Multi-Track Clip Transitions (horizontal strip + Duration slider)
                    val showTransitionsGrid = onUpdateClipTransitions != null &&
                        (activeCategory == MotionBrowserCategory.ALL || activeCategory == MotionBrowserCategory.TRANSITIONS)
                    if (showTransitionsGrid) {
                        var editingOutTransition by remember(selectedClip.id) { mutableStateOf(false) }
                        val activeSpec = if (editingOutTransition) selectedClip.outTransition else selectedClip.inTransition
                        val activeType = TimelineTransitionType.fromId(activeSpec.type)
                        val previewBmp = previewModel as? ImageBitmap
                        val previewAsync = previewModel.takeUnless { it is ImageBitmap }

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
                                StudioBorderlessButton(
                                    text = "In",
                                    selected = !editingOutTransition,
                                    onClick = { editingOutTransition = false },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "transition_mode_in"
                                )
                                StudioBorderlessButton(
                                    text = "Out",
                                    selected = editingOutTransition,
                                    onClick = { editingOutTransition = true },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "transition_mode_out"
                                )
                            }
                        }

                        val filteredTransitions = remember(activeFilter, activeType) {
                            TimelineTransitionType.entries.filter { tr ->
                                when (activeFilter) {
                                    MotionBrowserFilter.ALL -> true
                                    MotionBrowserFilter.APPLIED_ONLY -> tr == activeType
                                    MotionBrowserFilter.HIGH_INTENSITY -> tr != TimelineTransitionType.NONE
                                    MotionBrowserFilter.SUBTLE_CLEAN -> tr == TimelineTransitionType.NONE || tr == TimelineTransitionType.CROSS_DISSOLVE || tr == TimelineTransitionType.DIP_TO_BLACK
                                }
                            }
                        }
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("motion_transitions_strip"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp)
                        ) {
                            items(filteredTransitions, key = { it.id }) { trType ->
                                TimelineTransitionPreviewTile(
                                    transition = trType,
                                    liveBitmap = previewBmp,
                                    previewModel = previewAsync,
                                    phase = 0f,
                                    phaseProvider = phaseProvider,
                                    selected = activeType == trType,
                                    fallbackDrawableRes = resolveOnboardingPreviewDrawable(trType.ordinal),
                                    tileWidth = 96.dp,
                                    onClick = {
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        val nextSpec = activeSpec.copy(type = trType.id)
                                        if (editingOutTransition) {
                                            onUpdateClipTransitions(selectedClip.inTransition, nextSpec)
                                        } else {
                                            onUpdateClipTransitions(nextSpec, selectedClip.outTransition)
                                        }
                                        if (trType != TimelineTransitionType.NONE) {
                                            onPreviewMotionClip?.invoke(selectedClip.timelineStartUs)
                                        }
                                    }
                                )
                            }
                        }

                        if (activeType != TimelineTransitionType.NONE) {
                            var draftTransitionMs by remember(selectedClip.id, editingOutTransition, activeSpec.durationMs) {
                                mutableLongStateOf(activeSpec.durationMs.coerceIn(150L, 1500L))
                            }
                            StudioSlider(
                                label = "Duration",
                                valueText = "$draftTransitionMs ms",
                                value = draftTransitionMs.toFloat().coerceIn(150f, 1500f),
                                onValueChange = { ms ->
                                    val clampedMs = ms.toLong().coerceIn(150L, 1500L)
                                    draftTransitionMs = clampedMs
                                    val nextSpec = activeSpec.copy(durationMs = clampedMs)
                                    val dispatch = onPreviewClipTransitions ?: onUpdateClipTransitions
                                    if (editingOutTransition) {
                                        dispatch(selectedClip.inTransition, nextSpec)
                                    } else {
                                        dispatch(nextSpec, selectedClip.outTransition)
                                    }
                                },
                                onValueChangeFinished = {
                                    if (onPreviewClipTransitions != null) {
                                        val nextSpec = activeSpec.copy(durationMs = draftTransitionMs)
                                        if (editingOutTransition) {
                                            onUpdateClipTransitions(selectedClip.inTransition, nextSpec)
                                        } else {
                                            onUpdateClipTransitions(nextSpec, selectedClip.outTransition)
                                        }
                                    }
                                },
                                valueRange = 150f..1500f,
                                compact = true,
                                hapticsEnabled = hapticsEnabled,
                                testTag = "transition_duration_slider"
                            )
                        }
                    }
                }

                MotionStudioSection.PRO -> {
                    // Tracking + AI Analyze (injected cleanly from StudioFloatingToolPanelContent)
                    if (trackingContent != null) {
                        trackingContent()
                    }

                    // Keyframe Inspector + Interpolation Curve Editor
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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Motion Feel",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        StudioBorderlessButton(
                            text = if (showAdvancedCurve) "Hide Graph" else "Edit Curve",
                            leadingIcon = if (showAdvancedCurve) AppIcons.ExpandLess else AppIcons.ExpandMore,
                            onClick = { showAdvancedCurve = !showAdvancedCurve },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "motion_toggle_advanced_curve"
                        )
                    }

                    val friendlyPresets = remember {
                        listOf(
                            Triple("Smooth", EasingSpec(com.kimo.core.model.EasingType.EASE_IN_OUT, 0.42f, 0f, 0.58f, 1f), "motion_curve_smooth"),
                            Triple("Gentle Start", EasingSpec(com.kimo.core.model.EasingType.EASE_IN, 0.42f, 0f, 1f, 1f), "motion_curve_gentle_start"),
                            Triple("Gentle Stop", EasingSpec(com.kimo.core.model.EasingType.EASE_OUT, 0f, 0f, 0.58f, 1f), "motion_curve_gentle_stop"),
                            Triple("Punchy Whip", EasingSpec(com.kimo.core.model.EasingType.CUBIC_BEZIER, 0.85f, 0f, 0.15f, 1f), "motion_curve_whip"),
                            Triple("Bounce", EasingSpec(com.kimo.core.model.EasingType.CUBIC_BEZIER, 0.34f, 1.56f, 0.64f, 1f), "motion_curve_bounce")
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        friendlyPresets.forEach { (label, spec, tag) ->
                            val isSelected = activeEasingLabel.equals(label, ignoreCase = true)
                            com.kimo.design.components.StudioSelectableChip(
                                label = label,
                                selected = isSelected,
                                onClick = {
                                    activeEasingSpec = spec
                                    activeEasingLabel = label
                                    onSelectEasingCurve(spec, label)
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = tag
                            )
                        }
                    }

                    if (showAdvancedCurve) {
                        KimoBezierCurveEditor(
                            easing = activeEasingSpec,
                            curveLabel = activeEasingLabel,
                            hapticsEnabled = hapticsEnabled,
                            onEasingChange = { nextSpec, nextLabel ->
                                activeEasingSpec = nextSpec
                                activeEasingLabel = nextLabel
                                onSelectEasingCurve(nextSpec, nextLabel)
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        if (showEffectsSection) {
            var looksFilter by rememberSaveable { mutableStateOf(LooksFilterMode.ALL) }
            var showLooksFilterMenu by remember { mutableStateOf(false) }

            Spacer(modifier = Modifier.height(2.dp))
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

                Box {
                    val hasFilter = looksFilter != LooksFilterMode.ALL
                    Surface(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            showLooksFilterMenu = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (hasFilter) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(
                            1.dp,
                            if (hasFilter) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 40.dp)
                            .testTag("effects_filter_menu_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Filter,
                                contentDescription = "Filter looks",
                                tint = if (hasFilter) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (hasFilter) looksFilter.label else "Filter",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (hasFilter) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showLooksFilterMenu,
                        onDismissRequest = { showLooksFilterMenu = false }
                    ) {
                        LooksFilterMode.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                trailingIcon = if (looksFilter == option) {
                                    {
                                        Icon(
                                            imageVector = AppIcons.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    looksFilter = option
                                    showLooksFilterMenu = false
                                },
                                modifier = Modifier.testTag("effects_filter_option_${option.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            val filteredLooks = remember(looksFilter, selectedClip.effects) {
                VisualEffectPresetId.entries.filter { preset ->
                    val isActive = selectedClip.effects.any { it.effectType == preset.effectType && it.enabled }
                    when (looksFilter) {
                        LooksFilterMode.ALL -> true
                        LooksFilterMode.APPLIED_ONLY -> isActive
                        LooksFilterMode.COLOR_TONE -> preset == VisualEffectPresetId.VIVID_POP || preset == VisualEffectPresetId.WARM_BLOOM || preset == VisualEffectPresetId.COOL_STUDIO
                        LooksFilterMode.MONO_AND_BLUR -> preset == VisualEffectPresetId.MONO_NOIR || preset == VisualEffectPresetId.CINEMA_CONTRAST || preset == VisualEffectPresetId.SOFT_BLUR
                    }
                }
            }

            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("effects_horizontal_strip"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 2.dp)
            ) {
                items(filteredLooks, key = { it.effectType }) { preset ->
                    val isActive = selectedClip.effects.any { it.effectType == preset.effectType && it.enabled }
                    LiveVisualEffectPreviewTile(
                        preset = preset,
                        previewModel = previewModel,
                        selected = isActive,
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onToggleEffect(preset)
                        },
                        modifier = Modifier.width(88.dp)
                    )
                }
            }

            val activePresetEffects = selectedClip.effects.filter { spec ->
                spec.enabled && VisualEffectPresetId.entries.any { it.effectType == spec.effectType }
            }
            if (activePresetEffects.isNotEmpty()) {
                var selectedEffectType by remember(selectedClip.id, activePresetEffects.size) {
                    mutableStateOf(activePresetEffects.last().effectType)
                }
                val focusedEffect = activePresetEffects.firstOrNull { it.effectType == selectedEffectType }
                    ?: activePresetEffects.last()

                if (activePresetEffects.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        activePresetEffects.forEach { eff ->
                            val label = VisualEffectPresetId.entries.firstOrNull { it.effectType == eff.effectType }?.label ?: eff.effectType
                            com.kimo.design.components.StudioSelectableChip(
                                label = label,
                                selected = eff.effectType == focusedEffect.effectType,
                                onClick = { selectedEffectType = eff.effectType },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "effect_focus_chip_${eff.effectType}"
                            )
                        }
                    }
                }

                val presetName = VisualEffectPresetId.entries
                    .firstOrNull { it.effectType == focusedEffect.effectType }
                    ?.label ?: focusedEffect.effectType
                var draftEffectIntensity by remember(selectedClip.id, focusedEffect.effectType, focusedEffect.intensity) {
                    mutableFloatStateOf(focusedEffect.intensity.coerceIn(0.05f, 1f))
                }
                StudioSlider(
                    label = "$presetName Strength",
                    valueText = "${(draftEffectIntensity * 100).toInt()}%",
                    value = draftEffectIntensity,
                    valueRange = 0.05f..1f,
                    onValueChange = { nextIntensity ->
                        draftEffectIntensity = nextIntensity
                        (onPreviewEffectIntensity ?: onUpdateEffectIntensity)(focusedEffect.effectType, nextIntensity)
                    },
                    onValueChangeFinished = {
                        if (onPreviewEffectIntensity != null) {
                            onUpdateEffectIntensity(focusedEffect.effectType, draftEffectIntensity)
                        }
                    },
                    testTag = "effect_slider_${focusedEffect.effectType}"
                )
            }
        }
    }
}

@Composable
private fun LiveMotionRecipeGridCard(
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
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
        ),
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
private fun LiveMotionPresetPreviewTile(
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
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.32f)
        ),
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
private fun LiveVisualEffectPreviewTile(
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
        }
    }
    KimoLiveFilterTile(
        label = preset.label,
        gradeSpec = gradeSpec,
        selected = selected,
        previewModel = previewModel,
        tileWidth = Dp.Unspecified,
        previewHeight = 88.dp,
        blurRadius = if (preset == VisualEffectPresetId.SOFT_BLUR) 1.5.dp else 0.dp,
        fallbackDrawableRes = resolveOnboardingPreviewDrawable(preset.ordinal),
        onClick = onClick,
        modifier = modifier,
        testTag = "effect_chip_${preset.effectType}"
    )
}
