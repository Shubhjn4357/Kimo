package com.kimo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.kimo.core.model.TrackType
import com.kimo.design.tokens.KimoTheme
import com.kimo.features.studio.StudioGlobalHub
import com.kimo.features.studio.StudioSmartBottomDock
import com.kimo.features.studio.StudioToolOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UxSimplificationPhase2Test {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun globalDock_showsSixHubs_andSubStripsRouteToAllToolsAndDrawers() {
        var activeHub by mutableStateOf<StudioGlobalHub?>(null)
        var selectedTool by mutableStateOf<StudioToolOption?>(null)
        var addTextOpened = false
        var brandKitOpened = false

        composeRule.setContent {
            KimoTheme {
                Box(modifier = Modifier.fillMaxWidth()) {
                    StudioSmartBottomDock(
                        activeTool = selectedTool,
                        selectedTrackType = null,
                        forceGlobalTools = false,
                        activeGlobalHub = activeHub,
                        isSelectedTrackLocked = false,
                        hapticsEnabled = false,
                        modifiedTools = setOf(StudioToolOption.COLOR),
                        onActiveGlobalHubChange = { activeHub = it },
                        onToggleGlobalTools = {},
                        onSelectTool = { selectedTool = it },
                        onOpenAddTextDialog = { addTextOpened = true },
                        onOpenBrandKitDrawer = { brandKitOpened = true },
                        onReplaceSelectedClip = {},
                        onDuplicateSelectedClip = {},
                        onToggleSelectedTrackLock = {},
                        onShiftClipLayerOrder = {}
                    )
                }
            }
        }

        // 1. All 6 global hubs appear cleanly
        StudioGlobalHub.entries.forEach { hub ->
            composeRule.onNodeWithTag(hub.testTag).assertIsDisplayed()
        }
        assertEquals(0, composeRule.onAllNodesWithTag("studio_global_hub_sub_strip").fetchSemanticsNodes().size)

        // 2. Effects hub opens sub-strip and selects Style FX
        composeRule.onNodeWithTag("hub_effects").performClick()
        composeRule.onNodeWithTag("studio_global_hub_sub_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("hub_sub_style_fx").performClick()
        assertEquals(StudioToolOption.RESTYLE, selectedTool)

        // 3. Canvas hub exposes Brand Kit directly
        composeRule.onNodeWithTag("hub_canvas").performClick()
        composeRule.onNodeWithTag("hub_sub_brand_kit").performClick()
        assertTrue(brandKitOpened)

        // 4. Text hub exposes Add Text directly when no text clip is selected
        composeRule.onNodeWithTag("hub_text").performClick()
        composeRule.onNodeWithTag("hub_sub_add_text").performClick()
        assertTrue(addTextOpened)
    }

    @Test
    fun contextualDock_streamlinesVideoBar_andExposesOverflowAndQuickActionsInMoreMenu() {
        var selectedTrackType by mutableStateOf<TrackType?>(TrackType.VIDEO)
        var forceGlobalTools by mutableStateOf(false)
        var activeHub by mutableStateOf<StudioGlobalHub?>(null)
        var selectedTool by mutableStateOf<StudioToolOption?>(null)
        var duplicated = false
        var lockToggled = false

        composeRule.setContent {
            KimoTheme {
                Box(modifier = Modifier.fillMaxWidth()) {
                    StudioSmartBottomDock(
                        activeTool = selectedTool,
                        selectedTrackType = selectedTrackType,
                        forceGlobalTools = forceGlobalTools,
                        activeGlobalHub = activeHub,
                        isSelectedTrackLocked = false,
                        hapticsEnabled = false,
                        modifiedTools = emptySet(),
                        onActiveGlobalHubChange = { activeHub = it },
                        onToggleGlobalTools = { forceGlobalTools = !forceGlobalTools },
                        onSelectTool = { selectedTool = it },
                        onOpenAddTextDialog = {},
                        onOpenBrandKitDrawer = {},
                        onReplaceSelectedClip = {},
                        onDuplicateSelectedClip = { duplicated = true },
                        onToggleSelectedTrackLock = { lockToggled = true },
                        onShiftClipLayerOrder = {}
                    )
                }
            }
        }

        // 1. Primary tools visible, overflow tools tucked into More menu
        composeRule.onNodeWithTag("dock_tool_cut").assertIsDisplayed()
        composeRule.onNodeWithTag("dock_tool_transform").assertIsDisplayed()
        composeRule.onNodeWithTag("dock_tool_more_menu").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("dock_tool_restyle").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("dock_tool_extract_audio").fetchSemanticsNodes().size)

        // 2. More menu exposes overflow Pro tools and quick actions
        composeRule.onNodeWithTag("dock_tool_more_menu").performClick()
        composeRule.onNodeWithTag("dock_more_menu_popover").assertIsDisplayed()
        composeRule.onNodeWithTag("more_tool_restyle").performClick()
        assertEquals(StudioToolOption.RESTYLE, selectedTool)

        // 3. Quick actions work from More menu
        composeRule.onNodeWithTag("dock_tool_more_menu").performClick()
        composeRule.onNodeWithTag("more_clip_duplicate").performClick()
        assertTrue(duplicated)

        composeRule.onNodeWithTag("dock_tool_more_menu").performClick()
        composeRule.onNodeWithTag("more_clip_lock").performClick()
        assertTrue(lockToggled)

        // 4. Context toggle switches cleanly to 6-hub global dock and back
        composeRule.onNodeWithTag("dock_context_toggle").performClick()
        composeRule.onNodeWithTag("studio_global_hub_dock").assertIsDisplayed()
        composeRule.onNodeWithTag("hub_media").assertIsDisplayed()
    }
}
