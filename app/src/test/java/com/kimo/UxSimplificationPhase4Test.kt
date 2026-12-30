package com.kimo

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.EffectSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.TrackType
import com.kimo.core.motion.VisualEffectPresetId
import com.kimo.design.tokens.KimoTheme
import com.kimo.features.studio.StudioColorGradingPanel
import com.kimo.features.studio.StudioMotionPanel
import com.kimo.features.studio.StudioMotionTrackingCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UxSimplificationPhase4Test {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun visualEffects_displaysHorizontalStripAndSingleActiveIntensitySlider() {
        var effects by mutableStateOf(emptyList<EffectSpec>())

        val baseClip = EditorClip(
            id = "clip_fx_1",
            assetId = "ast_fx",
            label = "Look Shot",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 4_000_000L
        )

        composeRule.setContent {
            KimoTheme {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    StudioMotionPanel(
                        selectedClip = baseClip.copy(effects = effects),
                        playheadUs = 500_000L,
                        hapticsEnabled = false,
                        onApplyMotionPreset = {},
                        onAddKeyframeAtPlayhead = { _, _, _ -> },
                        onRemoveKeyframesNearPlayhead = {},
                        onSelectEasingCurve = { _, _ -> },
                        onToggleEffect = { preset ->
                            val exists = effects.any { it.effectType == preset.effectType && it.enabled }
                            effects = if (exists) {
                                effects.filterNot { it.effectType == preset.effectType }
                            } else {
                                effects + EffectSpec(
                                    id = "fx_${preset.effectType}",
                                    effectType = preset.effectType,
                                    intensity = 0.7f,
                                    enabled = true
                                )
                            }
                        },
                        onUpdateEffectIntensity = { type, v ->
                            effects = effects.map { if (it.effectType == type) it.copy(intensity = v) else it }
                        },
                        showMotionSection = false,
                        showEffectsSection = true,
                        animateLiveTiles = false
                    )
                }
            }
        }

        val monoTag = "effect_chip_${VisualEffectPresetId.MONO_NOIR.effectType}"
        composeRule.onNodeWithTag("effects_horizontal_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("effects_filter_option_all").assertIsDisplayed()
        composeRule.onNodeWithTag("effects_horizontal_strip").performScrollToNode(hasTestTag(monoTag))
        composeRule.onNodeWithTag(monoTag).assertIsDisplayed().performClick()

        composeRule.onNodeWithTag("effect_slider_${VisualEffectPresetId.MONO_NOIR.effectType}")
            .performScrollTo()
            .assertIsDisplayed()
        assertTrue(effects.any { it.effectType == VisualEffectPresetId.MONO_NOIR.effectType && it.enabled })
    }

    @Test
    fun motionPanel_defaultsToPresets_andTucksTrackingAndKeyframesInsideMotionPro() {
        var appliedRecipe by mutableStateOf<String?>(null)
        val clip = EditorClip(
            id = "clip_mot_1",
            assetId = "ast_m",
            label = "Motion Clip",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 5_000_000L
        )

        composeRule.setContent {
            KimoTheme {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    Spacer(
                        modifier = Modifier
                            .height(1.dp)
                            .testTag("motion_test_top")
                    )
                    StudioMotionPanel(
                        selectedClip = clip.copy(motionRecipeId = appliedRecipe),
                        playheadUs = 1_000_000L,
                        hapticsEnabled = false,
                        onApplyMotionPreset = {},
                        onApplyMotionRecipe = { appliedRecipe = it },
                        onAddKeyframeAtPlayhead = { _, _, _ -> },
                        onRemoveKeyframesNearPlayhead = {},
                        onSelectEasingCurve = { _, _ -> },
                        onToggleEffect = {},
                        onUpdateEffectIntensity = { _, _ -> },
                        onUpdateClipTransitions = { _, _ -> },
                        showMotionSection = true,
                        showEffectsSection = false,
                        animateLiveTiles = false,
                        trackingContent = {
                            StudioMotionTrackingCard(
                                selectedClip = clip,
                                selectedTrackType = TrackType.TEXT,
                                isTrackingReticleOpen = false,
                                trackingProgress = null,
                                hapticsEnabled = false,
                                onToggleReticle = {},
                                onUpdateTrackSmoothness = {},
                                onClearTrack = {}
                            )
                        }
                    )
                }
            }
        }

        // 1. Presets tab upfront: horizontal quick presets + vertical recipes grid; Tracking & Keyframes hidden
        composeRule.onNodeWithTag("motion_quick_presets_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("motion_recipes_grid").performScrollTo().assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("studio_motion_tracking_card").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("motion_kf_mini_timeline").fetchSemanticsNodes().size)

        // 2. Transitions tab (tab index 1) shows the transitions grid
        composeRule.onNodeWithTag("motion_test_top").performScrollTo()
        composeRule.onNodeWithTag("motion_tab_1").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("motion_transitions_strip").performScrollTo().assertIsDisplayed()

        // 3. Keyframes tab (tab index 2) shows Tracking & Keyframe Inspector
        composeRule.onNodeWithTag("motion_test_top").performScrollTo()
        composeRule.onNodeWithTag("motion_tab_2").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("studio_motion_tracking_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("motion_kf_mini_timeline").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("motion_add_keyframe_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("motion_toggle_advanced_curve").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun colorPanel_showsEssentialsPresetsAndCoreSliders_andMovesProToolsToProGradeTab() {
        var grade by mutableStateOf(ColorGradeSpec())
        var compareBefore by mutableStateOf(false)

        composeRule.setContent {
            KimoTheme {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    StudioColorGradingPanel(
                        colorGrade = grade,
                        customPresets = emptyList(),
                        compareBefore = compareBefore,
                        hapticsEnabled = false,
                        onCompareBeforeChange = { compareBefore = it },
                        onBeginEdit = {},
                        onUpdateColorGrade = { grade = it },
                        onResetColorGrade = { grade = ColorGradeSpec() },
                        onSaveCustomPreset = { _, _ -> },
                        onImportCubeLut = {}
                    )
                }
            }
        }

        // 1. Essentials upfront: single Compare toggle, filter strip, Brightness/Contrast/Saturation sliders
        composeRule.onNodeWithTag("color_before_after_button").assertIsDisplayed().performClick()
        assertTrue(compareBefore)
        composeRule.onNodeWithTag("editor_preset_none").assertIsDisplayed()
        composeRule.onNodeWithTag("color_brightness_slider").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("color_contrast_slider").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("color_saturation_slider").performScrollTo().assertIsDisplayed()

        // Pro tools hidden from Essentials
        assertEquals(0, composeRule.onAllNodesWithTag("color_log_to_rec709_button").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("color_toggle_scopes_button").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("color_import_lut_button").fetchSemanticsNodes().size)

        // Scroll back to header before switching tabs
        composeRule.onNodeWithTag("color_before_after_button").performScrollTo()

        // 2. Switch to Pro Grade -> reveals Log->709, Scopes, 14-param Adjust, HSL, Curves, Wheels & LUT
        composeRule.onNodeWithTag("color_tab_1").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("color_log_to_rec709_button").performScrollTo().assertIsDisplayed().performClick()
        assertEquals("log_rec709", grade.presetId)

        composeRule.onNodeWithTag("color_toggle_scopes_button").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("color_live_scopes_card").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("color_before_after_button").performScrollTo()
        composeRule.onNodeWithTag("color_pro_subtab_2").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("color_hsl_hue_slider").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("color_before_after_button").performScrollTo()
        composeRule.onNodeWithTag("color_pro_subtab_3").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("color_import_lut_button").performScrollTo().assertIsDisplayed()
    }
}
