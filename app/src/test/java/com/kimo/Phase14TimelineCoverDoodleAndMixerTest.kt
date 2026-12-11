package com.kimo

import com.kimo.core.model.DoodleAnimationType
import com.kimo.core.model.DoodleBrushStyle
import com.kimo.core.model.DoodleLayerSpec
import com.kimo.core.model.DoodlePoint
import com.kimo.core.model.DoodleStrokeSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.TrackType
import com.kimo.features.studio.StudioContextualTools
import com.kimo.features.studio.StudioDoodleEngine
import com.kimo.features.studio.StudioToolOption
import com.kimo.features.studio.computePrecisionExpandedPxPerSecDp
import com.kimo.features.studio.formatTimelineFrameClock
import com.kimo.features.studio.frameDurationUsForFps
import com.kimo.features.studio.playheadUsToScrollPx
import com.kimo.features.studio.scrollPxToPlayheadUs
import com.kimo.features.studio.snapUsToFrame
import com.kimo.features.studio.stepFramesUs
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase14TimelineCoverDoodleAndMixerTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun centeredPlayheadScrollMathRoundTripsAccurately() {
        val pxPerSec = 96f
        val totalDurationUs = 30_000_000L

        val startPx = playheadUsToScrollPx(0L, pxPerSec)
        assertEquals(0, startPx)

        val midUs = 12_500_000L
        val midPx = playheadUsToScrollPx(midUs, pxPerSec)
        assertEquals(1200, midPx)

        val roundTrippedUs = scrollPxToPlayheadUs(midPx, pxPerSec, totalDurationUs)
        assertEquals(midUs, roundTrippedUs)

        // Clamping beyond end duration stays cleanly bounded
        val clampedEnd = scrollPxToPlayheadUs(999_999, pxPerSec, totalDurationUs)
        assertEquals(totalDurationUs, clampedEnd)
    }

    @Test
    fun framePrecisionExpansionMathStepsAccurately() {
        val totalUs = 10_000_000L
        assertEquals(33_333L, frameDurationUsForFps(30))
        assertEquals(16_667L, frameDurationUsForFps(60))

        // Snapping rounds cleanly to nearest frame boundary
        val snapped30 = snapUsToFrame(1_015_000L, frameRate = 30, totalDurationUs = totalUs)
        assertEquals(30L * 33_333L, snapped30)

        // Stepping +1 and -1 frame advances/rewinds strictly by 1 frame duration
        val plusOne = stepFramesUs(anchorUs = snapped30, deltaFrames = 1, frameRate = 30, totalDurationUs = totalUs)
        val minusOne = stepFramesUs(anchorUs = snapped30, deltaFrames = -1, frameRate = 30, totalDurationUs = totalUs)
        assertEquals(31L * 33_333L, plusOne)
        assertEquals(29L * 33_333L, minusOne)

        // Boundary clamping at 0 and totalDurationUs
        assertEquals(0L, stepFramesUs(anchorUs = 0L, deltaFrames = -5, frameRate = 30, totalDurationUs = totalUs))
        assertEquals(totalUs, stepFramesUs(anchorUs = totalUs, deltaFrames = 10, frameRate = 30, totalDurationUs = totalUs))

        // Expanded density spreads frames wide enough for tactile single-frame scrubbing
        assertTrue(computePrecisionExpandedPxPerSecDp(30) >= 360f)
        assertTrue(computePrecisionExpandedPxPerSecDp(60) >= 480f)

        // Frame clock displays exact MM:SS · Fxx format
        assertEquals("00:01 · F05", formatTimelineFrameClock(1_000_000L + 5L * 33_333L, frameRate = 30))
    }

    @Test
    fun doodleEngineEvaluatesAllNineAnimationsDeterministically() {
        val samplePoints = listOf(
            DoodlePoint(0.1f, 0.2f),
            DoodlePoint(0.4f, 0.5f),
            DoodlePoint(0.8f, 0.3f)
        )
        assertEquals(44, DoodleAnimationType.entries.size)
        assertEquals(7, DoodleBrushStyle.entries.size)

        DoodleAnimationType.entries.forEach { anim ->
            val window = StudioDoodleEngine.evaluateAnimationWindow(
                animation = anim,
                localUs = 600_000L,
                clipDurationUs = 3_000_000L,
                speed = 1.0f,
                loopAnimation = true,
                isPausedAtZero = false
            )
            assertTrue("startFraction valid for $anim", window.startFraction in 0f..1f)
            assertTrue("endFraction valid for $anim", window.endFraction in window.startFraction..1f)
            assertTrue("scaleFactor positive for $anim", window.scaleFactor > 0f)
            assertTrue("alpha valid for $anim", window.alphaMultiplier in 0f..1f)
        }

        // Progressive Draw-On grows monotonically from 0.2s to 1.0s
        val earlyDraw = StudioDoodleEngine.evaluateAnimationWindow(
            animation = DoodleAnimationType.DRAW_ON,
            localUs = 200_000L,
            clipDurationUs = 3_000_000L,
            speed = 1.0f,
            loopAnimation = false
        )
        val lateDraw = StudioDoodleEngine.evaluateAnimationWindow(
            animation = DoodleAnimationType.DRAW_ON,
            localUs = 1_100_000L,
            clipDurationUs = 3_000_000L,
            speed = 1.0f,
            loopAnimation = false
        )
        assertTrue(lateDraw.endFraction > earlyDraw.endFraction)

        // Stroke slicer & simplifier maintain valid normalized geometry
        val sliced = StudioDoodleEngine.sliceStrokePoints(samplePoints, 0f, 0.5f, boilStep = 2)
        assertTrue(sliced.size >= 2)
        assertTrue(sliced.all { it.x in 0f..1f && it.y in 0f..1f })
    }

    @Test
    fun doodleClipAndCoverStudioMetadataSerializeCleanly() {
        val doodle = DoodleLayerSpec(
            strokes = listOf(
                DoodleStrokeSpec(
                    id = "s1",
                    points = listOf(DoodlePoint(0.15f, 0.25f), DoodlePoint(0.65f, 0.75f)),
                    colorHex = 0xFFFF3B5CL,
                    strokeWidthNorm = 0.02f,
                    brushStyle = DoodleBrushStyle.NEON,
                    opacity = 0.95f
                )
            ),
            animation = DoodleAnimationType.SPARKLE_TRAIL,
            animationSpeed = 1.4f,
            loopAnimation = true
        )
        val clip = EditorClip(
            id = "clip_doodle_1",
            assetId = "doodle_inline_1",
            label = "Doodle • Sparkle Tip",
            timelineStartUs = 1_000_000L,
            sourceStartUs = 0L,
            sourceEndUs = 4_000_000L,
            doodleSpec = doodle
        )
        val project = EditorProject(
            id = "proj_p14",
            name = "Phase 14 Check",
            coverTitle = "Behind the Scenes",
            coverStyleId = "pill",
            coverAccentColorHex = 0xFFFFD60AL,
            coverFrameUs = 2_400_000L
        )

        val decodedClip = json.decodeFromString<EditorClip>(json.encodeToString(clip))
        assertNotNull(decodedClip.doodleSpec)
        assertEquals(DoodleAnimationType.SPARKLE_TRAIL, decodedClip.doodleSpec?.animation)
        assertEquals(DoodleBrushStyle.NEON, decodedClip.doodleSpec?.strokes?.first()?.brushStyle)
        assertEquals(2, decodedClip.doodleSpec?.strokes?.first()?.points?.size)

        val decodedProject = json.decodeFromString<EditorProject>(json.encodeToString(project))
        assertEquals("Behind the Scenes", decodedProject.coverTitle)
        assertEquals("pill", decodedProject.coverStyleId)
        assertEquals(0xFFFFD60AL, decodedProject.coverAccentColorHex)
        assertEquals(2_400_000L, decodedProject.coverFrameUs)
    }

    @Test
    fun globalStudioDockExposesDoodlesProminently() {
        val globalTools = StudioContextualTools.resolveTools(selectedTrackType = null, forceGlobalTools = false)
        assertTrue(StudioToolOption.DOODLES in globalTools)

        val videoTools = StudioContextualTools.resolveTools(selectedTrackType = TrackType.VIDEO, forceGlobalTools = false)
        assertTrue(StudioToolOption.DOODLES in videoTools)
    }
}
