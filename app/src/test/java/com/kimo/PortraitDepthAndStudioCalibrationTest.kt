package com.kimo

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.kimo.design.tokens.KimoTheme
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraLookRecipe
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.PhotographicStylePadConfig
import com.kimo.feature.camera.domain.model.StudioPortraitMode
import com.kimo.feature.camera.effects.CameraLiveGlSurfaceProcessor
import com.kimo.feature.camera.effects.StageLightMaskAnalyzer
import com.kimo.feature.camera.presentation.components.CameraStudioDialSelector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PortraitDepthAndStudioCalibrationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun guidedLumaFilterSnapsNoisyBoundaryTo98PercentAccuracy() {
        val w = 96
        val h = 96
        val truth = BooleanArray(w * h)
        val luma = FloatArray(w * h)

        // Sharp non-oval L-shaped bright subject on dark background
        for (y in 0 until h) {
            for (x in 0 until w) {
                val isSubject = (x in 18..42 && y in 16..76) || (x in 18..76 && y in 52..76)
                truth[y * w + x] = isSubject
                luma[y * w + x] = if (isSubject) 0.86f else 0.14f
            }
        }

        // Simulate coarse, blurred AI confidence map (box-blurred over radius 4)
        val coarse = FloatArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var sum = 0f
                var cnt = 0
                for (dy in -4..4) {
                    for (dx in -4..4) {
                        val sx = (x + dx).coerceIn(0, w - 1)
                        val sy = (y + dy).coerceIn(0, h - 1)
                        sum += if (truth[sy * w + sx]) 0.92f else 0.08f
                        cnt++
                    }
                }
                coarse[y * w + x] = sum / cnt.toFloat()
            }
        }

        val refined = coarse.copyOf()
        StageLightMaskAnalyzer.refineMaskWithGuidedLuma(
            confidence = refined,
            lumaGuidance = luma,
            width = w,
            height = h,
            radius = 3,
            eps = 0.002f
        )

        var correctRefined = 0
        for (i in 0 until (w * h)) {
            val pred = refined[i] >= 0.5f
            if (pred == truth[i]) correctRefined++
        }
        val accuracy = correctRefined.toFloat() / (w * h).toFloat()
        assertTrue(
            "Guided filter must achieve >= 98% boundary accuracy on crisp subject silhouette (actual=$accuracy)",
            accuracy >= 0.98f
        )
    }

    @Test
    fun nonHumanAcuityDepthAdaptsToNonOvalShapesAndDynamicTapFocus() {
        val w = 96
        val h = 96

        // Scene A: Wide off-center horizontal textured rectangle on the left half
        val wideRectScene = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val isWideObj = x in 6..58 && y in 26..42
                wideRectScene[y * w + x] = if (isWideObj) {
                    val tex = if (((x + y) and 1) == 0) 215 else 135
                    (0xFF shl 24) or (tex shl 16) or ((tex - 25) shl 8) or 70
                } else {
                    (0xFF shl 24) or (26 shl 16) or (34 shl 8) or 52
                }
            }
        }
        val rectConf = FloatArray(w * h)
        val rectDepth = FloatArray(w * h)
        StageLightMaskAnalyzer.computeAcuityFocusDepthMap(
            argbPixels = wideRectScene,
            width = w,
            height = h,
            focusNormX = 0.33f,
            focusNormY = 0.35f,
            outConfidence = rectConf,
            outDepth = rectDepth
        )
        val farLeftInsideIdx = 34 * w + 10
        val farRightInsideIdx = 34 * w + 54
        val outsideBgIdx = 82 * w + 82
        assertTrue("Left end of wide horizontal object must stay in focus (conf=${rectConf[farLeftInsideIdx]})", rectConf[farLeftInsideIdx] > 0.60f)
        assertTrue("Right end of wide horizontal object must stay in focus without oval clipping (conf=${rectConf[farRightInsideIdx]})", rectConf[farRightInsideIdx] > 0.60f)
        assertTrue("Wide object must have lower depth Z than far background", rectDepth[farLeftInsideIdx] < rectDepth[outsideBgIdx] - 0.30f)

        // Scene B: Two separated objects — tapping object 1 vs object 2 must shift focus depth Z
        val twoObjScene = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val inObj1 = x in 10..34 && y in 22..54
                val inObj2 = x in 60..84 && y in 42..74
                twoObjScene[y * w + x] = when {
                    inObj1 -> {
                        val t = if (((x + y) and 1) == 0) 225 else 160
                        (0xFF shl 24) or (t shl 16) or (110 shl 8) or 48
                    }
                    inObj2 -> {
                        val t = if (((x + y) and 1) == 0) 210 else 130
                        (0xFF shl 24) or (45 shl 16) or (180 shl 8) or t
                    }
                    else -> (0xFF shl 24) or (28 shl 16) or (32 shl 8) or 38
                }
            }
        }
        val obj1Idx = 38 * w + 22
        val obj2Idx = 58 * w + 72
        val confTap1 = FloatArray(w * h)
        val depthTap1 = FloatArray(w * h)
        StageLightMaskAnalyzer.computeAcuityFocusDepthMap(
            argbPixels = twoObjScene,
            width = w,
            height = h,
            focusNormX = 22f / w,
            focusNormY = 38f / h,
            outConfidence = confTap1,
            outDepth = depthTap1
        )
        assertTrue("Tapping object 1 must put object 1 closer to focal plane than object 2", depthTap1[obj1Idx] < depthTap1[obj2Idx] - 0.25f)

        val confTap2 = FloatArray(w * h)
        val depthTap2 = FloatArray(w * h)
        StageLightMaskAnalyzer.computeAcuityFocusDepthMap(
            argbPixels = twoObjScene,
            width = w,
            height = h,
            focusNormX = 72f / w,
            focusNormY = 58f / h,
            outConfidence = confTap2,
            outDepth = depthTap2
        )
        assertTrue("Tapping object 2 must pull dynamic focal plane onto object 2", depthTap2[obj2Idx] < depthTap2[obj1Idx] - 0.25f)
    }

    @Test
    fun portraitStudioRenderParamsEliminateOvalSpotlightOnNaturalModesAndDifferentiateAllTenModes() {
        val signatures = mutableSetOf<String>()
        StudioPortraitMode.entries.forEach { mode ->
            val uiState = CameraUiState(
                captureMode = CameraCaptureMode.PORTRAIT,
                photographicStyle = PhotographicStylePadConfig(),
                studioPortraitMode = mode,
                studioBlurIntensity = 0.62f,
                studioCutoutBackdropHex = 0xFF1A2436L,
                studioStageWhiteBackdrop = false
            )
            val p = CameraLookRecipe.fromUiState(uiState).toLiveRenderParams(useNeuralPersonCutout = false)
            if (mode == StudioPortraitMode.NATURAL ||
                mode == StudioPortraitMode.CINEMATIC_BOKEH ||
                mode == StudioPortraitMode.STUDIO_CUTOUT ||
                mode == StudioPortraitMode.COLOR_POP
            ) {
                assertFalse("${mode.name} must not force studio oval spotlight fallback", p.studioSpotlightActive)
            }
            if (mode == StudioPortraitMode.STAGE_LIGHT ||
                mode == StudioPortraitMode.STAGE_MONO ||
                mode == StudioPortraitMode.CONTOUR_LIGHT ||
                mode == StudioPortraitMode.DARKROOM_FOCUS
            ) {
                assertTrue("${mode.name} should enable studio lighting falloff", p.studioSpotlightActive)
            }
            signatures += listOf(
                p.studioRelightKind,
                p.studioSpotlightActive,
                p.studioHighKey,
                p.studioStageBlack,
                p.studioCutoutBackdrop,
                p.studioColorPop,
                p.studioCinematicBokeh,
                p.studioRimGlow,
                (p.studioSpotlightFalloff * 100).toInt(),
                p.applyColorMatrix,
                (p.rowR[0] * 100).toInt(),
                (p.rowR[1] * 100).toInt(),
                (p.rowB[2] * 100).toInt()
            ).joinToString("|")
        }
        assertEquals("All 10 StudioPortraitMode lighting options must have unique GPU render parameter signatures", StudioPortraitMode.entries.size, signatures.size)
    }

    @Test
    fun portraitAndStudioShadersEnforceBidirectionalFocusAndZeroOvalCropping() {
        val matte = CameraLiveGlSurfaceProcessor.matteShaderSourceForTest()
        val kawase = CameraLiveGlSurfaceProcessor.kawaseDownsampleShaderSourceForTest()
        val unified = CameraLiveGlSurfaceProcessor.unifiedShaderSourceForTest()
        val photo = CameraLiveGlSurfaceProcessor.photoShaderSourceForTest()

        assertFalse("MATTE_FRAGMENT_SHADER must not use 0.28..0.72 oval cropping", matte.contains("smoothstep(0.28, 0.72"))
        assertFalse("MATTE_FRAGMENT_SHADER must not use 0.34..0.86 oval fallback cropping", matte.contains("smoothstep(0.34, 0.86"))

        assertTrue("KAWASE_DOWNSAMPLE_FRAGMENT_SHADER must sample 5-tap smoothed focusDepth", kawase.contains("focusDepth") && kawase.contains("uFocusAnchor"))
        assertTrue("KAWASE_DOWNSAMPLE_FRAGMENT_SHADER must support bidirectional isBgFocused guard", kawase.contains("isBgFocused"))

        listOf("UNIFIED_FRAGMENT_SHADER" to unified, "PHOTO_2D_FRAGMENT_SHADER" to photo).forEach { (name, src) ->
            assertFalse("$name must never reference undeclared uPhotoTex", src.contains("uPhotoTex"))
            assertTrue("$name must expose uFaceRadii for geometry-aware lighting", src.contains("uFaceRadii"))
            assertTrue("$name must expose uStudioRimGlow for RIM GLOW FOCUS mode", src.contains("uStudioRimGlow"))
            assertTrue("$name must support bidirectional isBgFocused pull", src.contains("isBgFocused"))
            assertTrue("$name must compute silhouette normal silNormal for rim lighting", src.contains("silNormal"))
        }
    }

    @Test
    fun studioDialSelectorDepthToggleUpdatesOverlayState() {
        var depthOverlayEnabled by mutableStateOf(false)
        composeRule.setContent {
            KimoTheme {
                CameraStudioDialSelector(
                    selectedMode = StudioPortraitMode.NATURAL,
                    blurIntensity = 0.62f,
                    hapticsEnabled = false,
                    onSelectMode = {},
                    onChangeBlur = {},
                    showDepthMapOverlay = depthOverlayEnabled,
                    onToggleDepthMap = { depthOverlayEnabled = !depthOverlayEnabled }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("camera_studio_depth_map_toggle").assertIsDisplayed()
        composeRule.onNodeWithText("DEPTH").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_studio_depth_map_toggle").performClick()
        composeRule.waitForIdle()
        assertTrue("Clicking DEPTH toggle must enable live depth map overlay", depthOverlayEnabled)
        composeRule.onNodeWithText("DEPTH ON").assertIsDisplayed()
    }
}
