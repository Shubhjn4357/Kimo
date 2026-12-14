package com.kimo

import com.kimo.core.model.DepthRevealAnimation
import com.kimo.core.model.DepthTypographySpec
import com.kimo.core.model.TextOverlayMotion
import com.kimo.core.model.TextOverlayStyleSpec
import com.kimo.core.model.TrackType
import com.kimo.core.rendering.SubjectCutoutMaskEngine
import com.kimo.features.studio.StudioContextualTools
import com.kimo.features.studio.StudioGlobalHub
import com.kimo.features.studio.StudioToolOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DepthCutoutAndDedicatedToolsTest {

    @Test
    fun `computeClipSourceTimestampUs maps trimmed and speed-adjusted clip accurately`() {
        // Clip starts at 2.0s on timeline, trimmed from 5.0s in source, playing at 1.5x speed
        val sourceUs = SubjectCutoutMaskEngine.computeClipSourceTimestampUs(
            playheadUs = 4_000_000L,
            clipTimelineStartUs = 2_000_000L,
            clipSourceStartUs = 5_000_000L,
            clipSpeed = 1.5f,
            clipSourceEndUs = 12_000_000L
        )
        // 5.0s + (2.0s * 1.5) = 8.0s
        assertEquals(8_000_000L, sourceUs)

        // Clamps to sourceEndUs when playhead approaches clip end
        val clampedUs = SubjectCutoutMaskEngine.computeClipSourceTimestampUs(
            playheadUs = 15_000_000L,
            clipTimelineStartUs = 2_000_000L,
            clipSourceStartUs = 5_000_000L,
            clipSpeed = 1.5f,
            clipSourceEndUs = 12_000_000L
        )
        assertEquals(12_000_000L, clampedUs)
    }

    @Test
    fun `quantizeTimestampBucketUs aligns live and lookahead buckets identically`() {
        val bucket = SubjectCutoutMaskEngine.DEFAULT_BUCKET_INTERVAL_US
        assertEquals(1_200_000L, SubjectCutoutMaskEngine.quantizeTimestampBucketUs(1_245_000L, bucket))
        assertEquals(1_200_000L, SubjectCutoutMaskEngine.quantizeTimestampBucketUs(1_299_999L, bucket))
        assertEquals(1_300_000L, SubjectCutoutMaskEngine.quantizeTimestampBucketUs(1_300_000L, bucket))
        assertEquals(0L, SubjectCutoutMaskEngine.quantizeTimestampBucketUs(-50_000L, bucket))
    }

    @Test
    fun `dedicated DEPTH_TEXT and CUTOUTS tools are separated across contextual toolbars and hubs`() {
        val globalTools = StudioContextualTools.resolveTools(null, forceGlobalTools = true)
        assertTrue(StudioToolOption.DEPTH_TEXT in globalTools)
        assertTrue(StudioToolOption.CUTOUTS in globalTools)

        val videoTools = StudioContextualTools.resolveTools(TrackType.VIDEO, forceGlobalTools = false)
        assertTrue(StudioToolOption.DEPTH_TEXT in videoTools)
        assertTrue(StudioToolOption.CUTOUTS in videoTools)

        val textTools = StudioContextualTools.resolveTools(TrackType.TEXT, forceGlobalTools = false)
        assertTrue(StudioToolOption.DEPTH_TEXT in textTools)
        assertFalse(StudioToolOption.CUTOUTS in textTools)

        assertTrue(StudioToolOption.DEPTH_TEXT in StudioGlobalHub.TEXT.tools)
        assertFalse(StudioToolOption.CUTOUTS in StudioGlobalHub.TEXT.tools)
        assertTrue(StudioToolOption.CUTOUTS in StudioGlobalHub.ADJUST.tools)
        assertFalse(StudioToolOption.DEPTH_TEXT in StudioGlobalHub.ADJUST.tools)
    }

    @Test
    fun `depth typography and text animation specs expose full customization defaults`() {
        val depth = DepthTypographySpec(
            enabled = true,
            headline = "Studio Flow",
            kicker = "Episode 02",
            revealAnimation = DepthRevealAnimation.SPLIT_HORIZON,
            revealSpeed = 1.4f,
            uppercase = false,
            confidenceThreshold = 0.60f,
            edgeFeather = 0.22f
        )
        assertEquals(1.4f, depth.revealSpeed, 0.001f)
        assertFalse(depth.uppercase)
        assertEquals(0.60f, depth.confidenceThreshold, 0.001f)
        assertEquals(0.22f, depth.edgeFeather, 0.001f)

        val textStyle = TextOverlayStyleSpec(
            motion = TextOverlayMotion.TRACKING_EXPAND,
            motionSpeed = 1.6f,
            motionIntensity = 1.3f,
            loopMotion = true
        )
        assertEquals(TextOverlayMotion.TRACKING_EXPAND, textStyle.motion)
        assertEquals(1.6f, textStyle.motionSpeed, 0.001f)
        assertEquals(1.3f, textStyle.motionIntensity, 0.001f)
        assertTrue(textStyle.loopMotion)
        assertTrue(TextOverlayMotion.SLIDE_LEFT in TextOverlayMotion.entries)
    }
}
