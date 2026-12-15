package com.kimo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.ClipCutoutSpec
import com.kimo.core.model.CreationMode
import com.kimo.core.model.CutoutBrushPoint
import com.kimo.core.model.CutoutBrushStroke
import com.kimo.core.model.CutoutMode
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.TrackType
import com.kimo.core.rendering.SubjectCutoutMaskEngine
import com.kimo.design.tokens.KimoTheme
import com.kimo.features.studio.StudioCutoutsPanel
import com.kimo.features.studio.StudioInteractiveCanvas
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudioCutoutAutoManualTrackingTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun cutoutsPanel_exposesOnlyTwoModes_autoAndManualPlusMinus() {
        var clip by mutableStateOf(
            EditorClip(
                id = "clip_cut_1",
                assetId = "ast_1",
                label = "Subject.mp4",
                timelineStartUs = 0L,
                sourceStartUs = 0L,
                sourceEndUs = 5_000_000L,
                cutout = ClipCutoutSpec(enabled = true, mode = CutoutMode.AUTO_SUBJECT)
            )
        )
        var brushIsAdd by mutableStateOf(true)
        var brushRadius by mutableStateOf(0.065f)

        composeRule.setContent {
            KimoTheme {
                StudioCutoutsPanel(
                    clip = clip,
                    hapticsEnabled = false,
                    manualBrushIsAdd = brushIsAdd,
                    manualBrushRadiusNorm = brushRadius,
                    onManualBrushIsAddChange = { brushIsAdd = it },
                    onManualBrushRadiusChange = { brushRadius = it },
                    onUpdateCutout = { updated -> clip = clip.copy(cutout = updated) }
                )
            }
        }
        composeRule.waitForIdle()

        // Only 2 modes exist: Auto (0) and Manual (+/-) (1)
        composeRule.onNodeWithTag("cutouts_mode_0").assertIsDisplayed()
        composeRule.onNodeWithTag("cutouts_mode_1").assertIsDisplayed()
        composeRule.onNodeWithTag("cutouts_mode_2").assertDoesNotExist()

        // Switch to Manual (+/-) mode
        composeRule.onNodeWithTag("cutouts_mode_1").performClick()
        composeRule.waitForIdle()
        assertEquals(CutoutMode.MANUAL_BRUSH, clip.cutout.mode)
        assertTrue(clip.cutout.enabled)

        // Manual +/- brush controls appear and toggle cleanly
        composeRule.onNodeWithTag("cutout_manual_brush_add").assertIsDisplayed()
        composeRule.onNodeWithTag("cutout_manual_brush_remove").assertIsDisplayed()
        composeRule.onNodeWithTag("cutout_manual_brush_size_slider").assertIsDisplayed()
        composeRule.onNodeWithTag("cutout_manual_track_switch").assertIsDisplayed()

        composeRule.onNodeWithTag("cutout_manual_brush_remove").performClick()
        composeRule.waitForIdle()
        assertEquals(false, brushIsAdd)

        composeRule.onNodeWithTag("cutout_manual_brush_add").performClick()
        composeRule.waitForIdle()
        assertEquals(true, brushIsAdd)
    }

    @Test
    fun rasterizeManualStrokes_addsAndRemovesMaskPixelsWithTrackingOffset() {
        val w = 100
        val h = 100
        val bias = FloatArray(w * h)
        val addStroke = CutoutBrushStroke(
            id = "s_add",
            isAdd = true,
            radiusNorm = 0.12f,
            points = listOf(CutoutBrushPoint(0.40f, 0.50f), CutoutBrushPoint(0.50f, 0.50f))
        )
        val removeStroke = CutoutBrushStroke(
            id = "s_rem",
            isAdd = false,
            radiusNorm = 0.06f,
            points = listOf(CutoutBrushPoint(0.50f, 0.50f))
        )

        SubjectCutoutMaskEngine.rasterizeManualStrokes(
            width = w,
            height = h,
            strokes = listOf(addStroke, removeStroke),
            offsetXNorm = 0.10f,
            offsetYNorm = 0f,
            outBias = bias
        )

        // (0.40 + 0.10, 0.50) = (50, 50) was added by s_add
        assertTrue("Expected positive add bias at tracked center (50,50)", bias[50 * w + 50] > 0.7f)
        // (0.50 + 0.10, 0.50) = (60, 50) was overwritten by s_rem
        assertTrue("Expected negative remove bias at tracked erase center (60,50)", bias[50 * w + 60] < -0.7f)
        // Untouched corner stays 0
        assertEquals(0f, bias[5 * w + 5], 0.001f)
    }

    @Test
    fun opticalManualTracker_followsMovingSubjectAndProducesSyncedCutoutAndMask() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = SubjectCutoutMaskEngine(context)

        // Frame 1: bright textured subject centered at x = 40% of 160x160 frame
        val frame1 = createSyntheticSubjectFrame(width = 160, height = 160, subjectCenterX = 0.40f, subjectCenterY = 0.50f)
        // Frame 2: same subject moved right by +10% (center at x = 50%)
        val frame2 = createSyntheticSubjectFrame(width = 160, height = 160, subjectCenterX = 0.50f, subjectCenterY = 0.50f)

        val stroke = CutoutBrushStroke(
            id = "track_s1",
            isAdd = true,
            radiusNorm = 0.14f,
            points = listOf(CutoutBrushPoint(0.40f, 0.50f))
        )

        engine.anchorManualTrackerToFrame(frame1, listOf(stroke))

        // Evaluate on moved frame with manual-only mask (baseOnAutoMask = false) and tracking enabled
        val result = engine.extractCutoutAndMask(
            source = frame2,
            confidenceThreshold = 0.5f,
            edgeFeather = 0.12f,
            manualStrokes = listOf(stroke),
            baseOnAutoMask = false,
            trackSubjectMotion = true
        )

        assertNotNull("Expected synchronized CutoutFrameResult", result)
        val res = result!!
        assertEquals(160, res.width)
        assertEquals(160, res.height)
        assertEquals(res.cutoutBitmap.width, res.maskBitmap.width)
        assertEquals(res.cutoutBitmap.height, res.maskBitmap.height)
        assertTrue(
            "Expected optical tracker to follow rightward subject motion (trackedOffsetX=${res.trackedOffsetX})",
            res.trackedOffsetX > 0.04f
        )

        // Tracked pixel at new subject center (x = 0.40 + trackedOffsetX) must be opaque in both cutout and mask
        val trackedPx = ((0.40f + res.trackedOffsetX) * res.width).toInt().coerceIn(0, res.width - 1)
        val trackedPy = (0.50f * res.height).toInt()
        val cutoutAlpha = AndroidColor.alpha(res.cutoutBitmap.getPixel(trackedPx, trackedPy))
        val maskAlpha = AndroidColor.alpha(res.maskBitmap.getPixel(trackedPx, trackedPy))
        assertTrue("Expected opaque cutout at tracked subject center, got alpha=$cutoutAlpha", cutoutAlpha > 200)
        assertTrue("Expected opaque DstOut mask at tracked subject center, got alpha=$maskAlpha", maskAlpha > 200)

        // Far untouched background corner must be transparent
        val bgAlpha = AndroidColor.alpha(res.cutoutBitmap.getPixel(4, 4))
        assertEquals(0, bgAlpha)
    }

    @Test
    fun interactiveCanvas_manualCutoutMode_showsBrushSurfaceAndPlusMinusHud() {
        val asset = MediaAsset(
            id = "ast_v_man",
            uri = "content://kimo/manual.mp4",
            displayName = "Manual.mp4",
            mediaType = MediaType.VIDEO,
            durationUs = 4_000_000L,
            width = 1080,
            height = 1920
        )
        val clip = EditorClip(
            id = "clip_v_man",
            assetId = asset.id,
            label = "Manual.mp4",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 4_000_000L,
            cutout = ClipCutoutSpec(enabled = true, mode = CutoutMode.MANUAL_BRUSH)
        )
        val project = EditorProject(
            id = "proj_man",
            name = "Manual Cutout Test",
            creationMode = CreationMode.BRAND_TEMPLATE,
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            targetResolution = ExportResolution.FHD_1080P,
            durationUs = 4_000_000L,
            assets = listOf(asset),
            tracks = listOf(
                EditorTrack(id = "trk_v", type = TrackType.VIDEO, name = "Video", clips = listOf(clip))
            )
        )
        var brushIsAdd by mutableStateOf(true)
        var committedStrokes = 0

        composeRule.setContent {
            KimoTheme {
                StudioInteractiveCanvas(
                    project = project,
                    player = null,
                    hasPlayableComposition = false,
                    playheadUs = 500_000L,
                    activeAsset = asset,
                    selectedTrackId = "trk_v",
                    selectedClipId = clip.id,
                    activeSubtitleCue = null,
                    subtitleDisplayMode = com.kimo.core.translation.SubtitleDisplayMode.ORIGINAL,
                    thumbnailsByAssetId = emptyMap(),
                    hapticsEnabled = false,
                    onSelectClip = { _, _ -> },
                    onBeginTransformEdit = {},
                    onUpdateTransform = { _, _ -> },
                    onResetTransform = {},
                    onDeleteAsset = { _, _ -> },
                    isFullscreen = false,
                    isPlaying = false,
                    isManualCutoutBrushMode = true,
                    cutoutBrushIsAdd = brushIsAdd,
                    cutoutBrushRadiusNorm = 0.07f,
                    onCommitManualCutoutStroke = { committedStrokes++ },
                    onCutoutBrushIsAddChange = { brushIsAdd = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("canvas_manual_cutout_brush_surface").assertIsDisplayed()
        composeRule.onNodeWithTag("canvas_manual_cutout_hud").assertIsDisplayed()
        composeRule.onNodeWithTag("canvas_manual_hud_remove").performClick()
        composeRule.waitForIdle()
        assertEquals(false, brushIsAdd)

        composeRule.onNodeWithTag("canvas_manual_hud_add").performClick()
        composeRule.waitForIdle()
        assertEquals(true, brushIsAdd)
    }

    private fun createSyntheticSubjectFrame(
        width: Int,
        height: Int,
        subjectCenterX: Float,
        subjectCenterY: Float
    ): Bitmap {
        val pixels = IntArray(width * height) { AndroidColor.rgb(18, 22, 30) }
        val cx = (subjectCenterX * width).toInt()
        val cy = (subjectCenterY * height).toInt()
        for (y in 0 until height) {
            val dy = y - cy
            for (x in 0 until width) {
                val dx = x - cx
                if (dx in -18..18 && dy in -22..22) {
                    pixels[y * width + x] = when {
                        dx in -10..4 && dy in -12..12 -> AndroidColor.rgb(40, 90, 220)
                        (dx - 6) * (dx - 6) + (dy + 4) * (dy + 4) <= 36 -> AndroidColor.rgb(255, 210, 60)
                        else -> AndroidColor.rgb(235, 240, 248)
                    }
                }
            }
        }
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bmp.setPixels(pixels, 0, width, 0, 0, width, height)
        return bmp
    }
}
