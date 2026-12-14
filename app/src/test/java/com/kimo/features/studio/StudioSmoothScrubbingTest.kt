package com.kimo.features.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioSmoothScrubbingTest {

    @Test
    fun `slow forward scrub stays exact precision without tolerance stall`() {
        val engine = StudioScrubbingEngine()
        engine.begin(initialPlayheadUs = 1_000_000L, nowMs = 1000L)

        // Move forward slowly (~0.8x speed over 25ms -> +20ms)
        val d1 = engine.evaluateScrub(
            targetUs = 1_020_000L,
            sliceIdx = 0,
            offsetMs = 1_020L,
            sliceDurationUs = 20_000_000L,
            nowMs = 1025L
        )
        assertTrue(d1.shouldDispatch)
        assertEquals(ScrubSeekTier.EXACT_PRECISION, d1.tier)
        assertNull(d1.fractionalTolerance)

        // Sub-frame jitter (<8ms) is suppressed
        val jitter = engine.evaluateScrub(
            targetUs = 1_024_000L,
            sliceIdx = 0,
            offsetMs = 1_024L,
            sliceDurationUs = 20_000_000L,
            nowMs = 1030L
        )
        assertFalse(jitter.shouldDispatch)
    }

    @Test
    fun `backward drag switches to responsive tolerance so hardware MediaCodec never freezes on GOP rewind`() {
        val engine = StudioScrubbingEngine()
        engine.begin(initialPlayheadUs = 10_000_000L, nowMs = 1000L)

        // First move forward
        engine.evaluateScrub(
            targetUs = 10_030_000L,
            sliceIdx = 0,
            offsetMs = 10_030L,
            sliceDurationUs = 30_000_000L,
            nowMs = 1020L
        )

        // Now drag backward (~2x speed: -60ms over 30ms)
        val backDecision = engine.evaluateScrub(
            targetUs = 9_970_000L,
            sliceIdx = 0,
            offsetMs = 9_970L,
            sliceDurationUs = 30_000_000L,
            nowMs = 1050L
        )
        assertTrue(backDecision.shouldDispatch)
        assertEquals(ScrubSeekTier.RESPONSIVE_DRAG, backDecision.tier)
        assertNotNull(backDecision.fractionalTolerance)
        assertTrue(backDecision.fractionalTolerance!! in 0.002..0.045)
    }

    @Test
    fun `fast timeline fling escalates to fast fling tier and throttles rapid seeks while preserving idle settle`() {
        val engine = StudioScrubbingEngine()
        engine.begin(initialPlayheadUs = 0L, nowMs = 1000L)

        // First seek at 1020ms: fast jump (+200ms in 20ms -> 10x speed)
        val fast1 = engine.evaluateScrub(
            targetUs = 200_000L,
            sliceIdx = 0,
            offsetMs = 200L,
            sliceDurationUs = 30_000_000L,
            nowMs = 1020L
        )
        assertTrue(fast1.shouldDispatch)
        assertEquals(ScrubSeekTier.FAST_FLING, fast1.tier)
        assertNotNull(fast1.fractionalTolerance)

        // 10ms later -> throttled (under 36ms fast-fling interval) and buffered as pending
        val throttled = engine.evaluateScrub(
            targetUs = 320_000L,
            sliceIdx = 0,
            offsetMs = 320L,
            sliceDurationUs = 30_000_000L,
            nowMs = 1030L
        )
        assertFalse(throttled.shouldDispatch)

        // User pauses finger still for 50ms -> idle flush immediately sharpens exact frame
        val flushed = engine.flushPendingIfIdle(nowMs = 1080L)
        assertNotNull(flushed)
        assertTrue(flushed!!.shouldDispatch)
        assertEquals(ScrubSeekTier.EXACT_PRECISION, flushed.tier)
        assertNull(flushed.fractionalTolerance)
        assertEquals(320L, flushed.targetOffsetMs)
    }

    @Test
    fun `clip boundary crossing dispatches immediately without waiting for throttle window`() {
        val engine = StudioScrubbingEngine()
        engine.begin(initialPlayheadUs = 4_950_000L, nowMs = 1000L)

        val d1 = engine.evaluateScrub(
            targetUs = 4_980_000L,
            sliceIdx = 0,
            offsetMs = 4_980L,
            sliceDurationUs = 5_000_000L,
            nowMs = 1020L
        )
        assertTrue(d1.shouldDispatch)

        // Only 5ms later, playhead crosses from slice 0 into slice 1 -> MUST dispatch immediately!
        val cross = engine.evaluateScrub(
            targetUs = 5_040_000L,
            sliceIdx = 1,
            offsetMs = 40L,
            sliceDurationUs = 8_000_000L,
            nowMs = 1025L
        )
        assertTrue(cross.shouldDispatch)
        assertTrue(cross.isSliceBoundaryCross)
        assertEquals(1, cross.targetSliceIdx)
        assertEquals(40L, cross.targetOffsetMs)
    }

    @Test
    fun `endScrubbing skips redundant settle seek when already exact at target and issues exact seek after fast fling`() {
        val engine = StudioScrubbingEngine()
        engine.begin(initialPlayheadUs = 1_000_000L, nowMs = 1000L)
        engine.evaluateScrub(
            targetUs = 1_020_000L,
            sliceIdx = 0,
            offsetMs = 1_020L,
            sliceDurationUs = 15_000_000L,
            nowMs = 1025L
        )
        // Finger lifts right at 1025ms (within 16ms of exact rendered frame) -> no redundant seek jump
        assertFalse(engine.endAndNeedsFinalExactSeek(finalSliceIdx = 0, finalOffsetMs = 1_025L))

        // Now perform a fast fling -> finger lift MUST issue one exact settle seek
        engine.begin(initialPlayheadUs = 1_000_000L, nowMs = 2000L)
        engine.evaluateScrub(
            targetUs = 4_000_000L,
            sliceIdx = 0,
            offsetMs = 4_000L,
            sliceDurationUs = 15_000_000L,
            nowMs = 2020L
        )
        assertTrue(engine.endAndNeedsFinalExactSeek(finalSliceIdx = 0, finalOffsetMs = 4_000L))
    }

    @Test
    fun `timeline programmatic scroll lock never fights active filmstrip scroll or echoes finger lift`() {
        // Active filmstrip scroll -> MUST NOT programmatically scrollTo
        assertFalse(
            shouldProgrammaticallyLockTimelineScroll(
                hasActiveClipDrag = false,
                isClipTrimming = false,
                isFilmstripScrolling = true,
                isScrollInProgress = false,
                isPlaying = false,
                isPlayheadScrubbing = false,
                isHoldPrecisionExpanded = false,
                isFramePrecisionExpanded = false,
                isExpandingOrCollapsing = false,
                anchorPlayheadUs = 3_500_000L,
                lastFilmstripEmittedUs = 3_500_000L
            )
        )

        // Right after finger lift (isFilmstripScrolling just became false, playhead came from filmstrip) -> MUST NOT snap back!
        assertFalse(
            shouldProgrammaticallyLockTimelineScroll(
                hasActiveClipDrag = false,
                isClipTrimming = false,
                isFilmstripScrolling = false,
                isScrollInProgress = false,
                isPlaying = false,
                isPlayheadScrubbing = false,
                isHoldPrecisionExpanded = false,
                isFramePrecisionExpanded = false,
                isExpandingOrCollapsing = false,
                anchorPlayheadUs = 3_500_000L,
                lastFilmstripEmittedUs = 3_500_000L
            )
        )

        // External seek (e.g., beat jump / next clip button changes playhead to 8_000_000L) -> MUST lock scroll!
        assertTrue(
            shouldProgrammaticallyLockTimelineScroll(
                hasActiveClipDrag = false,
                isClipTrimming = false,
                isFilmstripScrolling = false,
                isScrollInProgress = false,
                isPlaying = false,
                isPlayheadScrubbing = false,
                isHoldPrecisionExpanded = false,
                isFramePrecisionExpanded = false,
                isExpandingOrCollapsing = false,
                anchorPlayheadUs = 8_000_000L,
                lastFilmstripEmittedUs = 3_500_000L
            )
        )

        // Active playback -> MUST lock scroll to moving playhead
        assertTrue(
            shouldProgrammaticallyLockTimelineScroll(
                hasActiveClipDrag = false,
                isClipTrimming = false,
                isFilmstripScrolling = false,
                isScrollInProgress = false,
                isPlaying = true,
                isPlayheadScrubbing = false,
                isHoldPrecisionExpanded = false,
                isFramePrecisionExpanded = false,
                isExpandingOrCollapsing = false,
                anchorPlayheadUs = 3_500_000L,
                lastFilmstripEmittedUs = 3_500_000L
            )
        )
    }
}
