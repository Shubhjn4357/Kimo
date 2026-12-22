package com.kimo

import com.kimo.core.audio.MulticamSwitchEvent
import com.kimo.core.audio.MulticamSyncEngine
import com.kimo.core.color.ColorMatchEngine
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.TrackType
import com.kimo.features.studio.StudioContextualTools
import com.kimo.features.studio.StudioDockHierarchy
import com.kimo.features.studio.StudioToolOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorUpgradesVerificationTest {

    @Test
    fun `CUT tool is always first for every track type so Split and Cut never hide`() {
        for (trackType in TrackType.entries) {
            val primary = StudioDockHierarchy.resolvePrimaryClipTools(trackType, simpleMode = false)
            assertEquals(
                "Expected CUT first in StudioDockHierarchy for $trackType",
                StudioToolOption.CUT,
                primary.first()
            )
            val contextual = StudioContextualTools.resolveTools(
                selectedTrackType = trackType,
                forceGlobalTools = false,
                simpleMode = false
            )
            assertEquals(
                "Expected CUT first in StudioContextualTools for $trackType",
                StudioToolOption.CUT,
                contextual.first()
            )
        }
    }

    @Test
    fun `ColorMatchEngine shifts dark cool clip toward bright warm reference`() {
        // Dark cool pixels: R=40, G=50, B=90
        val darkCool = IntArray(64) { (0xFF shl 24) or (40 shl 16) or (50 shl 8) or 90 }
        // Bright warm saturated pixels: R=210, G=160, B=80
        val brightWarm = IntArray(64) { (0xFF shl 24) or (210 shl 16) or (160 shl 8) or 80 }

        val srcStats = ColorMatchEngine.computeFrameColorStats(darkCool)
        val refStats = ColorMatchEngine.computeFrameColorStats(brightWarm)
        val matched = ColorMatchEngine.computeColorMatchGrade(srcStats, refStats)

        assertTrue("Expected enabled matched grade", matched.enabled)
        assertTrue("Expected positive exposure lift, got ${matched.exposure}", matched.exposure > 0.2f)
        assertTrue("Expected warm temperature shift, got ${matched.temperature}", matched.temperature > 0.2f)
        assertEquals("color_match", matched.presetId)
    }

    @Test
    fun `MulticamSyncEngine detects exact audio lag offset and partitions angle switches`() {
        val size = 120
        val target = FloatArray(size) { i ->
            when {
                i in 20..24 -> 1.0f
                i in 45..48 -> 0.8f
                i in 72..77 -> 1.2f
                else -> 0.05f
            }
        }
        val lagSteps = 7 // +350ms at 50ms per step
        val reference = FloatArray(size + lagSteps) { r ->
            val t = r - lagSteps
            if (t in target.indices) target[t] else 0.05f
        }

        val sync = MulticamSyncEngine.computeSyncOffsetMs(
            referenceEnvelope = reference,
            targetEnvelope = target,
            stepMs = 50,
            maxLagMs = 2_000
        )
        assertEquals(350L, sync.offsetMs)
        assertTrue("Expected high sync confidence, got ${sync.confidence}", sync.confidence > 0.80f)

        val segments = MulticamSyncEngine.buildAngleSwitchSegments(
            switchEvents = listOf(
                MulticamSwitchEvent(timeUs = 2_000_000L, angleIndex = 1),
                MulticamSwitchEvent(timeUs = 5_000_000L, angleIndex = 0)
            ),
            totalDurationUs = 8_000_000L
        )
        assertEquals(3, segments.size)
        assertEquals(0, segments[0].angleIndex)
        assertEquals(1, segments[1].angleIndex)
        assertEquals(0, segments[2].angleIndex)
    }

    @Test
    fun `ColorGradeSpec lensDistortion and deflicker default to zero`() {
        val spec = ColorGradeSpec()
        assertEquals(0f, spec.lensDistortion, 1e-5f)
        assertEquals(0f, spec.deflickerStrength, 1e-5f)
    }
}
