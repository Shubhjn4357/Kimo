package com.kimo

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.kimo.core.color.ColorGradeCategory
import com.kimo.core.color.ColorGradingEngine
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EffectSpec
import com.kimo.core.model.TrackType
import com.kimo.core.motion.VisualEffectPresetId
import com.kimo.core.rendering.HardwarePreviewBuffer
import com.kimo.core.rendering.StudioEffectBuilder
import com.kimo.design.tokens.KimoTheme
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CineMistStrength
import com.kimo.feature.camera.domain.model.ProPresetSlot
import com.kimo.feature.camera.domain.model.SavedProPreset
import com.kimo.feature.camera.effects.CameraLookRetouchGlEffect
import com.kimo.features.studio.StudioColorGradingPanel
import com.kimo.features.studio.StudioMotionPanel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UnifiedCameraEditorLooksTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `camera core filters are mirrored into editor grading engine with matching math`() {
        val nonNoneCameraFilters = CameraFilterCatalog.cameraCorePresets.filter {
            it.id != CameraFilterCatalog.NONE.id
        }
        assertTrue(nonNoneCameraFilters.size >= 25)

        val editorPresetById = ColorGradingEngine.builtInPresets.associateBy { it.id }
        nonNoneCameraFilters.forEach { camPreset ->
            val editorPreset = editorPresetById[camPreset.id]
            assertNotNull("Expected Camera filter '${camPreset.id}' in Editor ColorGradingEngine", editorPreset)
            assertEquals(ColorGradeCategory.CAMERA, editorPreset!!.category)
            assertEquals(camPreset.exposure, editorPreset.grade.exposure, 0.001f)
            assertEquals(camPreset.contrast - 1f, editorPreset.grade.contrast, 0.001f)
            assertEquals(camPreset.saturation - 1f, editorPreset.grade.saturation, 0.001f)
            assertEquals(camPreset.warmth, editorPreset.grade.temperature, 0.001f)
            assertEquals(camPreset.tint, editorPreset.grade.tint, 0.001f)
            assertEquals(camPreset.vignette, editorPreset.grade.vignette, 0.001f)
            assertTrue(ColorGradingEngine.matchesCategory(editorPreset, ColorGradeCategory.CAMERA))
        }
    }

    @Test
    fun `editor signature color grades are available inside camera filter catalog`() {
        val cameraIds = CameraFilterCatalog.presets.map { it.id }.toSet()
        val cameraNames = CameraFilterCatalog.presets.map { it.name.lowercase() }.toSet()
        assertTrue(cameraNames.contains("kodak 2383"))
        assertTrue(cameraIds.contains("film_fuji_pastel"))
        assertTrue(cameraIds.contains("product_luxury_dark"))
        assertTrue(cameraNames.contains("teal & amber"))
        assertTrue(cameraNames.contains("leica"))
        assertTrue(cameraNames.contains("disco"))
        assertTrue(cameraIds.contains("cinematic_anamorphic"))
        assertTrue(cameraIds.contains("travel_alpine"))
        assertTrue(CameraFilterCatalog.presets.size > CameraFilterCatalog.cameraCorePresets.size)
    }

    @Test
    fun `saved camera pro preset converts cleanly into reusable studio color preset`() {
        val saved = SavedProPreset(
            slot = ProPresetSlot.C1,
            label = "Night Vlog",
            activeFilterId = "night_neon",
            filterIntensity = 0.8f,
            styleTone = 0.25f,
            styleColor = 0.2f,
            cineMistStrength = CineMistStrength.QUARTER
        )

        val converted = ColorGradingEngine.savedProPresetToColorPreset(saved)
        assertEquals("camera_pro_slot_c1", converted.id)
        assertTrue(converted.name.contains("C1"))
        assertTrue(converted.name.contains("Night Vlog"))
        assertTrue(converted.grade.enabled)
        assertTrue("Expected Cine Mist fade to carry over", converted.grade.fade > 0f)
    }

    @Test
    fun `all six unified camera gpu effects emit real gl shaders and scrubbed canvas previews`() {
        val cameraFxPresets = listOf(
            VisualEffectPresetId.FILM_HALATION,
            VisualEffectPresetId.FILM_GRAIN_35MM,
            VisualEffectPresetId.CINEMA_VIGNETTE,
            VisualEffectPresetId.SPLIT_TONE,
            VisualEffectPresetId.CINE_MIST,
            VisualEffectPresetId.SKIN_RETOUCH
        )

        cameraFxPresets.forEach { preset ->
            val clip = EditorClip(
                id = "clip_${preset.effectType}",
                assetId = "asset_1",
                timelineStartUs = 0L,
                sourceStartUs = 0L,
                sourceEndUs = 3_000_000L,
                effects = listOf(
                    EffectSpec(
                        id = "fx_${preset.effectType}",
                        effectType = preset.effectType,
                        intensity = 0.72f,
                        enabled = true
                    )
                )
            )

            val glEffects = StudioEffectBuilder.buildClipVideoEffects(clip)
            val cameraGl = glEffects.filterIsInstance<CameraLookRetouchGlEffect>()
            assertTrue(
                "Expected CameraLookRetouchGlEffect for ${preset.effectType}",
                cameraGl.isNotEmpty()
            )
            assertFalse(
                "CameraLookRetouchGlEffect must not be no-op for ${preset.effectType}",
                cameraGl.first().isNoOp(1080, 1920)
            )

            val previewLook = HardwarePreviewBuffer.getOrBuildVisualLook(effects = clip.effects)
            val hasVisualSignal = previewLook.composeColorFilter != null ||
                previewLook.renderEffect != null ||
                previewLook.blurDp > 0f ||
                previewLook.fallbackOverlayColor != null
            assertTrue(
                "Expected visible preview look in HardwarePreviewBuffer for ${preset.effectType}",
                hasVisualSignal
            )
        }
    }

    @Test
    fun `studio color panel renders camera category filters and saved camera pro looks`() {
        val savedLook = ColorGradingEngine.savedProPresetToColorPreset(
            SavedProPreset(
                slot = ProPresetSlot.C1,
                label = "Night Vlog",
                activeFilterId = "night_neon",
                filterIntensity = 0.85f
            )
        )

        var appliedGrade: ColorGradeSpec? = null
        composeTestRule.setContent {
            KimoTheme {
                StudioColorGradingPanel(
                    colorGrade = ColorGradeSpec(),
                    customPresets = emptyList(),
                    savedCameraLooks = listOf(savedLook),
                    compareBefore = false,
                    hapticsEnabled = false,
                    onCompareBeforeChange = {},
                    onBeginEdit = {},
                    onUpdateColorGrade = { appliedGrade = it },
                    onResetColorGrade = {},
                    onSaveCustomPreset = { _, _ -> },
                    onImportCubeLut = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("color_category_toggle_chip").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("color_cat_camera").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("editor_preset_${savedLook.id}").assertIsDisplayed().performClick()
        assertEquals(savedLook.id, appliedGrade?.presetId)
    }

    @Test
    fun `studio motion effects panel exposes camera fx tab and shared gpu effects`() {
        val sampleClip = EditorClip(
            id = "clip_fx_ui",
            assetId = "asset_1",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 3_000_000L
        )

        composeTestRule.setContent {
            KimoTheme {
                StudioMotionPanel(
                    selectedClip = sampleClip,
                    playheadUs = 0L,
                    hapticsEnabled = false,
                    onApplyMotionPreset = {},
                    onAddKeyframeAtPlayhead = { _, _, _ -> },
                    onRemoveKeyframesNearPlayhead = {},
                    onSelectEasingCurve = { _, _ -> },
                    onToggleEffect = {},
                    onUpdateEffectIntensity = { _, _ -> },
                    showMotionSection = false,
                    showEffectsSection = true
                )
            }
        }

        composeTestRule.onNodeWithTag("effects_filter_menu_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("effects_filter_option_camera_fx").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("Film Halation").assertIsDisplayed()
        composeTestRule.onNodeWithText("35mm Grain").assertIsDisplayed()
    }
}
