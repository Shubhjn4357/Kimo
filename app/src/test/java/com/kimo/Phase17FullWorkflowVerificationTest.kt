package com.kimo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import com.kimo.core.audio.AudioExtractionManager
import com.kimo.core.audio.SpeechNoiseCleanDsp
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.ClipCutoutSpec
import com.kimo.core.model.CutoutMode
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.ProjectLinkSpec
import com.kimo.core.model.ProjectLinkType
import com.kimo.core.model.TrackType
import com.kimo.core.model.TransformSpec
import com.kimo.core.rendering.HardwarePreviewBuffer
import com.kimo.core.rendering.RestylePresetCatalog
import com.kimo.core.rendering.StudioEffectBuilder
import com.kimo.core.timeline.TimelineEngine
import com.kimo.core.translation.SubtitleDisplayMode
import com.kimo.design.tokens.KimoTheme
import com.kimo.feature.camera.domain.model.CameraCapabilities
import com.kimo.feature.camera.domain.model.CameraLensFacing
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.GreenScreenConfig
import com.kimo.feature.camera.effects.ChromaKeyGlEffect
import com.kimo.feature.camera.sensors.HorizonRollTrack
import com.kimo.features.studio.StudioContextualBottomBar
import com.kimo.features.studio.StudioContextualTools
import com.kimo.features.studio.StudioCutoutsPanel
import com.kimo.features.studio.StudioInteractiveCanvas
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.doubleClick
import com.kimo.features.studio.StudioLinksPanel
import com.kimo.features.studio.StudioRestylePanel
import com.kimo.features.studio.StudioToolOption
import com.kimo.features.studio.StudioTransportBar
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs
import kotlin.math.sqrt

