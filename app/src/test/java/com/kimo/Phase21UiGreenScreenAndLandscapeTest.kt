package com.kimo

import com.kimo.core.media.MediaImportEngine
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.BrandKitSpec
import com.kimo.core.model.EditorProject
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.subtitles.SubtitleStyleEngine
import com.kimo.core.subtitles.SubtitleTemplatePreset
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraEffectSpec
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.GreenScreenConfig
import com.kimo.feature.camera.domain.model.RetouchConfig
import com.kimo.feature.camera.domain.model.StudioPortraitMode
import com.kimo.feature.camera.effects.LiveCameraRenderParams
import com.kimo.features.studio.DoodleQuickStamp
import com.kimo.features.studio.StudioDoodleEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase21UiGreenScreenAndLandscapeTest {

    @Test
    fun landscapeVideoImportPreservesLandscapeAspectRatioAndDimensions() {
        val emptyProject = EditorProject(id = "proj_land_1", name = "Landscape Test")
        assertEquals(AspectRatioPreset.PORTRAIT_9_16, emptyProject.aspectRatio)

        val landscapeVideo = MediaAsset(
            id = "asset_land_1",
            uri = "content://media/video/1",
            displayName = "cinema_wide.mp4",
            mediaType = MediaType.VIDEO,
            durationUs = 6_000_000L,
            width = 1920,
            height = 1080,
            rotation = 0
        )

        val updated = MediaImportEngine.applyImportedAssetsToProject(
            project = emptyProject,
            newAssets = listOf(landscapeVideo),
            autoEditMode = false,
            noiseCleanPreset = NoiseCleanPreset.MAX_CROWD_CUT
        )

        assertEquals(AspectRatioPreset.LANDSCAPE_16_9, updated.aspectRatio)
        assertEquals(1920, updated.width)
        assertEquals(1080, updated.height)
    }

    @Test
    fun resolveDisplayDimensionsSwaps90And270RotatedVideos() {
        val rotatedPortrait = MediaAsset(
            id = "asset_rot_90",
            uri = "content://media/video/2",
            displayName = "phone_vertical.mp4",
            mediaType = MediaType.VIDEO,
            durationUs = 4_000_000L,
            width = 1920,
            height = 1080,
            rotation = 90
        )

        val dims = MediaImportEngine.resolveDisplayDimensions(rotatedPortrait)
        assertNotNull(dims)
        assertEquals(1080 to 1920, dims)

        val frame = MediaImportEngine.resolveProjectFrameForAsset(rotatedPortrait)
        assertNotNull(frame)
        assertEquals(AspectRatioPreset.PORTRAIT_9_16, frame!!.first)
    }

    @Test
    fun doodleCatalogHas16ValidStampsAndCaptionsHave40Styles() {
        assertEquals(16, DoodleQuickStamp.entries.size)
        DoodleQuickStamp.entries.forEach { stamp ->
            val pts = StudioDoodleEngine.generateStampPoints(stamp)
            assertTrue("Expected points for ${stamp.name}", pts.size >= 5)
            assertTrue(pts.all { it.x in 0f..1f && it.y in 0f..1f })
        }

        assertTrue(
            "Expected >= 40 subtitle styles, got ${SubtitleTemplatePreset.entries.size}",
            SubtitleTemplatePreset.entries.size >= 40
        )
        val brand = BrandKitSpec()
        SubtitleTemplatePreset.entries.forEach { preset ->
            val spec = SubtitleStyleEngine.presetSpec(preset, brand)
            assertTrue("Font size out of range for ${preset.id}: ${spec.fontSizeSp}", spec.fontSizeSp in 14f..32f)
        }
    }

    @Test
    fun cameraGreenScreenSmartCutoutEnablesPureGpuModeWithoutAi() {
        val gsSmart = GreenScreenConfig(
            enabled = true,
            useOfflinePersonSegmentation = true,
            backdropPresetId = "chroma_green"
        )
        val smartParams = LiveCameraRenderParams.fromCameraState(
            activeGrade = null,
            activeFilter = CameraFilterCatalog.NONE,
            filterIntensity = 1f,
            retouch = RetouchConfig(),
            activeEffect = CameraEffectSpec(),
            captureMode = CameraCaptureMode.VIDEO,
            studioPortraitMode = StudioPortraitMode.NATURAL,
            studioBlurIntensity = 0f,
            greenScreen = gsSmart,
            useNeuralPersonCutout = false
        )
        assertTrue(smartParams.chromaEnabled)
        assertTrue(smartParams.smartCutoutMode)
        assertFalse(smartParams.isIdentity)
        // Default chroma green backdrop has strong green channel
        assertTrue(smartParams.bgTopG > 0.6f)

        val gsChroma = gsSmart.copy(useOfflinePersonSegmentation = false)
        val chromaParams = LiveCameraRenderParams.fromCameraState(
            activeGrade = null,
            activeFilter = CameraFilterCatalog.NONE,
            filterIntensity = 1f,
            retouch = RetouchConfig(),
            activeEffect = CameraEffectSpec(),
            captureMode = CameraCaptureMode.VIDEO,
            studioPortraitMode = StudioPortraitMode.NATURAL,
            studioBlurIntensity = 0f,
            greenScreen = gsChroma,
            useNeuralPersonCutout = false
        )
        assertTrue(chromaParams.chromaEnabled)
        assertFalse(chromaParams.smartCutoutMode)
    }
}
