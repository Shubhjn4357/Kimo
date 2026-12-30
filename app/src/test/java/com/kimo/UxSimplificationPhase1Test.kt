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
import com.kimo.core.model.EditorClip
import com.kimo.core.model.TimelineTrimMode
import com.kimo.design.tokens.KimoTheme
import com.kimo.features.studio.StudioSlimTimelineControlStrip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UxSimplificationPhase1Test {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun slimTimelineControlStrip_hidesFloatingBarsAndExposesOnDemandModesPopover() {
        val sampleClip = EditorClip(
            id = "c1",
            assetId = "a1",
            label = "Intro Shot",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 3_000_000L
        )
        var trimMode by mutableStateOf(TimelineTrimMode.NORMAL)
        var snapEnabled by mutableStateOf(true)
        var rippleEnabled by mutableStateOf(false)
        var envMode by mutableStateOf(false)
        var locked1F by mutableStateOf(false)
        var duplicated = false

        composeRule.setContent {
            KimoTheme {
                Box(modifier = Modifier.fillMaxWidth()) {
                    StudioSlimTimelineControlStrip(
                        selectedClip = sampleClip,
                        selectedTrackId = "track_video",
                        isSelectedTrackLocked = false,
                        markerCount = 0,
                        trimMode = trimMode,
                        isFramePrecisionExpanded = locked1F,
                        isLockedFramePrecision = locked1F,
                        snapEnabled = snapEnabled,
                        rippleEnabled = rippleEnabled,
                        isAudioEnvelopeEditMode = envMode,
                        isCompoundMultiSelectMode = false,
                        selectedMultiCount = 0,
                        hapticsEnabled = false,
                        onTrimModeChange = { trimMode = it },
                        onToggleLockedFramePrecision = { locked1F = !locked1F },
                        onToggleSnap = { snapEnabled = it },
                        onToggleRipple = { rippleEnabled = it },
                        onToggleAudioEnvelopeEditMode = { envMode = it },
                        onAddMarkerAtPlayhead = {},
                        onToggleCompoundMultiSelectMode = {},
                        onCreateCompoundFromMultiSelect = {},
                        onEnterSelectedCompound = null,
                        onUngroupSelectedCompound = null,
                        onClearSelection = {},
                        onDuplicateSelectedClip = { duplicated = true }
                    )
                }
            }
        }

        // 1. Slim strip & single Modes button visible; old floating bars are absent
        composeRule.onNodeWithTag("studio_slim_timeline_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("studio_timeline_modes_button").assertIsDisplayed()
        composeRule.onNodeWithTag("timeline_selected_clip_chip").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("timeline_selected_clip_floating_bar").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("timeline_active_trim_chip").fetchSemanticsNodes().size)

        // 2. Open Modes popover and select Slip trim mode
        composeRule.onNodeWithTag("studio_timeline_modes_button").performClick()
        composeRule.onNodeWithTag("studio_timeline_modes_popover").assertIsDisplayed()
        composeRule.onNodeWithTag("trim_mode_slip").performClick()
        assertEquals(TimelineTrimMode.SLIP, trimMode)

        // 3. Duplicate from Selected Clip inside popover works and closes popover cleanly
        composeRule.onNodeWithTag("popover_clip_duplicate").performClick()
        assertTrue(duplicated)

        // 4. Active non-default Slip badge appears on the slim strip and resets on tap
        composeRule.onNodeWithTag("timeline_active_trim_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("timeline_active_trim_chip").performClick()
        assertEquals(TimelineTrimMode.NORMAL, trimMode)
    }
}