@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase17FullWorkflowVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun sampleClip(
        id: String = "clip_v1",
        assetId: String = "asset_v1",
        timelineStartUs: Long = 0L,
        sourceStartUs: Long = 2_000_000L,
        sourceEndUs: Long = 6_000_000L,
        transform: TransformSpec = TransformSpec()
    ): EditorClip = EditorClip(
        id = id,
        assetId = assetId,
        label = "Clip $id",
        timelineStartUs = timelineStartUs,
        sourceStartUs = sourceStartUs,
        sourceEndUs = sourceEndUs,
        transform = transform
    )

    private fun sampleAsset(
        id: String = "asset_v1",
        durationUs: Long = 10_000_000L
    ): MediaAsset = MediaAsset(
        id = id,
        uri = "file:///tmp/$id.mp4",
        localPath = "/tmp/$id.mp4",
        displayName = "$id.mp4",
        mediaType = MediaType.VIDEO,
        durationUs = durationUs,
        width = 1080,
        height = 1920
    )

    private fun sampleProject(
        clip: EditorClip = sampleClip(),
        links: List<ProjectLinkSpec> = emptyList()
    ): EditorProject = EditorProject(
        id = "proj_p17",
        name = "Phase 17 Verification",
        aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
        targetResolution = ExportResolution.FHD_1080P,
        width = 1080,
        height = 1920,
        durationUs = 10_000_000L,
        assets = listOf(sampleAsset()),
        tracks = listOf(
            EditorTrack(
                id = "track_v1",
                name = "Video",
                type = TrackType.VIDEO,
                clips = listOf(clip)
            )
        ),
        links = links
    )

    // --- 1. Camera Workflows ---

    @Test
    fun phase17_cameraPermissionsGreenScreenZoomAndHorizonLockWorkflows() {
        // Permission transition + camera switch + exposure + zoom stops
        val deniedState = CameraUiState(
            cameraPermissionGranted = false,
            audioPermissionGranted = false,
            lensFacing = CameraLensFacing.FRONT
        )
        assertFalse(deniedState.cameraPermissionGranted)

        val grantedState = deniedState.copy(
            cameraPermissionGranted = true,
            audioPermissionGranted = true,
            isCameraReady = true,
            lensFacing = CameraLensFacing.BACK,
            exposureIndex = 2,
            zoomRatio = 2.0f
        )
        assertTrue(grantedState.cameraPermissionGranted && grantedState.isCameraReady)
        assertEquals(CameraLensFacing.BACK, grantedState.lensFacing)
        assertEquals(2, grantedState.exposureIndex)

        val stops = CameraCapabilities.buildZoomStops(minZoom = 0.5f, maxZoom = 8.0f)
        assertTrue(stops.any { it.label == "0.5x" })
        assertTrue(stops.any { it.label == "1x" })
        assertTrue(stops.any { it.label == "2x" })
        assertTrue(stops.any { it.label == "5x" })

        // Green screen defaults to chroma green (#00D138 key / #00B140 backdrop) and activates non-no-op GL effect
        val greenConfig = GreenScreenConfig(enabled = true)
        assertEquals(0xFF00D138L, greenConfig.effectiveKeySwatchHex())
        assertFalse(ChromaKeyGlEffect(greenConfig).isNoOp(1080, 1920))

        // Horizon roll defaults to +-45 deg clamping and allows wider limit when explicitly enabled
        val track = HorizonRollTrack()
        track.recordSample(0L, 12f)
        track.recordSample(1_000L, 90f)
        assertEquals(45f, track.maxAbsRollDegrees(), 0.01f)
        assertEquals(28.5f, track.rollAtTimeUs(500_000L), 0.01f)
    }

    // --- 2. Meta Edits Core Features, Restyle, Cutouts, Beat Sync, Slip & Mirror ---

    @Test
    fun phase17_legacyProjectJsonDecodesCleanlyWithMetaEditsDefaults() {
        val legacyJson = """
            {
              "id": "proj_old_1",
              "name": "Pre-Meta Edits Project",
              "version": 1,
              "width": 1080,
              "height": 1920,
              "durationUs": 4000000,
              "tracks": [
                {
                  "id": "t_vid",
                  "name": "Video",
                  "type": "VIDEO",
                  "clips": [
                    {
                      "id": "c_vid",
                      "assetId": "a_vid",
                      "label": "Old Clip",
                      "timelineStartUs": 0,
                      "sourceStartUs": 0,
                      "sourceEndUs": 4000000
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val decoded = json.decodeFromString<EditorProject>(legacyJson)
        assertEquals("proj_old_1", decoded.id)
        assertTrue(decoded.links.isEmpty())
        val clip = decoded.tracks.first().clips.first()
        assertFalse(clip.cutout.enabled)
        assertEquals(CutoutMode.NONE, clip.cutout.mode)
        assertEquals(null, clip.restylePresetId)
        assertTrue(clip.beatMarkersUs.isEmpty())
    }

    @Test
    fun phase17_restyleAndCutoutBuildVisualLookAndMedia3VideoEffects() {
        assertEquals(8, RestylePresetCatalog.presets.size)

        RestylePresetCatalog.presets.forEach { preset ->
            val look = HardwarePreviewBuffer.getOrBuildVisualLook(
                effects = emptyList(),
                restylePresetId = preset.id,
                restyleIntensity = 0.85f
            )
            assertNotNull("Expected composeColorFilter or RenderEffect for restyle ${preset.id}", look.composeColorFilter ?: look.renderEffect)

            val clip = sampleClip().copy(
                restylePresetId = preset.id,
                restyleIntensity = 0.85f
            )
            val effects = StudioEffectBuilder.buildClipVideoEffects(clip, 1080, 1920)
            assertTrue("Expected Media3 GL effects for restyle ${preset.id}", effects.isNotEmpty())
        }

        val cutoutSpec = ClipCutoutSpec(
            enabled = true,
            mode = CutoutMode.CHROMA_GREEN,
            sensitivity = 0.65f,
            feather = 0.30f,
            backgroundColorHex = 0xFF7C3AEDL
        )
        val projectAfterCutout = TimelineEngine.updateClipCutout(
            project = sampleProject(),
            trackId = "track_v1",
            clipId = "clip_v1",
            cutout = cutoutSpec
        )
        val updatedClip = projectAfterCutout.tracks.first().clips.first()
        assertEquals(cutoutSpec, updatedClip.cutout)

        val cutoutLook = HardwarePreviewBuffer.getOrBuildVisualLook(
            effects = emptyList(),
            cutout = updatedClip.cutout
        )
        assertNotNull(cutoutLook.composeColorFilter)

        val cutoutEffects = StudioEffectBuilder.buildClipVideoEffects(updatedClip, 1080, 1920)
        assertTrue("Expected Media3 effects for cutout mode", cutoutEffects.isNotEmpty())
    }

    @Test
    fun phase17_slipWindowPreservesTimelineSpanAndMirrorFlipsCleanly() {
        val project = sampleProject(
            clip = sampleClip(timelineStartUs = 1_500_000L, sourceStartUs = 2_000_000L, sourceEndUs = 6_000_000L)
        )
        val slipped = TimelineEngine.slipClipSourceWindow(
            project = project,
            trackId = "track_v1",
            clipId = "clip_v1",
            deltaUs = 1_500_000L
        )
        val slippedClip = slipped.tracks.first().clips.first()
        assertEquals(1_500_000L, slippedClip.timelineStartUs)
        assertEquals(3_500_000L, slippedClip.sourceStartUs)
        assertEquals(7_500_000L, slippedClip.sourceEndUs)
        assertEquals(4_000_000L, TimelineEngine.clipDurationUs(slippedClip))

        // Clamp against asset end (10s) without shrinking rendered clip duration
        val clampedEnd = TimelineEngine.slipClipSourceWindow(
            project = slipped,
            trackId = "track_v1",
            clipId = "clip_v1",
            deltaUs = 9_000_000L
        ).tracks.first().clips.first()
        assertEquals(6_000_000L, clampedEnd.sourceStartUs)
        assertEquals(10_000_000L, clampedEnd.sourceEndUs)

        val mirroredH = TimelineEngine.toggleClipMirror(slipped, "track_v1", "clip_v1", horizontal = true)
        assertTrue(mirroredH.tracks.first().clips.first().transform.flipHorizontal)
        val mirroredBoth = TimelineEngine.toggleClipMirror(mirroredH, "track_v1", "clip_v1", horizontal = false)
        assertTrue(mirroredBoth.tracks.first().clips.first().transform.flipVertical)
    }

    @Test
    fun phase17_beatDetectionAndDsp150PercentGainWorkDeterministically() {
        val peaks = List(64) { idx -> if (idx % 8 == 0) 0.95f else 0.18f }
        val beats = AudioExtractionManager.detectBeatMarkersUs(
            peaks = peaks,
            durationUs = 8_000_000L,
            sensitivity = 0.55f
        )
        assertTrue("Expected at least 3 beats from periodic peaks, found ${beats.size}", beats.size >= 3)
        assertTrue(beats.zipWithNext().all { (a, b) -> b > a })

        val updated = TimelineEngine.updateClipBeatMarkers(sampleProject(), "track_v1", "clip_v1", beats)
        assertEquals(beats, updated.tracks.first().clips.first().beatMarkersUs)

        // Verify 150% volume boost in SpeechNoiseCleanDsp cleanly increases RMS without NaN
        val boostSpec = AudioEnhancementSpec(
            volume = 1.5f,
            noiseCleanEnabled = false,
            normalizeEnabled = false,
            compressionAmount = 0f
        )
        val unityDsp = SpeechNoiseCleanDsp(sampleRateHz = 48_000, channelCount = 1, spec = boostSpec.copy(volume = 1.0f))
        val boostDsp = SpeechNoiseCleanDsp(sampleRateHz = 48_000, channelCount = 1, spec = boostSpec)
        val unityBuf = FloatArray(1024) { 0.25f }
        val boostBuf = FloatArray(1024) { 0.25f }
        unityDsp.processInterleavedInPlace(unityBuf)
        boostDsp.processInterleavedInPlace(boostBuf)

        val unityRms = sqrt(unityBuf.map { it * it }.average().toFloat())
        val boostRms = sqrt(boostBuf.map { it * it }.average().toFloat())
        assertTrue("Expected 150% volume RMS ($boostRms) > 100% RMS ($unityRms)", boostRms > unityRms * 1.35f)
        assertTrue(boostBuf.all { it.isFinite() })
    }

    @Test
    fun phase17_contextualDockIncludesMetaEditsToolsInExpectedOrder() {
        val global = StudioContextualTools.resolveTools(selectedTrackType = null, forceGlobalTools = false)
        assertTrue(StudioToolOption.LINKS in global)
        assertTrue(StudioToolOption.CUTOUTS in global)
        assertTrue(StudioToolOption.RESTYLE in global)

        val videoTools = StudioContextualTools.resolveTools(selectedTrackType = TrackType.VIDEO, forceGlobalTools = false)
        assertTrue(StudioToolOption.CUTOUTS in videoTools)
        assertTrue(StudioToolOption.RESTYLE in videoTools)
        assertTrue(StudioToolOption.CUT in videoTools)
    }

    // --- 3. Compose UI & Multi-Touch Canvas Verification ---

    @Test
    fun phase17_canvasMultiTouchPinchRotateAndDragUpdatesTransformWithoutReset() {
        var latestTransform = TransformSpec()
        var savedCommitCount = 0

        val project = sampleProject(
            links = listOf(
                ProjectLinkSpec(
                    id = "link_pin_1",
                    title = "@kimo_studio",
                    type = ProjectLinkType.REEL_COLLAB,
                    showOnCanvas = true
                )
            )
        )

        composeRule.setContent {
            KimoTheme {
                Box(modifier = Modifier.size(360.dp, 640.dp)) {
                    StudioInteractiveCanvas(
                        project = project,
                        player = null,
                        hasPlayableComposition = false,
                        playheadUs = 0L,
                        activeAsset = project.assets.first(),
                        selectedTrackId = "track_v1",
                        selectedClipId = "clip_v1",
                        activeSubtitleCue = null,
                        subtitleDisplayMode = SubtitleDisplayMode.ORIGINAL,
                        thumbnailsByAssetId = emptyMap(),
                        hapticsEnabled = false,
                        onSelectClip = { _, _ -> },
                        onBeginTransformEdit = {},
                        onUpdateTransform = { transform, saveNow ->
                            latestTransform = transform
                            if (saveNow) savedCommitCount++
                        },
                        onResetTransform = { latestTransform = TransformSpec() },
                        onDeleteAsset = { _, _ -> }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Pinned link pill displays directly on video canvas
        composeRule.onNodeWithTag("canvas_link_pill_link_pin_1").assertIsDisplayed()

        // Two-finger pinch zoom + twist rotate + drag on video canvas
        composeRule.onNodeWithTag("studio_interactive_canvas").performTouchInput {
            val c = center
            down(0, c + Offset(-40f, 0f))
            down(1, c + Offset(40f, 0f))
            // Expand distance (pinch out) + twist fingers ~30deg + pan slightly
            moveBy(0, Offset(-40f, -30f))
            moveBy(1, Offset(50f, 35f))
            moveBy(0, Offset(-20f, -20f))
            moveBy(1, Offset(25f, 25f))
            up(0)
            up(1)
        }
        composeRule.waitForIdle()

        assertTrue("Expected commit on pointer release", savedCommitCount >= 1)
        assertTrue("Expected scaleX > 1.05 after pinch out, was ${latestTransform.scaleX}", latestTransform.scaleX > 1.05f)
        assertTrue("Expected non-zero rotation after 2-finger twist, was ${latestTransform.rotationDegrees}", abs(latestTransform.rotationDegrees) > 3f)
    }

    @Test
    fun phase17_dockExposesMetaEditsToolsAndDispatchesClick() {
        var clickedTool: StudioToolOption? = null
        composeRule.setContent {
            KimoTheme {
                Box(modifier = Modifier.size(400.dp, 720.dp)) {
                    StudioContextualBottomBar(
                        tools = StudioContextualTools.resolveTools(null, forceGlobalTools = false),
                        activeTool = null,
                        selectedTrackType = null,
                        forceGlobalTools = false,
                        hapticsEnabled = false,
                        onToggleGlobalTools = {},
                        onSelectTool = { clickedTool = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dock_tool_links").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(StudioToolOption.LINKS, clickedTool)
    }

    @Test
    fun phase17_linksPanelCreatesProjectLinkOnSubmit() {
        var createdLink: ProjectLinkSpec? = null
        composeRule.setContent {
            KimoTheme {
                StudioLinksPanel(
                    links = emptyList(),
                    hapticsEnabled = false,
                    onSaveLink = { createdLink = it },
                    onTogglePin = {},
                    onRemoveLink = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("links_title_input").performTextInput("Kimo Link")
        composeRule.onNodeWithTag("links_add_button").performClick()
        composeRule.waitForIdle()
        assertEquals("Kimo Link", createdLink?.title)
    }

    @Test
    fun phase17_cutoutsPanelSelectsManualBrushMode() {
        var updatedCutout: ClipCutoutSpec? = null
        val clip = sampleClip()
        composeRule.setContent {
            KimoTheme {
                StudioCutoutsPanel(
                    clip = clip,
                    hapticsEnabled = false,
                    onUpdateCutout = { updatedCutout = it }
                )
            }
        }
        composeRule.waitForIdle()
        // Simplified 2-mode selector: [AUTO_SUBJECT (0), MANUAL_BRUSH (1)]
        composeRule.onNodeWithTag("cutouts_mode_1").performClick()
        composeRule.waitForIdle()
        assertTrue(updatedCutout?.enabled == true)
        assertEquals(CutoutMode.MANUAL_BRUSH, updatedCutout?.mode)
    }

    @Test
    fun phase17_restylePanelAppliesCyberAnimePreset() {
        var updatedRestyleId: String? = null
        val clip = sampleClip()
        composeRule.setContent {
            KimoTheme {
                StudioRestylePanel(
                    clip = clip,
                    previewModel = null,
                    hapticsEnabled = false,
                    onUpdateRestyle = { id, _ -> updatedRestyleId = id }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("restyle_preset_cyber_anime").performClick()
        composeRule.waitForIdle()
        assertEquals("cyber_anime", updatedRestyleId)
    }

    @Test
    fun phase17_timelineResizeHandleExpandsCollapsesAndChevronRemoved() {
        var committedFraction = 0.46f
        val project = sampleProject()
        composeRule.setContent {
            KimoTheme {
                val fractionState = remember { mutableFloatStateOf(0.46f) }
                Column(modifier = Modifier.size(360.dp, 640.dp)) {
                    StudioInteractiveCanvas(
                        project = project,
                        player = null,
                        hasPlayableComposition = false,
                        playheadUs = 0L,
                        activeAsset = project.assets.first(),
                        selectedTrackId = null,
                        selectedClipId = null,
                        activeSubtitleCue = null,
                        subtitleDisplayMode = SubtitleDisplayMode.ORIGINAL,
                        thumbnailsByAssetId = emptyMap(),
                        hapticsEnabled = false,
                        onSelectClip = { _, _ -> },
                        onBeginTransformEdit = {},
                        onUpdateTransform = { _, _ -> },
                        onResetTransform = {},
                        onDeleteAsset = { _, _ -> },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                    StudioTransportBar(
                        isPlaying = false,
                        canUndo = false,
                        canRedo = false,
                        isFullscreenPreview = false,
                        showMoreMenu = false,
                        hapticsEnabled = false,
                        playheadUs = 0L,
                        totalDurationUs = 10_000_000L,
                        onUndo = {},
                        onRedo = {},
                        onPrevClip = {},
                        onTogglePlayPause = {},
                        onNextClip = {},
                        onToggleFullscreen = {},
                        onSetShowMoreMenu = {},
                        onAddMediaInline = {},
                        onStackMediaLayer = {},
                        onOpenAiAnalyze = {},
                        onOpenSubtitles = {},
                        onOpenBrandKit = {},
                        workspaceHeightPx = 640f,
                        timelineHeightFraction = fractionState.floatValue,
                        onTimelineHeightFractionChange = { fractionState.floatValue = it },
                        onCommitTimelineHeightFraction = { committedFraction = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Ensure separate preview-collapse chevron toggle and old handle bar were cleanly removed
        composeRule.onNodeWithTag("studio_toggle_preview_collapse_button").assertDoesNotExist()
        composeRule.onNodeWithTag("studio_timeline_resize_handle").assertDoesNotExist()
        composeRule.onNodeWithTag("studio_video_timeline_divider").assertIsDisplayed()

        // Drag upward -> timeline expands (> 0.46f)
        composeRule.onNodeWithTag("studio_video_timeline_divider").performTouchInput {
            down(center)
            moveBy(Offset(0f, -150f))
            up()
        }
        composeRule.waitForIdle()
        assertTrue("Expected upward drag to expand timeline fraction, got $committedFraction", committedFraction > 0.55f)

        // Drag downward -> timeline collapses (< 0.46f)
        composeRule.onNodeWithTag("studio_video_timeline_divider").performTouchInput {
            down(center)
            moveBy(Offset(0f, 300f))
            up()
        }
        composeRule.waitForIdle()
        assertTrue("Expected downward drag to collapse timeline fraction, got $committedFraction", committedFraction < 0.40f)

        // Double-tap -> resets smoothly to 0.46f
        composeRule.onNodeWithTag("studio_video_timeline_divider").performTouchInput {
            doubleClick(center)
        }
        composeRule.waitForIdle()
        assertEquals(0.46f, committedFraction, 0.001f)
    }
}
