package com.kimo

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.kimo.core.database.ThemeMode
import com.kimo.core.fonts.FontCatalogCategory
import com.kimo.core.fonts.FontCatalogRepository
import com.kimo.core.model.DoodleAnimationType
import com.kimo.core.model.DoodleBrushStyle
import com.kimo.core.model.EditorClip
import com.kimo.core.motion.MotionRecipeCatalog
import com.kimo.core.motion.MotionRecipeCategory
import com.kimo.core.motion.MotionRecipeEngine
import com.kimo.core.ui.icons.NavigationIcons
import com.kimo.design.components.FloatingGlassBottomNavBar
import com.kimo.design.components.FloatingGlassNavItem
import com.kimo.design.components.KIMO_EDITS_SUGGESTED_COLORS
import com.kimo.design.components.KimoEditsColorPanel
import com.kimo.design.components.KimoSavedColorsStore
import com.kimo.design.components.resolveOnboardingPreviewDrawable
import com.kimo.design.tokens.KimoTheme
import com.kimo.feature.camera.domain.model.CameraCapabilities
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.StudioPortraitMode
import com.kimo.feature.camera.domain.model.TeleprompterConfig
import com.kimo.feature.camera.domain.model.TeleprompterScript
import com.kimo.feature.camera.presentation.components.CameraStudioDialSelector
import com.kimo.feature.camera.presentation.components.TeleprompterOverlay
import com.kimo.features.studio.StudioDoodlePanel
import com.kimo.features.studio.StudioFontPickerDrawer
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
class Phase18CreatorStudioUpgradeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun motionRecipeCatalogProvidesAll60NamedRecipesWithValidEvaluation() {
        val recipes = MotionRecipeCatalog.allRecipes
        assertEquals("Expected exactly 60 named motion recipes", 60, recipes.size)
        assertEquals("All 60 recipe IDs must be unique", 60, recipes.map { it.id }.toSet().size)

        MotionRecipeCategory.entries.forEach { category ->
            val count = recipes.count { it.category == category }
            assertTrue("Category $category should contain at least 14 recipes, got $count", count >= 14)
        }

