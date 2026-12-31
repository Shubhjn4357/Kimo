package com.kimo.features.studio

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.kimo.core.model.ClipTransitionSpec
import com.kimo.core.motion.TimelineTransitionPreviewTile
import com.kimo.core.motion.TimelineTransitionType
import com.kimo.core.motion.TransitionCategory
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.EditsSliderRow
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.tokens.KimoSpacing
import java.util.Locale

/**
 * Dedicated Edits-style Transitions Picker Drawer with 24 categorized GPU transitions,
 * animated live preview tiles, duration slider, and 1-tap Apply to All cuts.
 */
@Composable
fun StudioTransitionsDrawer(
    currentTransition: ClipTransitionSpec,
    targetClipLabel: String?,
    liveBitmap: ImageBitmap?,
    previewModel: Any?,
    hapticsEnabled: Boolean,
    onSelectTransition: (typeId: String, durationMs: Long) -> Unit,
    onApplyToAllCuts: (typeId: String, durationMs: Long) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedCategory by rememberSaveable { mutableStateOf(TransitionCategory.ALL) }
    var selectedTypeId by remember(currentTransition.type) { mutableStateOf(currentTransition.type) }
    var durationMs by remember(currentTransition.durationMs) {
        mutableLongStateOf(currentTransition.durationMs.coerceIn(200L, 2000L))
    }

    val transitions = remember(selectedCategory) {
        TimelineTransitionType.byCategory(selectedCategory)
    }

    val infiniteTransition = rememberInfiniteTransition(label = "transition_preview_loop")
    val previewPhaseState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1750, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "transition_phase"
    )
    val phaseProvider = remember(previewPhaseState) { { previewPhaseState.value } }

    val categoryTabs = remember {
        listOf(
            EditsIconTabItem(TransitionCategory.ALL, "All", "transition_cat_0", icon = AppIcons.Grid),
            EditsIconTabItem(TransitionCategory.BASIC, "Basic", "transition_cat_1", icon = EditorIcons.Layers),
            EditsIconTabItem(TransitionCategory.MOVEMENT, "Movement", "transition_cat_2", icon = AppIcons.Swap),
            EditsIconTabItem(TransitionCategory.ZOOM, "Zoom", "transition_cat_3", icon = EditorIcons.Fullscreen),
            EditsIconTabItem(TransitionCategory.LIGHT, "Light", "transition_cat_4", icon = AppIcons.Sparkle),
            EditsIconTabItem(TransitionCategory.GLITCH, "Glitch", "transition_cat_5", icon = EditorIcons.Effects),
            EditsIconTabItem(TransitionCategory.SPIN, "Spin", "transition_cat_6", icon = AppIcons.Refresh)
        )
    }

    KimoToolDrawer(
        title = "Transitions",
        subtitle = targetClipLabel?.let { "${selectedCategory.label} · Cut into $it" } ?: "${selectedCategory.label} · ${transitions.size}",
        tabs = categoryTabs,
        selectedTab = selectedCategory,
        onSelectTab = { selectedCategory = it },
        onDismiss = onDismiss,
        hapticsEnabled = hapticsEnabled,
        confirmIcon = AppIcons.Check,
        confirmContentDescription = "Apply transition",
        confirmTestTag = "transitions_drawer_done",
        drawerTestTag = "studio_transitions_drawer",
        bottomPadding = KimoSpacing.md,
        headerTrailingContent = {
            StudioBorderlessButton(
                text = "Apply to all",
                onClick = {
                    onApplyToAllCuts(selectedTypeId, durationMs)
                    onDismiss()
                },
                hapticsEnabled = hapticsEnabled,
                testTag = "transitions_apply_all"
            )
        }
    ) { _ ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .heightIn(min = 180.dp)
                .testTag("transitions_grid")
        ) {
            items(transitions, key = { it.id }) { transition ->
                TimelineTransitionPreviewTile(
                    transition = transition,
                    liveBitmap = liveBitmap,
                    previewModel = previewModel,
                    phase = 0f,
                    phaseProvider = phaseProvider,
                    selected = selectedTypeId == transition.id,
                    onClick = {
                        selectedTypeId = transition.id
                        onSelectTransition(transition.id, durationMs)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            EditsSliderRow(
                label = "Duration",
                valueText = String.format(Locale.US, "%.1fs", durationMs / 1000f),
                value = durationMs.toFloat(),
                onValueChange = { next ->
                    val clamped = next.toLong().coerceIn(200L, 2000L)
                    durationMs = clamped
                    onSelectTransition(selectedTypeId, clamped)
                },
                valueRange = 200f..2000f,
                onReset = {
                    durationMs = 500L
                    onSelectTransition(selectedTypeId, 500L)
                },
                hapticsEnabled = hapticsEnabled,
                testTag = "transitions_duration_slider"
            )
        }
    }
}
