package com.kimo

import com.kimo.core.audio.SpectralVoiceIsolationEngine
import com.kimo.core.color.CubeLut2DStrip
import com.kimo.design.components.applyBipolarZeroDetent
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.PhotographicStylePadConfig
import com.kimo.feature.camera.domain.model.StudioPortraitMode
import com.kimo.feature.camera.presentation.components.StudioApertureMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class Phase22PrecisionAndDspUnitTest {

    @Test
    fun `studio aperture vernier math round-trips cleanly and increases monotonically from f1_4 to f16`() {
        assertEquals(0f, StudioApertureMath.blurToTickCoord(1.0f), 0.001f)
        assertEquals(24f, StudioApertureMath.blurToTickCoord(0.0f), 0.001f)
        assertEquals(1.4f, StudioApertureMath.tickCoordToFStop(0f), 0.01f)
        assertEquals(16.0f, StudioApertureMath.tickCoordToFStop(24f), 0.05f)
        assertEquals("ƒ 1.4", StudioApertureMath.formatFStop(1.4f))
        assertEquals("ƒ 16", StudioApertureMath.formatFStop(16f))

        var prevStop = 0f
        for (tick in 0..StudioApertureMath.MAX_TICK_INDEX) {
            val blur = StudioApertureMath.tickCoordToBlur(tick.toFloat())
            val roundTripTick = StudioApertureMath.blurToTickCoord(blur)
            assertEquals(tick.toFloat(), roundTripTick, 0.001f)

            val fStop = StudioApertureMath.tickCoordToFStop(tick.toFloat())
            assertTrue("f-stop must strictly increase per third-stop detent", fStop > prevStop)
            prevStop = fStop
        }
    }

    @Test
    fun `bipolar zero detent locks near zero and leaves unipolar ranges untouched`() {
        assertEquals(0f, applyBipolarZeroDetent(2.5f, -100f..100f), 0.0001f)
        assertEquals(0f, applyBipolarZeroDetent(-2.5f, -100f..100f), 0.0001f)
        assertEquals(18f, applyBipolarZeroDetent(18f, -100f..100f), 0.0001f)
        assertEquals(-42f, applyBipolarZeroDetent(-42f, -100f..100f), 0.0001f)

        // Unipolar slider 0..1 must never zero-snap tiny low adjustments
        assertEquals(0.02f, applyBipolarZeroDetent(0.02f, 0f..1f), 0.0001f)
    }

    @Test
    fun `unified portrait mode combines studio cutout bokeh and lighting modes`() {
        assertEquals(8, CameraCaptureMode.entries.size)
        assertTrue(CameraCaptureMode.DUAL in CameraCaptureMode.entries)
        assertTrue(CameraCaptureMode.PRO in CameraCaptureMode.entries)
        assertTrue(CameraCaptureMode.STUDIO in CameraCaptureMode.entries)
        assertTrue(CameraCaptureMode.STUDIO.isStudioMode)
        assertTrue(CameraCaptureMode.STUDIO.isPortraitOrStudio)
        assertTrue(CameraCaptureMode.STUDIO.usesDslrApertureBlur)
        assertTrue(CameraCaptureMode.STUDIO.isStillCaptureMode)
        assertFalse(CameraCaptureMode.PORTRAIT.isStudioMode)
        assertTrue(CameraCaptureMode.PORTRAIT.usesDslrApertureBlur)
        assertTrue(CameraCaptureMode.PORTRAIT.isStillCaptureMode)
        assertFalse("Portrait mode must not duplicate Pro manual exposure controls", CameraCaptureMode.PORTRAIT.supportsManualDslrControls)
        assertTrue("Pro mode owns manual DSLR exposure controls", CameraCaptureMode.PRO.supportsManualDslrControls)
        assertFalse(CameraCaptureMode.VIDEO.isPortraitOrStudio)
        assertFalse(CameraCaptureMode.VIDEO.isStillCaptureMode)

        assertEquals(10, StudioPortraitMode.entries.size)
        assertTrue(StudioPortraitMode.STUDIO_CUTOUT.cutoutBackdrop)
        assertTrue(StudioPortraitMode.COLOR_POP.colorPopSubject)
        assertTrue(StudioPortraitMode.CINEMATIC_BOKEH.cinematicBokehDiscs)
        assertTrue(StudioPortraitMode.DARKROOM_FOCUS.rimGlowHalo)
    }

    @Test
    fun `photographic style 2d pad tracks active offsets and preserves neutral defaults`() {
        val neutral = PhotographicStylePadConfig()
        assertFalse(neutral.isActive)
        assertEquals(0.72f, neutral.skinProtection, 0.001f)

        val shifted = PhotographicStylePadConfig(tone = -0.35f, color = 0.48f)
        assertTrue(shifted.isActive)
    }

    @Test
    fun `stft spectral voice isolation attenuates low rumble and stationary noise while preserving speech band`() {
        val sampleRate = 48_000
        val engine = SpectralVoiceIsolationEngine(sampleRateHz = sampleRate, initialAttenuationLimitDb = 30f)

        // Warm up noise floor with stationary 50 Hz rumble + broadband hiss (0.2s = 9600 samples)
        val noiseOnly = FloatArray(9600) { i ->
            val t = i.toDouble() / sampleRate
            val rumble = 0.25 * sin(2.0 * PI * 50.0 * t)
            val hiss = 0.08 * sin(2.0 * PI * 6800.0 * t)
            (rumble + hiss).toFloat()
        }
        val noiseOut = noiseOnly.copyOf()
        engine.processFloatInPlace(noiseOut)

        // Measure tail RMS after adaptation + HPF settle (after first 4096 samples)
        val inputTailRms = rms(noiseOnly, 4096, noiseOnly.size)
        val noiseOutTailRms = rms(noiseOut, 4096, noiseOut.size)
        assertTrue(
            "Stationary rumble+hiss RMS ($noiseOutTailRms) should be attenuated well below input ($inputTailRms)",
            noiseOutTailRms < inputTailRms * 0.45f
        )

        // Feed clean voiced speech formant tone at 1100 Hz (well inside 140..4200 Hz formant band)
        val speechBurst = FloatArray(4096) { i ->
            val t = i.toDouble() / sampleRate
            (0.45 * sin(2.0 * PI * 1100.0 * t)).toFloat()
        }
        val speechOut = speechBurst.copyOf()
        engine.processFloatInPlace(speechOut)
        val speechOutRms = rms(speechOut, 1024, speechOut.size)
        val speechInRms = rms(speechBurst, 1024, speechBurst.size)
        assertTrue(
            "Speech-band RMS ($speechOutRms) should preserve strong vocal energy relative to input ($speechInRms)",
            speechOutRms > speechInRms * 0.55f
        )

        // Verify reset() restores deterministic initial state
        engine.reset()
        val afterReset = FloatArray(512) { 0f }
        engine.processFloatInPlace(afterReset)
        assertTrue(afterReset.all { abs(it) < 1e-6f })
    }

    private fun rms(samples: FloatArray, start: Int, end: Int): Float {
        var sumSq = 0.0
        val count = (end - start).coerceAtLeast(1)
        for (i in start until end) {
            val s = samples[i].toDouble()
            sumSq += s * s
        }
        return sqrt(sumSq / count).toFloat()
    }

    @Test
    fun `cube lut 2d strip parses cube files flattens NxN by N and trilinearly interpolates`() {
        val cubeText = """
            TITLE "Warm Contrast Test"
            LUT_3D_SIZE 2
            0.0 0.0 0.0
            1.0 0.0 0.0
            0.0 1.0 0.0
            1.0 1.0 0.0
            0.0 0.0 1.0
            1.0 0.0 1.0
            0.0 1.0 1.0
            1.0 1.0 1.0
        """.trimIndent()
        val spec = CubeLut2DStrip.parseCube(cubeText)
        assertTrue(spec != null)
        assertEquals("Warm Contrast Test", spec!!.title)
        assertEquals(2, spec.size)
        assertEquals(2 * 2 * 2 * 3, spec.rgbTriplets.size)

        val rgba = CubeLut2DStrip.flattenTo2DStripRgbaBytes(spec)
        // Width = 2*2 = 4, Height = 2 => 8 pixels * 4 bytes = 32 bytes
        assertEquals(32, rgba.size)

        val mid = CubeLut2DStrip.sampleTrilinear(spec, 0.5f, 0.25f, 0.75f)
        assertEquals(0.5f, mid.first, 0.01f)
        assertEquals(0.25f, mid.second, 0.01f)
        assertEquals(0.75f, mid.third, 0.01f)
    }
}
