package com.kimo

import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.CanvasBackgroundMode
import com.kimo.core.model.CursorHighlightStyle
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.ScreenDemoSpec
import com.kimo.core.model.ScreenDemoTapEvent
import com.kimo.core.model.ScreenDemoWallpaperPreset
import com.kimo.core.model.ScreenDemoZoomRegion
import com.kimo.core.model.TrackType
import com.kimo.core.motion.MotionPresetEngine
import com.kimo.core.motion.MotionTemplateCatalog
import com.kimo.core.screendemo.ScreenDemoEngine
import com.kimo.features.studio.StudioContextualTools
import com.kimo.features.studio.StudioToolOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenDemoAndTemplateEditabilityTest {

    @Test
    fun screenDemoEngine_evaluatesSmoothAutoZoomClampedPanAndMotionBlur() {
        val region = ScreenDemoZoomRegion(
            id = "z1",
            startUs = 1_000_000L,
            endUs = 4_000_000L,
            scale = 2.0f,
            focusX = 0.85f,
            focusY = 0.25f,
            easeInMs = 500L,
            easeOutMs = 500L
        )
        val tap = ScreenDemoTapEvent(
            id = "t1",
            timeUs = 1_400_000L,
            x = 0.85f,
            y = 0.25f,
            durationMs = 700L
        )
        val spec = ScreenDemoSpec(
            enabled = true,
            wallpaperPreset = ScreenDemoWallpaperPreset.AURORA_MIST,
            paddingFraction = 0.09f,
            cornerRadiusDp = 22f,
            motionBlurStrength = 0.8f,
            cursorEnabled = true,
            cursorStyle = CursorHighlightStyle.RING_AND_CURSOR,
            zoomRegions = listOf(region),
            tapEvents = listOf(tap)
        )

        // Before zoom region starts: identity scale
        val before = ScreenDemoEngine.evaluateAt(spec, 400_000L)
        assertTrue(before.active)
        assertEquals(1.0f, before.scale, 0.001f)
        assertEquals(0f, before.motionBlurDp, 0.001f)

        // Mid ease-in: motion blur rises cleanly & scale transitions smoothly
        val easingIn = ScreenDemoEngine.evaluateAt(spec, 1_250_000L)
        assertTrue("Expected scale > 1.0 during ease-in", easingIn.scale > 1.1f)
        assertTrue("Expected non-zero velocity motion blur during zoom ramp", easingIn.motionBlurDp > 0.2f)

        // Peak zoom + tap ripple active
        val peak = ScreenDemoEngine.evaluateAt(spec, 1_550_000L)
        assertEquals(2.0f, peak.scale, 0.02f)
        assertTrue("Expected active tap ripple right after tap event", peak.activeRipples.isNotEmpty())
        assertTrue("Expected cursor visible when waypoints exist", peak.cursorVisible)
        // Clamped translation never exceeds (scale - 1) * 0.5
        val maxShift = (peak.scale - 1f) * 0.5f
        assertTrue(kotlin.math.abs(peak.translateXFraction) <= maxShift + 0.001f)
        assertTrue(kotlin.math.abs(peak.translateYFraction) <= maxShift + 0.001f)
    }

    @Test
    fun screenDemoEngine_generatesAutoZoomRegionsForRecordingDuration() {
        val (regions, taps) = ScreenDemoEngine.generateAutoZoomRegions(durationUs = 16_000_000L)
        assertEquals(3, regions.size)
        assertEquals(3, taps.size)
        regions.zipWithNext().forEach { (a, b) ->
            assertTrue("Zoom regions should not overlap", a.endUs <= b.startUs)
        }
    }

    @Test
    fun templatesCatalog_providesRichCoverageAcrossAllRequestedAspectRatios() {
        val ratio16x9 = MotionTemplateCatalog.filterTemplates("All", "", AspectRatioPreset.LANDSCAPE_16_9)
        val ratio1x1 = MotionTemplateCatalog.filterTemplates("All", "", AspectRatioPreset.SQUARE_1_1)
        val ratio4x3 = MotionTemplateCatalog.filterTemplates("All", "", AspectRatioPreset.LANDSCAPE_4_3)
        val ratio3x4 = MotionTemplateCatalog.filterTemplates("All", "", AspectRatioPreset.PORTRAIT_3_4)

        assertTrue("Expected >= 10 templates for 16:9, got ${ratio16x9.size}", ratio16x9.size >= 10)
        assertTrue("Expected >= 10 templates for 1:1, got ${ratio1x1.size}", ratio1x1.size >= 10)
        assertTrue("Expected >= 8 templates for 4:3, got ${ratio4x3.size}", ratio4x3.size >= 8)
        assertTrue("Expected >= 8 templates for 3:4, got ${ratio3x4.size}", ratio3x4.size >= 8)
    }

    @Test
    fun hydrateTemplateProject_unlocksTracksSeedsTextSubtitlesBackgroundAndAspect() {
        val template16x9 = MotionTemplateCatalog.filterTemplates("All", "", AspectRatioPreset.LANDSCAPE_16_9).first()
        val videoClip = EditorClip(
            id = "clip_v1",
            assetId = "asset_v1",
            label = "Screen Rec",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 6_000_000L
        )
        // Simulate a base project with locked empty text track & only video + black bg
        val rawProject = EditorProject(
            id = "proj_test",
            name = "Template Test",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            tracks = listOf(
                EditorTrack(id = "t_vid", name = "Video", type = TrackType.VIDEO, clips = listOf(videoClip), visible = false, locked = true),
                EditorTrack(id = "t_txt", name = "Text", type = TrackType.TEXT, clips = emptyList(), visible = false, locked = true)
            ),
            durationUs = 6_000_000L
        )

        val hydrated = MotionPresetEngine.hydrateTemplateProject(rawProject, template16x9)

        assertEquals(AspectRatioPreset.LANDSCAPE_16_9, hydrated.aspectRatio)
        assertEquals(1920, hydrated.width)
        assertEquals(1080, hydrated.height)
        assertTrue("All tracks must be unlocked & visible", hydrated.tracks.all { !it.locked && it.visible })
        val textTrack = hydrated.tracks.firstOrNull { it.type == TrackType.TEXT }
        assertNotNull(textTrack)
        assertTrue("Template text track should be seeded", textTrack!!.clips.isNotEmpty())
        val subTrack = hydrated.tracks.firstOrNull { it.type == TrackType.SUBTITLE }
        assertNotNull("Missing subtitle track should be auto-created", subTrack)
        assertTrue("Template subtitles should be seeded & editable", hydrated.subtitles.isNotEmpty())
        assertTrue("Subtitle track should have clips", subTrack!!.clips.isNotEmpty())
        assertEquals(CanvasBackgroundMode.GRADIENT, hydrated.canvasBackground.mode)
        assertFalse(hydrated.tracks.first { it.type == TrackType.VIDEO }.clips.first().keyframes.isEmpty())
    }

    @Test
    fun contextualTools_keepTextSubtitlesFormatMotionAndScreenDemoAccessibleOnVideoTrack() {
        val tools = StudioContextualTools.resolveTools(TrackType.VIDEO, forceGlobalTools = false, simpleMode = false)
        assertTrue(StudioToolOption.EDIT_TEXT in tools)
        assertTrue(StudioToolOption.SUBTITLES in tools)
        assertTrue(StudioToolOption.FORMAT in tools)
        assertTrue(StudioToolOption.MOTION in tools)
        assertTrue(StudioToolOption.SCREEN_DEMO in tools)
    }

    @Test
    fun stackedTemplateCarousel_resizesCardDimensionsForEveryAspectRatio() {
        val stageW = 380f
        val stageH = 390f
        val ratios = listOf(
            AspectRatioPreset.PORTRAIT_9_16,
            AspectRatioPreset.PORTRAIT_3_4,
            AspectRatioPreset.SQUARE_1_1,
            AspectRatioPreset.LANDSCAPE_4_3,
            AspectRatioPreset.LANDSCAPE_16_9
        )
        val dims = ratios.associateWith { preset ->
            val ratio = com.kimo.features.templates.aspectRatioFloatFor(preset)
            com.kimo.features.templates.resolveStackedCardDimensions(stageW, stageH, ratio)
        }

        // Every ratio stays within stage bounds and matches its exact aspect ratio
        dims.forEach { (preset, d) ->
            val expected = preset.width.toFloat() / preset.height.toFloat()
            assertEquals("Aspect ratio mismatch for ${preset.label}", expected, d.widthDp / d.heightDp, 0.02f)
            assertTrue("Width exceeded stage for ${preset.label}", d.widthDp <= stageW)
            assertTrue("Height exceeded stage for ${preset.label}", d.heightDp <= stageH)
        }

        // Portrait 9:16 is narrower & taller than 16:9 landscape; 1:1 is square; 4:3 sits between 1:1 and 16:9
        val d9x16 = dims.getValue(AspectRatioPreset.PORTRAIT_9_16)
        val d3x4 = dims.getValue(AspectRatioPreset.PORTRAIT_3_4)
        val d1x1 = dims.getValue(AspectRatioPreset.SQUARE_1_1)
        val d4x3 = dims.getValue(AspectRatioPreset.LANDSCAPE_4_3)
        val d16x9 = dims.getValue(AspectRatioPreset.LANDSCAPE_16_9)

        assertTrue(d9x16.widthDp < d3x4.widthDp)
        assertTrue(d3x4.widthDp < d1x1.widthDp)
        assertEquals(d1x1.widthDp, d1x1.heightDp, 0.5f)
        assertTrue(d4x3.heightDp < d1x1.heightDp)
        assertTrue(d16x9.heightDp < d4x3.heightDp)
    }

    @Test
    fun canvasHitTest_prioritizesCaptionsTextOverlaysAndDepthTitleOverBackgroundVideo() {
        val videoLayer = com.kimo.features.studio.CanvasLayerClip(
            trackId = "t_video",
            trackType = TrackType.VIDEO,
            clip = EditorClip(id = "c_video", assetId = "a1", label = "Main Video", timelineStartUs = 0L, sourceStartUs = 0L, sourceEndUs = 5_000_000L),
            asset = null
        )
        val textLayer = com.kimo.features.studio.CanvasLayerClip(
            trackId = "t_text",
            trackType = TrackType.TEXT,
            clip = EditorClip(id = "c_text", assetId = "text_1", label = "Hero Headline", timelineStartUs = 0L, sourceStartUs = 0L, sourceEndUs = 5_000_000L),
            asset = null
        )
        val overlayLayer = com.kimo.features.studio.CanvasLayerClip(
            trackId = "t_sticker",
            trackType = TrackType.STICKER,
            clip = EditorClip(id = "c_sticker", assetId = "st_1", label = "Spark Sticker", timelineStartUs = 0L, sourceStartUs = 0L, sourceEndUs = 5_000_000L),
            asset = null
        )
        val layersTopToBottom = listOf(
            textLayer to com.kimo.core.model.TransformSpec(translateX = 0f, translateY = 0f),
            overlayLayer to com.kimo.core.model.TransformSpec(translateX = 0.25f, translateY = -0.20f),
            videoLayer to com.kimo.core.model.TransformSpec()
        )
        val subtitleStyle = com.kimo.core.model.SubtitleStyleSpec(
            horizontalPosition = 0.50f,
            verticalPosition = 0.80f,
            fontSizeSp = 18f
        )
        val depthSpec = com.kimo.core.model.DepthTypographySpec(
            enabled = true,
            headline = "KIMO STUDIO",
            horizontalBias = 0.50f,
            verticalBias = 0.24f,
            scaleFactor = 1.0f
        )

        // 1. Touch on caption area must hit SubtitleTarget, never background video
        val hitSub = com.kimo.features.studio.hitTestCanvasTarget(
            pointPx = androidx.compose.ui.geometry.Offset(540f, 1536f),
            canvasWidthPx = 1080f,
            canvasHeightPx = 1920f,
            layersTopToBottom = layersTopToBottom,
            hasActiveSubtitle = true,
            subtitleStyle = subtitleStyle,
            subtitleTrackId = "t_sub",
            subtitleClipId = "c_sub",
            hasActiveDepthTitle = true,
            depthSpec = depthSpec
        )
        assertTrue("Expected SubtitleTarget, got $hitSub", hitSub is com.kimo.features.studio.CanvasInteractiveTarget.SubtitleTarget)

        // 2. Touch on text area must hit TextTarget
        val hitText = com.kimo.features.studio.hitTestCanvasTarget(
            pointPx = androidx.compose.ui.geometry.Offset(540f, 960f),
            canvasWidthPx = 1080f,
            canvasHeightPx = 1920f,
            layersTopToBottom = layersTopToBottom,
            hasActiveSubtitle = true,
            subtitleStyle = subtitleStyle,
            subtitleTrackId = "t_sub",
            subtitleClipId = "c_sub",
            hasActiveDepthTitle = true,
            depthSpec = depthSpec
        )
        assertTrue("Expected TextTarget, got $hitText", hitText is com.kimo.features.studio.CanvasInteractiveTarget.TextTarget)

        // 3. Touch on depth title area must hit DepthTitleTarget
        val hitDepth = com.kimo.features.studio.hitTestCanvasTarget(
            pointPx = androidx.compose.ui.geometry.Offset(540f, 460f),
            canvasWidthPx = 1080f,
            canvasHeightPx = 1920f,
            layersTopToBottom = layersTopToBottom,
            hasActiveSubtitle = true,
            subtitleStyle = subtitleStyle,
            subtitleTrackId = "t_sub",
            subtitleClipId = "c_sub",
            hasActiveDepthTitle = true,
            depthSpec = depthSpec
        )
        assertTrue("Expected DepthTitleTarget, got $hitDepth", hitDepth is com.kimo.features.studio.CanvasInteractiveTarget.DepthTitleTarget)

        // 4. Touch on empty background area falls through to BaseVideoTarget
        val hitBg = com.kimo.features.studio.hitTestCanvasTarget(
            pointPx = androidx.compose.ui.geometry.Offset(40f, 40f),
            canvasWidthPx = 1080f,
            canvasHeightPx = 1920f,
            layersTopToBottom = layersTopToBottom,
            hasActiveSubtitle = true,
            subtitleStyle = subtitleStyle,
            subtitleTrackId = "t_sub",
            subtitleClipId = "c_sub",
            hasActiveDepthTitle = true,
            depthSpec = depthSpec
        )
        assertTrue("Expected BaseVideoTarget, got $hitBg", hitBg is com.kimo.features.studio.CanvasInteractiveTarget.BaseVideoTarget)
    }
}
