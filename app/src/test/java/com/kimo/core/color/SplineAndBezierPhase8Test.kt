package com.kimo.core.color

import com.kimo.core.model.CurveControlPoint
import com.kimo.core.motion.MotionCurveEvaluator
import com.kimo.feature.camera.presentation.components.buildAlignedZoomDialTicks
import com.kimo.feature.camera.presentation.components.zoomRatioToNormalized
import com.kimo.feature.camera.sensors.HorizonRollTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SplineAndBezierPhase8Test {

    @Test
    fun splinePassesExactlyThroughEveryControlPointAndRemainsMonotonic() {
        val sCurve = listOf(
            CurveControlPoint(0.0f, 0.02f),
            CurveControlPoint(0.25f, 0.16f),
            CurveControlPoint(0.50f, 0.52f),
            CurveControlPoint(0.75f, 0.86f),
            CurveControlPoint(1.0f, 0.98f)
        )

        // Exact pass-through check: f(x_i) == y_i
        sCurve.forEach { pt ->
            val evaluated = SplineLutGenerator.evaluateSpline(sCurve, pt.x)
            assertEquals(
                "Spline must pass through (${pt.x}, ${pt.y})",
                pt.y,
                evaluated,
                1e-4f
            )
        }

        // Monotonicity & valid [0, 1] bounds across all 256 LUT entries
        val lut = SplineLutGenerator.buildLut256(sCurve)
        assertEquals(256, lut.size)
        for (i in 0 until 256) {
            assertFalse("LUT entry $i must not be NaN", lut[i].isNaN())
            assertTrue("LUT entry $i must be within [0, 1]", lut[i] in 0f..1f)
            if (i > 0) {
                assertTrue(
                    "Monotonic curve must remain non-decreasing at index $i (${lut[i - 1]} -> ${lut[i]})",
                    lut[i] >= lut[i - 1] - 1e-4f
                )
            }
        }
    }

    @Test
    fun cubicBezierEndpointsAndOvershootSupport() {
        // Standard endpoints
        assertEquals(0f, MotionCurveEvaluator.solveCubicBezier(0.25f, 0.1f, 0.25f, 1.0f, 0f), 1e-4f)
        assertEquals(1f, MotionCurveEvaluator.solveCubicBezier(0.25f, 0.1f, 0.25f, 1.0f, 1f), 1e-4f)

        // Overshoot above 1.0 (springy / back-out curve)
        var maxY = Float.NEGATIVE_INFINITY
        for (step in 0..100) {
            val t = step / 100f
            val y = MotionCurveEvaluator.solveCubicBezier(0.34f, 1.42f, 0.64f, 1.0f, t)
            if (y > maxY) maxY = y
        }
        assertTrue("Overshoot curve should exceed 1.0 (got $maxY)", maxY > 1.05f)

        // Anticipation undershoot below 0.0 (back-in curve)
        var minY = Float.POSITIVE_INFINITY
        for (step in 0..100) {
            val t = step / 100f
            val y = MotionCurveEvaluator.solveCubicBezier(0.36f, -0.35f, 0.66f, 1.0f, t)
            if (y < minY) minY = y
        }
        assertTrue("Anticipation curve should dip below 0.0 (got $minY)", minY < -0.02f)
    }

    @Test
    fun horizonLockAdaptiveCropScaleCoversFull360Range() {
        val aspect9by16 = 9f / 16f
        val angles = listOf(0f, 15f, 45f, 90f, 135f, 180f, -45f, -90f, -180f)

        angles.forEach { angle ->
            val scale = HorizonRollTrack.computeAdaptiveCropScale(angle, aspect9by16)
            assertFalse("Scale at $angle° must not be NaN", scale.isNaN())
            assertTrue("Scale at $angle° must be >= 1f (got $scale)", scale >= 1.0f)
        }

        assertEquals(1.0f, HorizonRollTrack.computeAdaptiveCropScale(0f, aspect9by16), 1e-3f)
        assertEquals(1.0f, HorizonRollTrack.computeAdaptiveCropScale(180f, aspect9by16), 1e-3f)
        assertTrue(
            "90° roll on 9:16 frame needs >= 1.77x crop scale",
            HorizonRollTrack.computeAdaptiveCropScale(90f, aspect9by16) >= 1.77f
        )

        // Shortest-arc angle wraparound check across +-180° boundary
        val wrapDelta = HorizonRollTrack.shortestAngleDeltaDegrees(175f, -175f)
        assertEquals(10f, wrapDelta, 1e-3f)
    }

    @Test
    fun zoomDialMajorTicksAlignMathematicallyWithOpticalStops() {
        val minZoom = 0.5f
        val maxZoom = 5.0f
        val stops = listOf(0.5f, 1.0f, 2.0f, 3.0f, 5.0f)

        val ticks = buildAlignedZoomDialTicks(minZoom, maxZoom, stops)
        assertTrue("Zoom dial should produce major + minor ticks", ticks.size > stops.size)

        stops.forEach { stop ->
            val expectedNorm = zoomRatioToNormalized(stop, minZoom, maxZoom)
            val matchingMajor = ticks.find { it.isMajor && abs(it.zoomRatio - stop) < 0.04f }
            assertTrue("Expected major tick at ${stop}x", matchingMajor != null)
            assertEquals(
                "Major tick at ${stop}x must match logarithmic normalized position",
                expectedNorm,
                matchingMajor!!.normalizedPos,
                1e-4f
            )
        }
    }
}
