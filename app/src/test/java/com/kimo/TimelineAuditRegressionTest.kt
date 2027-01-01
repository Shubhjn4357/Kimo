package com.kimo

import android.content.Context
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.kimo.application.KimoContainer
import com.kimo.core.model.DepthTypographySpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.TimelineMarker
import com.kimo.core.model.TimelineMarkerType
import com.kimo.core.model.TimelineTrimMode
import com.kimo.core.model.TrackType
import com.kimo.core.timeline.TimelineEngine
import com.kimo.core.visualelements.VisualElement
import com.kimo.core.visualelements.VisualElementType
import com.kimo.design.tokens.KimoTheme
import com.kimo.features.MainViewModel
import com.kimo.features.ProjectLoadState
import com.kimo.features.studio.DepthTextTimelineLayerRow
import com.kimo.features.studio.StudioAudioEnvelopeOverlay
import com.kimo.features.studio.StudioMarkerEditDialog
import com.kimo.features.studio.StudioStoryboardReorderBar
import com.kimo.features.studio.TimelineDraggableClipItem
import com.kimo.features.studio.TimelineTrackRow
import com.kimo.features.studio.VisualElementTimelineLayerRow
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.test.longClick
import com.kimo.core.model.Keyframe
import com.kimo.core.model.KeyframeProperty
import com.kimo.features.studio.CompactTrackHeaderBadge
import com.kimo.features.studio.InteractiveTimelineBeatPinsOverlay
import com.kimo.features.studio.StudioTimelineCoreState
import com.kimo.features.studio.StudioTimelineHostCallbacks
import com.kimo.features.studio.StudioTimelineMarkerFlagsOverlay
import com.kimo.features.studio.StudioTimelineOverlayActions
import com.kimo.features.studio.StudioTimelineOverlayMetrics
import com.kimo.features.studio.StudioTimelinePlayheadOverlay
import com.kimo.features.studio.TimelineBeatMarkerEntry
import com.kimo.features.studio.TimelineGestureOwner
import com.kimo.features.studio.collectProjectBeatMarkers
import com.kimo.features.studio.computeMagneticSnapThresholdUs
import com.kimo.features.studio.snapEdgeMagneticallyUs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TimelineAuditRegressionTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun twoClipProject(): EditorProject {
        val asset1 = MediaAsset(
            id = "a1",
            uri = "file:///a1.mp4",
            displayName = "Clip 1",
            mediaType = MediaType.VIDEO,
            durationUs = 10_000_000L
        )
        val asset2 = MediaAsset(
            id = "a2",
            uri = "file:///a2.mp4",
            displayName = "Clip 2",
            mediaType = MediaType.VIDEO,
            durationUs = 10_000_000L
        )
        val c1 = EditorClip(
            id = "c1",
            assetId = "a1",
            label = "Clip 1",
            timelineStartUs = 0L,
            sourceStartUs = 1_000_000L,
            sourceEndUs = 4_000_000L
        )
        val c2 = EditorClip(
            id = "c2",
            assetId = "a2",
            label = "Clip 2",
            timelineStartUs = 3_000_000L,
            sourceStartUs = 2_000_000L,
            sourceEndUs = 5_000_000L,
            beatMarkersUs = listOf(1_250_000L)
        )
        return EditorProject(
            id = "p_audit",
            name = "Audit Project",
            durationUs = 6_000_000L,
            assets = listOf(asset1, asset2),
            tracks = listOf(
                EditorTrack(id = "t_video", name = "Main", type = TrackType.VIDEO, clips = listOf(c1, c2))
            ),
            markers = listOf(
                TimelineMarker(id = "m1", timeUs = 1_000_000L, label = "Root Marker", type = TimelineMarkerType.CHAPTER)
            ),
            depthTypography = DepthTypographySpec(
                id = "dt_1",
                enabled = true,
                headline = "HERO",
                startUs = 500_000L,
                endUs = 2_500_000L
            ),
            depthTypographyItems = listOf(
                DepthTypographySpec(
                    id = "dt_1",
                    enabled = true,
                    headline = "HERO",
                    startUs = 500_000L,
                    endUs = 2_500_000L
                ),
                DepthTypographySpec(
                    id = "dt_2",
                    enabled = true,
                    headline = "SUB",
                    startUs = 3_000_000L,
                    endUs = 4_500_000L
                )
            ),
            visualElements = listOf(
                VisualElement(
                    id = "ve_1",
                    templateId = "badge",
                    type = VisualElementType.BADGE,
                    text = "Intro Tag",
                    startTimeMs = 1_000L,
                    durationMs = 2_000L
                )
            )
        )
    }

    @Test
    fun nonRippleTrim_clampsToNeighborBoundariesWithoutOverlap() {
        val project = twoClipProject()

        // Try extending c2 start earlier into c1 (0..3s) while non-ripple
        val afterLeft = TimelineEngine.trimClipStart(
            project = project,
            trackId = "t_video",
            clipId = "c2",
            deltaUs = -1_500_000L,
            playheadUs = 0L,
            snapEnabled = false,
            rippleGap = false
        )
        val trimmedC2 = afterLeft.tracks.first().clips.first { it.id == "c2" }
        assertEquals(3_000_000L, trimmedC2.timelineStartUs)

        // Try extending c1 end later into c2 (starts at 3s) while non-ripple
        val afterRight = TimelineEngine.trimClipEnd(
            project = project,
            trackId = "t_video",
            clipId = "c1",
            deltaUs = 1_500_000L,
            playheadUs = 0L,
            snapEnabled = false,
            rippleGap = false
        )
        val trimmedC1 = afterRight.tracks.first().clips.first { it.id == "c1" }
        assertEquals(3_000_000L, TimelineEngine.clipDurationUs(trimmedC1))
    }

    @Test
    fun resolveScopedProjectForCompound_stripsRootMarkersPropsAndDepthTypography() {
        val base = twoClipProject()
        val created = TimelineEngine.createCompoundClip(base, setOf("c2"), name = "Comp")!!
        val scoped = TimelineEngine.resolveScopedProjectForCompound(
            rootProject = created.project,
            compoundPath = listOf(created.compoundSpecId)
        )

        assertTrue(scoped.markers.isEmpty())
        assertTrue(scoped.visualElements.isEmpty())
        assertTrue(scoped.depthTypographyItems.isEmpty())
        assertFalse(scoped.depthTypography.enabled)
    }

    @Test
    fun mainViewModel_preSnappedCommit_compoundGuards_andSingleUndoBatchDisable() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = KimoContainer(context)
        val vm = MainViewModel(container)
        val project = twoClipProject()
        vm._activeProjectState.value = ProjectLoadState.Ready(project)

        // 1. Pre-snapped move does not get snapped a second time by engine toward 3_000_000 boundary
        vm.moveClipAcrossTracksPreSnapped(
            sourceTrackId = "t_video",
            clipId = "c2",
            targetTrackId = "t_video",
            newTimelineStartUs = 3_060_000L,
            createNewStackAbove = false,
            playheadUs = 3_000_000L
        )
        val movedRoot = (vm.activeProjectState.value as ProjectLoadState.Ready).project
        val movedC2 = movedRoot.tracks.first().clips.first { it.id == "c2" }
        assertEquals(3_060_000L, movedC2.timelineStartUs)

        // 2. Batch disable depth typography items creates single undo step restoring both items
        vm.disableProjectDepthTypographyItems(setOf("dt_1", "dt_2"))
        val afterDisable = (vm.activeProjectState.value as ProjectLoadState.Ready).project
        assertTrue(afterDisable.depthTypographyItems.all { !it.enabled })
        assertFalse(afterDisable.depthTypography.enabled)

        vm.undo()
        val afterUndo = (vm.activeProjectState.value as ProjectLoadState.Ready).project
        assertTrue(afterUndo.depthTypographyItems.all { it.enabled })

        // 3. Compound edit path blocks root depth typography & visual element edits
        val created = TimelineEngine.createCompoundClip(afterUndo, setOf("c2"), name = "Nested")!!
        vm._activeProjectState.value = ProjectLoadState.Ready(created.project)
        vm.enterCompoundClip("t_video", created.compoundClipId)
        val propsBefore = (vm.activeProjectState.value as ProjectLoadState.Ready).project.visualElements
        vm.addProjectDepthTypography(DepthTypographySpec(id = "dt_blocked", enabled = true, headline = "NOPE"))
        vm.updateProjectVisualElements(emptyList(), "Blocked Clear")
        vm.popCompoundEditPath()
        val rootAfterExit = (vm.activeProjectState.value as ProjectLoadState.Ready).project
        assertFalse(rootAfterExit.depthTypographyItems.any { it.id == "dt_blocked" })
        assertEquals(propsBefore.size, rootAfterExit.visualElements.size)
    }

    @Test
    fun beatSnapEnabled_collectsBeatMarkersEvenWhenGeneralSnapDisabled() {
        val project = twoClipProject()
        val beatTargets = collectProjectBeatMarkers(project).map { it.globalTimeUs }.distinct().sorted()
        assertEquals(listOf(4_250_000L), beatTargets)
        val snap = snapEdgeMagneticallyUs(
            rawEdgeUs = 4_290_000L,
            targetsUs = beatTargets,
            thresholdUs = computeMagneticSnapThresholdUs(pxPerSecPx = 100f, densityPx = 2f)
        )
        assertTrue(snap.didSnap)
        assertEquals(4_250_000L, snap.snappedUs)
    }

    @Test
    fun markerEditDialog_savesClearedBlankLabelWithoutRestoringOldLabel() {
        val marker = TimelineMarker(id = "m1", timeUs = 1_000_000L, label = "Old Label")
        var savedLabel: String? = null

        composeRule.setContent {
            KimoTheme {
                StudioMarkerEditDialog(
                    marker = marker,
                    hapticsEnabled = false,
                    onSave = { label, _, _ -> savedLabel = label },
                    onDelete = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("marker_edit_label_input").performTextReplacement("")
        composeRule.onNodeWithTag("marker_edit_save_btn").performClick()
        assertEquals("", savedLabel)
    }

    @Test
    fun timelineClip_multiStepRightTrimRespectsClamp_andSlipDragEndsScrub() {
        val clip = EditorClip(
            id = "c1",
            assetId = "a1",
            label = "Shot",
            timelineStartUs = 1_000_000L,
            sourceStartUs = 1_000_000L,
            sourceEndUs = 3_000_000L
        )
        val asset = MediaAsset(
            id = "a1",
            uri = "file:///a1.mp4",
            displayName = "Shot",
            mediaType = MediaType.VIDEO,
            durationUs = 10_000_000L
        )
        var committedTrimDeltaUs = 0L
        var scrubStarted = 0
        var scrubEnded = 0
        var slipCommitted = false
        var trimMode by mutableStateOf(TimelineTrimMode.NORMAL)

        composeRule.setContent {
            KimoTheme {
                Box(modifier = Modifier.width(600.dp).height(80.dp)) {
                    TimelineDraggableClipItem(
                        clip = clip,
                        trackType = TrackType.VIDEO,
                        clipHeight = 50.dp,
                        isTrackExpanded = true,
                        asset = asset,
                        trackLocked = false,
                        rowIndex = 0,
                        totalRows = 1,
                        rowStepPx = 56f,
                        rowHeightsPx = listOf(56f),
                        rowSpacingPx = 4f,
                        clipIndex = 0,
                        clipCount = 1,
                        offsetX = 100.dp,
                        widthDp = 200.dp,
                        pxPerSecPx = 100f,
                        playheadUsProvider = { 1_500_000L },
                        laneAccent = androidx.compose.ui.graphics.Color.Cyan,
                        thumbnailPaths = emptyList(),
                        waveformPeaks = emptyList(),
                        isSelected = true,
                        hapticsEnabled = false,
                        snapEnabled = false,
                        onClick = {},
                        onEnsureSelected = {},
                        onJumpToKeyframe = {},
                        onDragUpdate = { _, _ -> },
                        onDragCommit = { _, _ -> false },
                        onDragCancel = {},
                        onReorderClip = {},
                        onTrimStart = {},
                        onTrimEnd = { delta -> committedTrimDeltaUs = delta },
                        minTrimStartUs = 500_000L,
                        maxTrimEndUs = 3_500_000L,
                        onScrubStart = { scrubStarted++ },
                        onScrubToUs = {},
                        onScrubEnd = { scrubEnded++ },
                        trimMode = trimMode,
                        onSlipDragCommit = { slipCommitted = true }
                    )
                }
            }
        }

        // Drag right trim handle by +100px (raw +1.0s, clamped by maxTrimEndUs=3.5s -> max delta +0.5s = 500_000us)
        composeRule.onNodeWithTag("trim_handle_right_c1").performTouchInput {
            down(center)
            moveBy(Offset(50f, 0f))
            moveBy(Offset(50f, 0f))
            up()
        }
        assertEquals(500_000L, committedTrimDeltaUs)

        // Switch to Slip mode and verify onScrubEnd is invoked cleanly on commit
        trimMode = TimelineTrimMode.SLIP
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("timeline_clip_c1").performTouchInput {
            down(center)
            moveBy(Offset(25f, 0f))
            moveBy(Offset(25f, 0f))
            up()
        }
        assertTrue(slipCommitted)
        assertTrue(scrubStarted >= 1)
        assertEquals(scrubStarted, scrubEnded)
    }

    @Test
    fun overlayTimelineLayers_multiStepHorizontalDragCommitsLinearlyWithoutOscillation() {
        var latestDepth by mutableStateOf(
            DepthTypographySpec(id = "dt_1", enabled = true, headline = "TITLE", startUs = 1_000_000L, endUs = 3_000_000L)
        )
        var latestProp by mutableStateOf(
            VisualElement(id = "ve_1", templateId = "t1", type = VisualElementType.BADGE, text = "Prop", startTimeMs = 1_000L, durationMs = 2_000L)
        )

        composeRule.setContent {
            KimoTheme {
                Column(modifier = Modifier.width(800.dp)) {
                    DepthTextTimelineLayerRow(
                        laneItems = listOf(latestDepth),
                        selectedDepthTextId = "dt_1",
                        totalDurationUs = 10_000_000L,
                        canvasWidth = 800.dp,
                        leadOffsetDp = 40.dp,
                        pxPerSecDp = 100.dp,
                        pxPerSecPx = 100f,
                        isSelected = true,
                        hapticsEnabled = false,
                        snapEnabled = false,
                        onSelect = {},
                        onUpdateDepthTypography = { latestDepth = it }
                    )
                    VisualElementTimelineLayerRow(
                        laneElements = listOf(latestProp),
                        allElements = listOf(latestProp),
                        selectedElementId = "ve_1",
                        totalDurationUs = 10_000_000L,
                        canvasWidth = 800.dp,
                        leadOffsetDp = 40.dp,
                        pxPerSecDp = 100.dp,
                        pxPerSecPx = 100f,
                        hapticsEnabled = false,
                        snapEnabled = false,
                        onSelectElement = {},
                        onUpdateElements = { updated, _ -> latestProp = updated.first() }
                    )
                }
            }
        }

        // At 100 px/sec, advancing past touchSlop then 50px + 50px = +1.0s shift (1_000_000L -> 2_000_000L)
        composeRule.onNodeWithTag("timeline_depth_text_clip").performTouchInput {
            down(center)
            moveBy(Offset(viewConfiguration.touchSlop + 1f, 0f))
            moveBy(Offset(49f, 0f))
            moveBy(Offset(50f, 0f))
            up()
        }
        assertEquals(2_000_000L, latestDepth.startUs)

        composeRule.onNodeWithTag("timeline_prop_clip_ve_1").performTouchInput {
            down(center)
            moveBy(Offset(viewConfiguration.touchSlop + 1f, 0f))
            moveBy(Offset(49f, 0f))
            moveBy(Offset(50f, 0f))
            up()
        }
        assertEquals(2_000L, latestProp.startTimeMs)
    }

    @Test
    fun storyboardReorderAndCoverCard_preserve48dpTouchTargets() {
        val project = twoClipProject()
        composeRule.setContent {
            KimoTheme {
                Column(modifier = Modifier.fillMaxWidth()) {
                    TimelineTrackRow(
                        track = project.tracks.first(),
                        rowHeight = 42.dp,
                        isExpanded = false,
                        assetMap = project.assets.associateBy { it.id },
                        rowIndex = 0,
                        totalRows = 1,
                        rowStepPx = 46f,
                        rowHeightsPx = listOf(42f),
                        rowSpacingPx = 4f,
                        canvasWidth = 800.dp,
                        leadOffsetDp = 64.dp,
                        coverPreviewModel = null,
                        showCoverSlot = true,
                        onOpenCoverOptions = {},
                        onOpenTransitionForClip = null,
                        pxPerSecDp = 80.dp,
                        pxPerSecPx = 80f,
                        playheadUsProvider = { 0L },
                        selectedClipId = null,
                        isDropHighlighted = false,
                        thumbnailsByAssetId = emptyMap(),
                        waveformsByKey = emptyMap(),
                        hapticsEnabled = false,
                        onSelectClip = {},
                        onEnsureSelected = {},
                        onClearSelection = {},
                        onJumpToKeyframe = { _, _ -> },
                        onDragUpdate = { _, _, _ -> },
                        onDragCommit = { _, _, _ -> false },
                        onDragCancel = {},
                        onReorderClip = { _, _ -> },
                        onTrimStart = { _, _ -> },
                        onTrimEnd = { _, _ -> },
                        onAddInlineClick = {}
                    )
                    StudioStoryboardReorderBar(
                        project = project,
                        selectedTrackId = "t_video",
                        selectedClipId = "c1",
                        thumbnailsByAssetId = emptyMap(),
                        hapticsEnabled = false,
                        onSelectAndSeekClip = { _, _, _ -> },
                        onReorderClipInTrack = { _, _, _ -> },
                        onExitStoryboard = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("timeline_cover_card")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("storyboard_move_left_0")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("storyboard_move_right_0")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun audioEnvelopeOverlay_yieldsHorizontalDragOnEmptyCanvasToParentScroll() {
        val clip = EditorClip(
            id = "c_audio",
            assetId = "a_aud",
            label = "Bed",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 5_000_000L
        )
        lateinit var scrollState: ScrollState

        composeRule.setContent {
            KimoTheme {
                scrollState = remember { ScrollState(initial = 0) }
                Row(
                    modifier = Modifier
                        .width(200.dp)
                        .height(64.dp)
                        .horizontalScroll(scrollState)
                ) {
                    Box(modifier = Modifier.width(600.dp).height(64.dp)) {
                        StudioAudioEnvelopeOverlay(
                            clip = clip,
                            clipDurationUs = 5_000_000L,
                            interactive = true,
                            hapticsEnabled = false,
                            onUpsertPoint = { _, _, _, _ -> },
                            onDeletePoint = {}
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("audio_envelope_overlay_c_audio").performTouchInput {
            val start = Offset(100f, centerY)
            down(start)
            moveBy(Offset(-30f, 0f))
            moveBy(Offset(-60f, 0f))
            up()
        }
        assertTrue("Expected parent horizontal scroll to advance", scrollState.value > 0)
    }

    @Test
    fun sequentialRightTrims_useUpdatedClipDuration_andEdgeKeyframeBeatsTrimHandle() {
        var clipState by mutableStateOf(
            EditorClip(
                id = "c1",
                assetId = "a1",
                label = "Shot",
                timelineStartUs = 1_000_000L,
                sourceStartUs = 0L,
                sourceEndUs = 2_000_000L,
                keyframes = listOf(
                    Keyframe(
                        id = "kf_1",
                        timeOffsetUs = 0L,
                        property = KeyframeProperty.SCALE,
                        value = 1.0f
                    )
                )
            )
        )
        val asset = MediaAsset(
            id = "a1",
            uri = "file:///a1.mp4",
            displayName = "Shot",
            mediaType = MediaType.VIDEO,
            durationUs = 10_000_000L
        )
        val recordedTrimDeltas = mutableListOf<Long>()
        var jumpedOffsetUs: Long? = null

        composeRule.setContent {
            KimoTheme {
                Box(modifier = Modifier.width(700.dp).height(90.dp)) {
                    val durSec = TimelineEngine.clipDurationUs(clipState) / 1_000_000f
                    TimelineDraggableClipItem(
                        clip = clipState,
                        trackType = TrackType.VIDEO,
                        clipHeight = 56.dp,
                        isTrackExpanded = true,
                        asset = asset,
                        trackLocked = false,
                        rowIndex = 0,
                        totalRows = 1,
                        rowStepPx = 60f,
                        rowHeightsPx = listOf(60f),
                        rowSpacingPx = 4f,
                        clipIndex = 0,
                        clipCount = 1,
                        offsetX = 100.dp,
                        widthDp = (durSec * 100f).dp,
                        pxPerSecPx = 100f,
                        playheadUsProvider = { 1_000_000L },
                        laneAccent = androidx.compose.ui.graphics.Color.Cyan,
                        thumbnailPaths = emptyList(),
                        waveformPeaks = emptyList(),
                        isSelected = true,
                        hapticsEnabled = false,
                        snapEnabled = false,
                        onClick = {},
                        onEnsureSelected = {},
                        onJumpToKeyframe = { jumpedOffsetUs = it },
                        onDragUpdate = { _, _ -> },
                        onDragCommit = { _, _ -> false },
                        onDragCancel = {},
                        onReorderClip = {},
                        onTrimStart = {},
                        onTrimEnd = { delta ->
                            recordedTrimDeltas += delta
                            clipState = clipState.copy(sourceEndUs = clipState.sourceEndUs + delta)
                        },
                        minTrimStartUs = 0L,
                        maxTrimEndUs = 6_000_000L
                    )
                }
            }
        }

        // First right trim: drag +50px past touchSlop -> +500_000us (2.0s -> 2.5s)
        composeRule.onNodeWithTag("trim_handle_right_c1").performTouchInput {
            down(center)
            moveBy(Offset(viewConfiguration.touchSlop + 1f, 0f))
            moveBy(Offset(50f, 0f))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(1, recordedTrimDeltas.size)
        val firstNewDurUs = TimelineEngine.clipDurationUs(clipState)
        assertTrue("Expected first trim to extend clip beyond 2.0s, got $firstNewDurUs", firstNewDurUs > 2_300_000L)

        // Second right trim at same zoom without leaving clip: must extend from updated duration, not snap back!
        composeRule.onNodeWithTag("trim_handle_right_c1").performTouchInput {
            down(center)
            moveBy(Offset(viewConfiguration.touchSlop + 1f, 0f))
            moveBy(Offset(50f, 0f))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(2, recordedTrimDeltas.size)
        assertTrue("Second trim delta should be positive, was ${recordedTrimDeltas[1]}", recordedTrimDeltas[1] > 300_000L)
        assertTrue(
            "Expected sequential trim to advance past first trim duration ($firstNewDurUs), got ${TimelineEngine.clipDurationUs(clipState)}",
            TimelineEngine.clipDurationUs(clipState) > firstNewDurUs + 300_000L
        )

        // Edge keyframe diamond at offsetUs = 0 must remain clickable over left trim handle
        composeRule.onNodeWithTag("clip_kf_diamond_c1_0").performClick()
        assertEquals(0L, jumpedOffsetUs)
    }

    @Test
    fun beatPinDrag_afterClipMove_commitsAgainstUpdatedClipState() {
        var entryState by mutableStateOf(
            TimelineBeatMarkerEntry(
                trackId = "t_video",
                clipId = "c1",
                beatIndex = 0,
                offsetUs = 500_000L,
                globalTimeUs = 1_500_000L,
                clipDurationUs = 2_000_000L
            )
        )
        var movedToOffsetUs: Long? = null

        composeRule.setContent {
            KimoTheme {
                Box(modifier = Modifier.width(600.dp).height(64.dp)) {
                    InteractiveTimelineBeatPinsOverlay(
                        beatEntries = listOf(entryState),
                        playheadUsProvider = { 0L },
                        beatSnapEnabled = true,
                        frameRate = 30,
                        snapEnabled = false,
                        snapTargetsProvider = { emptyList() },
                        onMagneticSnapChanged = {},
                        halfViewportPx = 50f,
                        viewportWidthPx = 600f,
                        pxPerSecPx = 100f,
                        scrollXPxProvider = { 0 },
                        hapticsEnabled = false,
                        onSeekToUs = {},
                        onMoveBeatMarker = { _, _, _, nextOffsetUs ->
                            movedToOffsetUs = nextOffsetUs
                        },
                        onPinDragActiveChanged = {}
                    )
                }
            }
        }

        // Move & extend the owning clip before dragging the beat pin (start: 1s -> 3s, dur: 2s -> 3s)
        entryState = entryState.copy(globalTimeUs = 3_500_000L, clipDurationUs = 3_000_000L)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("timeline_beat_pin_0").performTouchInput {
            down(center)
            moveBy(Offset(viewConfiguration.touchSlop + 1f, 0f))
            moveBy(Offset(50f, 0f))
            up()
        }
        composeRule.waitForIdle()
        assertNotNull(movedToOffsetUs)
        assertTrue(
            "Expected beat pin offset around 1_000_000us (0.5s + 0.5s drag), got $movedToOffsetUs",
            movedToOffsetUs!! in 950_000L..1_100_000L
        )
    }

    @Test
    fun parkedPlayhead_doesNotBlockMarkerFlagOrBeatPinAtSameTimestamp() {
        val marker = TimelineMarker(id = "m1", timeUs = 1_000_000L, label = "Cue")
        val beatEntry = TimelineBeatMarkerEntry(
            trackId = "t_video",
            clipId = "c1",
            beatIndex = 0,
            offsetUs = 1_000_000L,
            globalTimeUs = 2_000_000L,
            clipDurationUs = 3_000_000L
        )
        var editedMarker: TimelineMarker? = null
        var movedBeatOffsetUs: Long? = null
        var playheadScrubbed = false
        var activePlayheadUs by mutableLongStateOf(1_000_000L)

        val project = twoClipProject()
        lateinit var scrollState: ScrollState
        val coreState = StudioTimelineCoreState(
            project = project,
            playheadUs = activePlayheadUs,
            totalDurationUs = 6_000_000L,
            selectedTrackId = "t_video",
            selectedClipId = "c1",
            timelineZoom = 1f,
            thumbnailsByAssetId = emptyMap(),
            hapticsEnabled = false,
            playheadUsProvider = { activePlayheadUs }
        )
        val hostCallbacks = StudioTimelineHostCallbacks(
            onZoomChange = {},
            onSeekToUs = {},
            onToggleTrackVisibility = {},
            onToggleTrackMute = {},
            onToggleTrackLock = {},
            onAddInlineMediaToTrack = {},
            onStackMediaOnNewLayer = {},
            onAddTextClick = {},
            onOpenAudioDrawer = {},
            onScrubStart = { playheadScrubbed = true }
        )

        composeRule.setContent {
            KimoTheme {
                scrollState = remember { ScrollState(initial = 100) }
                val snapFlash = remember { Animatable(0f) }
                val splitFlash = remember { Animatable(0f) }
                val metrics = StudioTimelineOverlayMetrics(
                    frameRate = 30,
                    frameDurationUs = 33_333L,
                    displayedPlayheadUsProvider = { activePlayheadUs },
                    precisionExpandFraction = 0f,
                    isHoldPrecisionExpanded = false,
                    isLockedFramePrecision = false,
                    isFramePrecisionExpanded = false,
                    isPlayheadScrubbing = false,
                    isFilmstripScrolling = false,
                    isRulerZooming = false,
                    gestureOwner = TimelineGestureOwner.NONE,
                    pxPerSecPx = 100f,
                    halfViewportPx = 200f,
                    viewportWidthDp = 400.dp,
                    verticalCenterPadDp = 0.dp,
                    fullViewportTrackHeightDp = 120.dp,
                    timelineScrollState = scrollState,
                    visibleKeyframeTimestampsUs = emptyList(),
                    snapFlashAlpha = snapFlash,
                    splitFlashAlpha = splitFlash,
                    dynamicTracks = project.tracks
                )
                val actions = StudioTimelineOverlayActions(
                    setGestureOwner = {},
                    setRulerZooming = {},
                    setHoldPrecisionExpanded = {},
                    setPlayheadScrubbing = {},
                    setScrubbingPlayheadUs = {},
                    getScrubbingPlayheadUs = { activePlayheadUs },
                    toggleLockedFramePrecision = {},
                    onEditMarker = { editedMarker = it },
                    onResetProgrammaticScroll = {},
                    onZoomAnchorRequested = {}
                )
                Box(modifier = Modifier.width(400.dp).height(120.dp)) {
                    StudioTimelineMarkerFlagsOverlay(
                        markers = listOf(marker),
                        metrics = metrics,
                        hapticsEnabled = false,
                        onSeekToUs = {},
                        onEditMarker = { editedMarker = it },
                        modifier = Modifier.align(Alignment.TopStart)
                    )
                    InteractiveTimelineBeatPinsOverlay(
                        beatEntries = listOf(beatEntry),
                        playheadUsProvider = { activePlayheadUs },
                        beatSnapEnabled = true,
                        frameRate = 30,
                        snapEnabled = false,
                        snapTargetsProvider = { emptyList() },
                        onMagneticSnapChanged = {},
                        halfViewportPx = 200f,
                        viewportWidthPx = 400f,
                        pxPerSecPx = 100f,
                        scrollXPxProvider = { scrollState.value },
                        hapticsEnabled = false,
                        onSeekToUs = {},
                        onMoveBeatMarker = { _, _, _, nextOffsetUs -> movedBeatOffsetUs = nextOffsetUs },
                        onPinDragActiveChanged = {},
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                    StudioTimelinePlayheadOverlay(
                        state = coreState,
                        callbacks = hostCallbacks,
                        metrics = metrics,
                        actions = actions,
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                }
            }
        }

        // Long-clicking flag parked under playhead at 1_000_000L must still trigger marker edit
        composeRule.onNodeWithTag("timeline_marker_flag_m1").performTouchInput { longClick(center) }
        composeRule.waitForIdle()
        assertEquals("m1", editedMarker?.id)

        // Park playhead over beat pin at 2_000_000L (scroll = 200) and verify beat pin still drags
        activePlayheadUs = 2_000_000L
        composeRule.runOnUiThread {
            kotlinx.coroutines.runBlocking { scrollState.scrollTo(200) }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("timeline_beat_pin_0").performTouchInput {
            down(center)
            moveBy(Offset(viewConfiguration.touchSlop + 1f, 0f))
            moveBy(Offset(50f, 0f))
            up()
        }
        composeRule.waitForIdle()
        assertFalse(playheadScrubbed)
        assertNotNull(movedBeatOffsetUs)
        assertTrue(movedBeatOffsetUs!! > 1_300_000L)
    }

    @Test
    fun compactTrackHeaderButtons_preserve48dpTouchTargets() {
        val videoTrack = EditorTrack(id = "t_vid", name = "Main", type = TrackType.VIDEO, clips = emptyList())
        val overlayTrack = EditorTrack(id = "t_ovl", name = "Overlay", type = TrackType.OVERLAY, clips = emptyList())

        composeRule.setContent {
            KimoTheme {
                Column(modifier = Modifier.width(60.dp)) {
                    CompactTrackHeaderBadge(
                        track = videoTrack,
                        rowHeight = 42.dp,
                        isExpanded = false,
                        isPinned = false,
                        isHighlighted = false,
                        hapticsEnabled = false,
                        onSelectTrack = {},
                        onTogglePin = {},
                        onToggleLock = {},
                        onToggleVis = {},
                        onToggleMute = {}
                    )
                    CompactTrackHeaderBadge(
                        track = overlayTrack,
                        rowHeight = 42.dp,
                        isExpanded = false,
                        isPinned = false,
                        isHighlighted = false,
                        hapticsEnabled = false,
                        onSelectTrack = {},
                        onTogglePin = {},
                        onToggleLock = {},
                        onToggleVis = {},
                        onToggleMute = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("track_mute_t_vid")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("track_vis_t_ovl")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun reorderClipInTrack_withUnsortedClips_reordersByTimelineOrder() {
        val c1 = EditorClip(id = "c1", assetId = "a1", label = "First", timelineStartUs = 0L, sourceStartUs = 0L, sourceEndUs = 2_000_000L)
        val c2 = EditorClip(id = "c2", assetId = "a2", label = "Second", timelineStartUs = 2_000_000L, sourceStartUs = 0L, sourceEndUs = 2_000_000L)
        val c3 = EditorClip(id = "c3", assetId = "a3", label = "Third", timelineStartUs = 4_000_000L, sourceStartUs = 0L, sourceEndUs = 2_000_000L)
        // Stored out of timelineStartUs order
        val project = EditorProject(
            id = "p_unsorted",
            name = "Unsorted",
            tracks = listOf(
                EditorTrack(id = "t_video", name = "Video", type = TrackType.VIDEO, clips = listOf(c3, c1, c2))
            )
        )
        // Swap timeline index 0 ("c1") -> index 2 (after c3)
        val reordered = TimelineEngine.reorderClipInTrack(project, "t_video", fromIndex = 0, toIndex = 2)
        val orderedIds = reordered.tracks.first().clips.sortedBy { it.timelineStartUs }.map { it.id }
        assertEquals(listOf("c2", "c3", "c1"), orderedIds)
    }

    @Test
    fun trimClipStartAndSplit_sliceAndShiftKeyframesBeatMarkersAndLinkedAudio() {
        val videoAsset = MediaAsset(id = "a_vid", uri = "file:///v.mp4", displayName = "V", mediaType = MediaType.VIDEO, durationUs = 10_000_000L)
        val audioAsset = MediaAsset(id = "a_aud", uri = "file:///a.wav", displayName = "A", mediaType = MediaType.AUDIO, durationUs = 10_000_000L)
        val vidClip = EditorClip(
            id = "c_vid",
            assetId = "a_vid",
            label = "Vid",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 6_000_000L,
            linkedAudioClipId = "c_aud",
            keyframes = listOf(
                Keyframe(id = "kf_early", timeOffsetUs = 500_000L, property = KeyframeProperty.SCALE, value = 1.1f),
                Keyframe(id = "kf_mid", timeOffsetUs = 2_500_000L, property = KeyframeProperty.SCALE, value = 1.3f),
                Keyframe(id = "kf_late", timeOffsetUs = 4_500_000L, property = KeyframeProperty.SCALE, value = 1.5f)
            ),
            beatMarkersUs = listOf(400_000L, 2_200_000L, 4_200_000L)
        )
        val audClip = EditorClip(
            id = "c_aud",
            assetId = "a_aud",
            label = "Aud",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 6_000_000L,
            sourceVideoClipId = "c_vid",
            beatMarkersUs = listOf(400_000L, 2_200_000L, 4_200_000L)
        )
        val project = EditorProject(
            id = "p_trim_split",
            name = "TrimSplit",
            assets = listOf(videoAsset, audioAsset),
            tracks = listOf(
                EditorTrack(id = "t_video", name = "Video", type = TrackType.VIDEO, clips = listOf(vidClip)),
                EditorTrack(id = "t_audio", name = "Audio", type = TrackType.AUDIO, clips = listOf(audClip))
            )
        )

        // Trim start by +1s: early 0.5s keyframe & 0.4s beat dropped, remaining shifted by -1s
        val trimmed = TimelineEngine.trimClipStart(
            project = project,
            trackId = "t_video",
            clipId = "c_vid",
            deltaUs = 1_000_000L,
            playheadUs = 0L,
            snapEnabled = false,
            rippleGap = false
        )
        val trimmedVid = trimmed.tracks[0].clips.single()
        val trimmedAud = trimmed.tracks[1].clips.single()
        assertEquals(listOf(1_500_000L, 3_500_000L), trimmedVid.keyframes.map { it.timeOffsetUs })
        assertEquals(listOf(1_200_000L, 3_200_000L), trimmedVid.beatMarkersUs)
        assertEquals(listOf(1_200_000L, 3_200_000L), trimmedAud.beatMarkersUs)

        // Split trimmed clip (starts at 1s, len 5s -> ends 6s) at playhead 3s (offset 2s from 1s)
        val split = TimelineEngine.splitClipAtPlayhead(trimmed, "t_video", "c_vid", playheadUs = 3_000_000L)!!
        val vidHalves = split.tracks[0].clips.sortedBy { it.timelineStartUs }
        val audHalves = split.tracks[1].clips.sortedBy { it.timelineStartUs }
        assertEquals(listOf(1_500_000L), vidHalves[0].keyframes.map { it.timeOffsetUs })
        assertEquals(listOf(1_200_000L), vidHalves[0].beatMarkersUs)
        assertEquals(listOf(1_500_000L), vidHalves[1].keyframes.map { it.timeOffsetUs })
        assertEquals(listOf(1_200_000L), vidHalves[1].beatMarkersUs)
        assertEquals(listOf(1_200_000L), audHalves[0].beatMarkersUs)
        assertEquals(listOf(1_200_000L), audHalves[1].beatMarkersUs)
    }

    @Test
    fun deleteClipWithRipple_shiftsDownstreamLinkedAudioClipStart() {
        val c1 = EditorClip(id = "c1", assetId = "a1", label = "One", timelineStartUs = 0L, sourceStartUs = 0L, sourceEndUs = 2_000_000L)
        val c2 = EditorClip(
            id = "c2",
            assetId = "a2",
            label = "Two",
            timelineStartUs = 2_000_000L,
            sourceStartUs = 0L,
            sourceEndUs = 3_000_000L,
            linkedAudioClipId = "aud_2",
            offsetMs = 0L
        )
        val aud2 = EditorClip(
            id = "aud_2",
            assetId = "a_aud",
            label = "Aud Two",
            timelineStartUs = 2_000_000L,
            sourceStartUs = 0L,
            sourceEndUs = 3_000_000L,
            sourceVideoClipId = "c2"
        )
        val project = EditorProject(
            id = "p_del_ripple",
            name = "RippleDel",
            tracks = listOf(
                EditorTrack(id = "t_video", name = "Video", type = TrackType.VIDEO, clips = listOf(c1, c2)),
                EditorTrack(id = "t_audio", name = "Audio", type = TrackType.AUDIO, clips = listOf(aud2))
            )
        )

        val afterDelete = TimelineEngine.deleteClip(project, "t_video", "c1", rippleGap = true)
        val nextC2 = afterDelete.tracks[0].clips.single()
        val nextAud2 = afterDelete.tracks[1].clips.single()
        assertEquals(0L, nextC2.timelineStartUs)
        assertEquals(0L, nextAud2.timelineStartUs)
    }

    @Test
    fun compoundScope_allowsVolumeEnvelopeEdits_andBlocksRootMarkers() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = KimoContainer(context)
        val vm = MainViewModel(container)
        val base = twoClipProject()
        val created = TimelineEngine.createCompoundClip(base, setOf("c2"), name = "CompEnv")!!
        vm._activeProjectState.value = ProjectLoadState.Ready(created.project)

        vm.enterCompoundClip("t_video", created.compoundClipId)
        val innerProject = vm.currentScopedProject()!!
        val innerClip = innerProject.tracks.first().clips.first()
        val innerTrackId = innerProject.tracks.first().id

        // Root marker mutation must be blocked while inside compound scope
        vm.addTimelineMarkerAt(500_000L)
        // Volume envelope upsert + delete must apply to inner clip inside compound scope
        vm.upsertClipVolumeEnvelopePoint(innerTrackId, innerClip.id, pointId = null, timeOffsetUs = 400_000L, gainLinear = 0.5f, recordUndo = true)
        val afterUpsert = vm.currentScopedProject()!!
        val volKfs = afterUpsert.tracks.first().clips.first().keyframes.filter { it.property == KeyframeProperty.VOLUME }
        assertEquals(1, volKfs.size)
        assertEquals(0.5f, volKfs.first().value, 0.001f)

        vm.deleteClipVolumeEnvelopePoint(innerTrackId, innerClip.id, volKfs.first().id)
        val afterDelete = vm.currentScopedProject()!!
        assertTrue(afterDelete.tracks.first().clips.first().keyframes.none { it.property == KeyframeProperty.VOLUME })

        vm.popCompoundEditPath()
        val rootAfter = (vm.activeProjectState.value as ProjectLoadState.Ready).project
        assertEquals(base.markers.size, rootAfter.markers.size)
    }

    @Test
    fun unselectedOverlayItems_hideTrimHandles_soTapSelectionWorksOnCompactBars() {
        val depthItem = DepthTypographySpec(
            id = "dt_compact",
            enabled = true,
            headline = "Short",
            startUs = 0L,
            endUs = 400_000L // Narrow bar: 40dp -> coerced to 56dp
        )
        val propItem = VisualElement(
            id = "ve_compact",
            templateId = "badge",
            type = VisualElementType.BADGE,
            text = "Pin",
            startTimeMs = 0L,
            durationMs = 400L
        )
        var selectedDepthId: String? = null
        var selectedPropId: String? = null

        composeRule.setContent {
            KimoTheme {
                Column(modifier = Modifier.width(300.dp)) {
                    DepthTextTimelineLayerRow(
                        laneItems = listOf(depthItem),
                        selectedDepthTextId = selectedDepthId,
                        totalDurationUs = 4_000_000L,
                        canvasWidth = 300.dp,
                        leadOffsetDp = 0.dp,
                        pxPerSecDp = 60.dp,
                        pxPerSecPx = 60f,
                        isSelected = false,
                        hapticsEnabled = false,
                        onSelect = { selectedDepthId = it.id },
                        onUpdateDepthTypography = {}
                    )
                    VisualElementTimelineLayerRow(
                        laneElements = listOf(propItem),
                        allElements = listOf(propItem),
                        selectedElementId = selectedPropId,
                        totalDurationUs = 4_000_000L,
                        canvasWidth = 300.dp,
                        leadOffsetDp = 0.dp,
                        pxPerSecDp = 60.dp,
                        pxPerSecPx = 60f,
                        hapticsEnabled = false,
                        onSelectElement = { selectedPropId = it.id },
                        onUpdateElements = { _, _ -> }
                    )
                }
            }
        }

        // Trim handles should not exist until the overlay item is selected
        composeRule.onNodeWithTag("timeline_depth_text_trim_start").assertDoesNotExist()
        composeRule.onNodeWithTag("timeline_depth_text_trim_end").assertDoesNotExist()
        composeRule.onNodeWithTag("timeline_prop_trim_start_ve_compact").assertDoesNotExist()
        composeRule.onNodeWithTag("timeline_prop_trim_end_ve_compact").assertDoesNotExist()

        composeRule.onNodeWithTag("timeline_depth_text_clip").performClick()
        composeRule.onNodeWithTag("timeline_prop_clip_ve_compact").performClick()
        composeRule.waitForIdle()
        assertEquals("dt_compact", selectedDepthId)
        assertEquals("ve_compact", selectedPropId)
    }
}