        recipes.forEach { spec ->
            val state = MotionRecipeEngine.evaluateRecipeFrame(
                recipeId = spec.id,
                progress = 0.42f,
                intensity = spec.defaultIntensity,
                speed = spec.defaultSpeed
            )
            assertEquals(spec.id, state.recipeId)
            assertFalse("scaleX NaN for ${spec.id}", state.scaleX.isNaN())
            assertFalse("scaleY NaN for ${spec.id}", state.scaleY.isNaN())
            assertFalse("alpha NaN for ${spec.id}", state.alpha.isNaN())
            assertTrue("scaleX positive for ${spec.id}", state.scaleX > 0f)
            assertTrue("alpha in [0,1] for ${spec.id}", state.alpha in 0f..1f)
        }
    }

    @Test
    fun fontCatalogRepositoryProvidesOver200SearchableCategorizedFonts() {
        val all = FontCatalogRepository.builtInEntries
        assertTrue("Expected at least 200 built-in fonts, found ${all.size}", all.size >= 200)
        assertEquals("All built-in font keys must be unique", all.size, all.map { it.key }.toSet().size)

        val bundled = all.filter { it.isBundled }
        assertTrue("Expected at least 20 bundled offline fonts, found ${bundled.size}", bundled.size >= 20)

        val sansResults = FontCatalogRepository.searchEntries(
            query = "",
            category = FontCatalogCategory.SANS,
            favoriteKeys = emptySet(),
            favoritesOnly = false,
            customEntries = emptyList()
        )
        assertTrue(sansResults.isNotEmpty())
        assertTrue(sansResults.all { it.category == FontCatalogCategory.SANS })

        val queryResults = FontCatalogRepository.searchEntries(
            query = "poppins",
            category = FontCatalogCategory.ALL,
            favoriteKeys = emptySet(),
            favoritesOnly = false,
            customEntries = emptyList()
        )
        assertTrue("Search for 'poppins' should return match", queryResults.any { it.displayName.contains("Poppins", ignoreCase = true) })
    }

    @Test
    fun cameraModesIncludeActionStudioAndIsolatedSlowMoCapabilities() {
        val modes = CameraCaptureMode.entries
        assertTrue(CameraCaptureMode.ACTION in modes)
        assertTrue(CameraCaptureMode.SLOW_MO in modes)
        assertTrue(CameraCaptureMode.VIDEO in modes)
        assertTrue(CameraCaptureMode.PHOTO in modes)
        assertTrue(CameraCaptureMode.PORTRAIT in modes)
        assertTrue(CameraCaptureMode.STUDIO in modes)
        assertTrue(CameraCaptureMode.DUAL in modes)
        assertTrue(CameraCaptureMode.PRO in modes)
        assertEquals(8, modes.size)

        assertEquals(10, StudioPortraitMode.entries.size)
        assertTrue(StudioPortraitMode.STAGE_MONO.monochrome)
        assertTrue(StudioPortraitMode.HIGH_KEY_MONO.highKey)

        val caps = CameraCapabilities(
            supportedFps = listOf(24, 30, 60),
            highSpeedFpsOptions = listOf(120, 240)
        )
        assertTrue(caps.supportsHardwareSlowMo)
        assertEquals(240, caps.maxSlowMoFps)

        val defaultState = CameraUiState()
        assertEquals(CameraCaptureMode.VIDEO, defaultState.captureMode)
        assertNotNull(resolveOnboardingPreviewDrawable(0))
        assertNotNull(resolveOnboardingPreviewDrawable(1))
        assertNotNull(resolveOnboardingPreviewDrawable(2))
    }

    @Test
    fun editsColorPanelAndSavedColorsStorePersistCustomSelections() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        KimoSavedColorsStore.ensureLoaded(context)
        KimoSavedColorsStore.addCustomColor(context, 0xFF123456L)
        assertTrue(KimoSavedColorsStore.myColors.value.any { (it and 0x00FFFFFFL) == 0x00123456L })
        assertEquals(20, KIMO_EDITS_SUGGESTED_COLORS.size)

        var selectedHex = 0xFFFFFFFFL
        composeRule.setContent {
            KimoTheme(themeMode = ThemeMode.DARK) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    KimoEditsColorPanel(
                        selectedHex = selectedHex,
                        onSelectHex = { selectedHex = it },
                        darkChrome = true,
                        hapticsEnabled = false,
                        testTagPrefix = "test_edits_color"
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("test_edits_color_custom_picker").assertIsDisplayed()
        composeRule.onNodeWithTag("test_edits_color_0").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(KIMO_EDITS_SUGGESTED_COLORS.first(), selectedHex)
    }

    @Test
    fun studioMotionPanelRendersVerticalGridsAndFilterMenu() {
        var appliedRecipeId: String? = null
        val clip = EditorClip(
            id = "clip_motion_test",
            assetId = "asset_1",
            label = "Sample Video",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 4_000_000L
        )
        composeRule.setContent {
            KimoTheme(themeMode = ThemeMode.DARK) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    StudioMotionPanel(
                        selectedClip = clip,
                        playheadUs = 500_000L,
                        hapticsEnabled = false,
                        onApplyMotionPreset = {},
                        onApplyMotionRecipe = { appliedRecipeId = it },
                        onAddKeyframeAtPlayhead = { _, _, _ -> },
                        onRemoveKeyframesNearPlayhead = {},
                        onSelectEasingCurve = { _, _ -> },
                        onToggleEffect = {},
                        onUpdateEffectIntensity = { _, _ -> }
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("motion_cat_kinetic").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("motion_recipes_grid").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("motion_recipes_grid").performScrollToNode(hasTestTag("motion_recipe_recipe_01_kinetic_slam"))
        composeRule.onNodeWithTag("motion_recipe_recipe_01_kinetic_slam").performClick()
        composeRule.waitForIdle()
        assertEquals("recipe_01_kinetic_slam", appliedRecipeId)
    }

    @Test
    fun studioDoodlePanelRendersEditsFourTabsBrushesColorAndMotionGrids() {
        var activeBrush = DoodleBrushStyle.SIMPLE_ROUND
        var activeAnim = DoodleAnimationType.DRAW_ON

        composeRule.setContent {
            KimoTheme(themeMode = ThemeMode.DARK) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    StudioDoodlePanel(
                        strokeCount = 1,
                        colorHex = 0xFFFFFFFFL,
                        strokeWidthNorm = 0.018f,
                        brushStyle = activeBrush,
                        opacity = 1.0f,
                        animation = activeAnim,
                        animationSpeed = 1.0f,
                        loopAnimation = true,
                        hapticsEnabled = false,
                        onColorChange = {},
                        onStrokeWidthChange = {},
                        onBrushStyleChange = { activeBrush = it },
                        onOpacityChange = {},
                        onAnimationChange = { activeAnim = it },
                        onAnimationSpeedChange = {},
                        onLoopChange = {},
                        onUndoStroke = {},
                        onClearAll = {},
                        onCommitDoodle = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("doodle_tab_brush").assertIsDisplayed()
        composeRule.onNodeWithTag("doodle_tab_draw").assertIsDisplayed()
        composeRule.onNodeWithTag("doodle_tab_color").assertIsDisplayed()
        composeRule.onNodeWithTag("doodle_tab_animate").assertIsDisplayed()
        composeRule.onNodeWithTag("doodle_brush_filter_button").assertIsDisplayed()
        composeRule.onNodeWithTag("doodle_brush_natural_round").performClick()
        composeRule.waitForIdle()
        assertEquals(DoodleBrushStyle.NATURAL_ROUND, activeBrush)

        composeRule.onNodeWithTag("doodle_tab_color").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("doodle_color_custom_picker").assertIsDisplayed()

        composeRule.onNodeWithTag("doodle_tab_animate").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("doodle_motion_filter_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("doodle_animations_grid").performScrollTo()
        composeRule.onNodeWithTag("doodle_anim_wiggle_boil").performClick()
        composeRule.waitForIdle()
        assertEquals(DoodleAnimationType.WIGGLE_BOIL, activeAnim)
    }

    @Test
    fun fontPickerDrawerAndDynamicBottomNavAndStudioDialRenderCleanly() {
        var chosenFont = "space_grotesk"
        val script = TeleprompterScript(id = "s_p18", title = "Intro", body = "Welcome back to Kimo Creator Studio.")
        composeRule.setContent {
            KimoTheme(themeMode = ThemeMode.LIGHT) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    FloatingGlassBottomNavBar(
                        items = listOf(
                            FloatingGlassNavItem("ideas", "Ideas", NavigationIcons.Insights, NavigationIcons.Insights, "nav_ideas"),
                            FloatingGlassNavItem("projects", "Projects", NavigationIcons.Saved, NavigationIcons.Saved, "nav_projects"),
                            FloatingGlassNavItem("camera", "Camera", NavigationIcons.Create, NavigationIcons.Create, "nav_camera")
                        ),
                        selectedIndex = 1,
                        hapticsEnabled = false,
                        onSelectIndex = {}
                    )
                    CameraStudioDialSelector(
                        selectedMode = StudioPortraitMode.STUDIO_LIGHT,
                        blurIntensity = 0.65f,
                        hapticsEnabled = false,
                        onSelectMode = {},
                        onChangeBlur = {}
                    )
                    TeleprompterOverlay(
                        config = TeleprompterConfig(visible = true, isExpanded = true),
                        scripts = listOf(script),
                        activeScript = script,
                        isScrolling = false,
                        resetNonce = 0,
                        voiceFollowingAvailableOffline = false,
                        voiceFollowingListening = false,
                        onUpdateConfig = {},
                        onSetScrolling = {},
                        onResetScroll = {},
                        onSelectScript = {},
                        onSaveScript = { _, _, _, _ -> },
                        onDeleteScript = {},
                        onImportTextFile = {},
                        onSetVoiceListening = {},
                        onClose = {}
                    )
                    StudioFontPickerDrawer(
                        selectedFontKey = chosenFont,
                        hapticsEnabled = false,
                        onSelectFontKey = { chosenFont = it },
                        onDismiss = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_projects").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_studio_dial").assertExists()
        composeRule.onNodeWithTag("teleprompter_drag_handle").assertExists()
        composeRule.onNodeWithTag("font_picker_filter_button").assertIsDisplayed()
        composeRule.onNodeWithTag("font_picker_list").assertIsDisplayed()
    }
}
