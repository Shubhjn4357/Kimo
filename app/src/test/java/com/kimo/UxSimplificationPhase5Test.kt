package com.kimo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.kimo.core.model.ChromaKeySpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.PrivacyBlurRegion
import com.kimo.core.model.TrackType
import com.kimo.core.model.VideoMaskShape
import com.kimo.core.model.VideoMaskSpec
import com.kimo.core.translation.SubtitleDisplayMode
import com.kimo.design.tokens.KimoTheme
import com.kimo.features.studio.StudioCompositeTab
import com.kimo.features.studio.StudioCompositingPanel
import com.kimo.features.studio.StudioInteractiveCanvas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UxSimplificationPhase5Test {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun compositePanel_defaultsToEssentials_andTucksFineControlsInsideFineTuneTab() {
        var activeTab by mutableStateOf(StudioCompositeTab.BLEND)
        var maskSpec by mutableStateOf(VideoMaskSpec(shape = VideoMaskShape.RECTANGLE))
        var chromaSpec by mutableStateOf(ChromaKeySpec(enabled = true))
        val privacyRegion = PrivacyBlurRegion(id = "priv_1", label = "Face 1")

        val clip = EditorClip(
            id = "clip_comp_1",
            assetId = "ast_comp",
            label = "Overlay",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 5_000_000L,
            privacyBlurRegions = listOf(privacyRegion)
        )

        composeRule.setContent {
            KimoTheme {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    StudioCompositingPanel(
                        selectedClip = clip.copy(videoMask = maskSpec, chromaKey = chromaSpec),
                        evaluatedMask = maskSpec,
                        hasMaskKeyframeAtPlayhead = false,
                        activeTab = activeTab,
                        isChromaEyedropperActive = false,
                        hapticsEnabled = false,
                        onTabChange = { activeTab = it },
                        onUpdateBlendMode = { _, _ -> },
                        onUpdateVideoMask = { next, _ -> maskSpec = next },
                        onToggleMaskKeyframe = {},
                        onUpdateChromaKey = { next, _ -> chromaSpec = next },
                        onToggleChromaEyedropper = {},
                        onAddAdjustmentLayer = {},
                        selectedPrivacyRegionId = privacyRegion.id,
                        isPrivacyEditMode = false
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Blend tab: visual cards + opacity slider, no redundant detail tier strip
        composeRule.onNodeWithTag("composite_blend_opacity_slider").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("composite_detail_tier_tab_0").fetchSemanticsNodes().size)

        // Mask tab -> Essentials by default: Feather & Invert shown; Rotation, Corner, Keyframe tucked
        composeRule.onNodeWithTag("composite_tab_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("composite_detail_tier_tab_0").assertIsDisplayed()
        composeRule.onNodeWithTag("mask_panel_invert_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("mask_panel_feather_slider").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("mask_panel_keyframe_chip").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("mask_panel_rotation_slider").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("mask_panel_corner_slider").fetchSemanticsNodes().size)

        // Switch to Fine Tune -> reveals Keyframe, Rotation, and Corner Radius
        composeRule.onNodeWithTag("composite_detail_tier_tab_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("mask_panel_keyframe_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("mask_panel_rotation_slider").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("mask_panel_corner_slider").performScrollTo().assertIsDisplayed()

        // Switch back to Essentials, then test Chroma tab
        composeRule.onNodeWithTag("composite_detail_tier_tab_0").performScrollTo().performClick()
        composeRule.onNodeWithTag("composite_tab_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chroma_enable_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("chroma_eyedropper_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("chroma_strength_slider").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("chroma_matte_view_chip").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("chroma_feather_slider").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("chroma_spill_slider").fetchSemanticsNodes().size)

        // Fine Tune on Chroma -> reveals Matte View, Edge Feather, Spill Suppress
        composeRule.onNodeWithTag("composite_detail_tier_tab_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chroma_matte_view_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("chroma_feather_slider").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("chroma_spill_slider").performScrollTo().assertIsDisplayed()

        // Switch back to Essentials, then test Privacy tab
        composeRule.onNodeWithTag("composite_detail_tier_tab_0").performScrollTo().performClick()
        composeRule.onNodeWithTag("composite_tab_3").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("privacy_auto_faces_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("privacy_intensity_slider").performScrollTo().assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("privacy_style_mosaic").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("privacy_feather_slider").fetchSemanticsNodes().size)

        // Fine Tune on Privacy -> reveals Style, Shape, Track Box, Edge Feather
        composeRule.onNodeWithTag("composite_detail_tier_tab_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("privacy_style_mosaic").assertIsDisplayed()
        composeRule.onNodeWithTag("privacy_track_selected_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("privacy_feather_slider").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun unifiedCanvasActiveModeBanner_rendersAcrossModes_andHandlesResetAndDone() {
        val asset = MediaAsset(
            id = "ast_1",
            uri = "file:///tmp/sample.mp4",
            displayName = "sample.mp4",
            mediaType = MediaType.VIDEO,
            durationUs = 6_000_000L,
            width = 1080,
            height = 1920
        )
        val clip = EditorClip(
            id = "clip_1",
            assetId = asset.id,
            label = "Main",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 6_000_000L,
            videoMask = VideoMaskSpec(shape = VideoMaskShape.CIRCLE)
        )
        val project = EditorProject(
            id = "proj_banner",
            name = "Banner Test",
            assets = listOf(asset),
            tracks = listOf(
                EditorTrack(id = "tr_v", name = "Video", type = TrackType.VIDEO, clips = listOf(clip))
            )
        )

        var maskMode by mutableStateOf(true)
        var envelopeMode by mutableStateOf(false)
        var multiSelectMode by mutableStateOf(false)
        var resetCount by mutableIntStateOf(0)

        composeRule.setContent {
            KimoTheme {
                Box(modifier = Modifier.size(360.dp, 420.dp)) {
                    StudioInteractiveCanvas(
                        project = project,
                        player = null,
                        hasPlayableComposition = false,
                        playheadUs = 1_000_000L,
                        activeAsset = asset,
                        selectedTrackId = "tr_v",
                        selectedClipId = clip.id,
                        activeSubtitleCue = null,
                        subtitleDisplayMode = SubtitleDisplayMode.ORIGINAL,
                        thumbnailsByAssetId = emptyMap(),
                        hapticsEnabled = false,
                        onSelectClip = { _, _ -> },
                        onBeginTransformEdit = {},
                        onUpdateTransform = { _, _ -> },
                        onResetTransform = {},
                        onDeleteAsset = { _, _ -> },
                        isMaskEditMode = maskMode,
                        onUpdateVideoMask = { _, _ -> },
                        onResetVideoMask = { resetCount++ },
                        onDismissMaskEdit = { maskMode = false },
                        isAudioEnvelopeEditMode = envelopeMode,
                        onResetAudioEnvelope = { resetCount++ },
                        onDismissAudioEnvelope = { envelopeMode = false },
                        isCompoundMultiSelectMode = multiSelectMode,
                        multiSelectedCount = 2,
                        onResetCompoundMultiSelect = { resetCount++ },
                        onDismissCompoundMultiSelect = { multiSelectMode = false }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // 1. Mask Edit Mode active -> unified banner with Mask instruction, Reset, and Done
        composeRule.onNodeWithTag("studio_canvas_active_mode_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Mask · Drag handles · Pinch scale").assertIsDisplayed()
        composeRule.onNodeWithTag("canvas_mode_banner_reset_btn").performClick()
        assertEquals(1, resetCount)

        composeRule.onNodeWithTag("canvas_mode_banner_done_btn").performClick()
        composeRule.waitForIdle()
        assertFalse(maskMode)
        assertEquals(0, composeRule.onAllNodesWithTag("studio_canvas_active_mode_banner").fetchSemanticsNodes().size)

        // 2. Volume Envelope Mode active -> unified banner switches cleanly
        envelopeMode = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("studio_canvas_active_mode_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Envelope · Tap waveform points").assertIsDisplayed()
        composeRule.onNodeWithTag("canvas_mode_banner_done_btn").performClick()
        composeRule.waitForIdle()
        assertFalse(envelopeMode)

        // 3. Compound Multi-Select Mode active -> unified banner shows count & exits cleanly
        multiSelectMode = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("studio_canvas_active_mode_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Select (2) · Tap clips to group").assertIsDisplayed()
        composeRule.onNodeWithTag("canvas_mode_banner_reset_btn").performClick()
        assertEquals(2, resetCount)
        composeRule.onNodeWithTag("canvas_mode_banner_done_btn").performClick()
        composeRule.waitForIdle()
        assertFalse(multiSelectMode)
        assertTrue(resetCount == 2)
    }
}
