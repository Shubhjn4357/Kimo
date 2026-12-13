package com.kimo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.BrandKitSpec
import com.kimo.core.model.BrandWatermarkPosition
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.TrackType
import com.kimo.core.storage.BrandKitRepository
import com.kimo.core.thumbnail.ThumbnailPresetSize
import com.kimo.core.thumbnail.ThumbnailStudioEngine
import com.kimo.design.tokens.KimoTheme
import com.kimo.features.studio.StudioBrandKitDrawer
import com.kimo.features.studio.StudioCoverStudioDrawer
import com.kimo.features.thumbnail.ThumbnailStudioScreen
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProBrandKitAndCoverStudioTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun makeProjectWithVideo(
        id: String = "proj_test",
        aspect: AspectRatioPreset = AspectRatioPreset.PORTRAIT_9_16,
        projWidth: Int = 1080,
        projHeight: Int = 1920,
        videoWidth: Int = 1080,
        videoHeight: Int = 1920,
        rotation: Int = 0
    ): EditorProject {
        val asset = MediaAsset(
            id = "asset_v1",
            uri = "file:///tmp/video.mp4",
            displayName = "clip.mp4",
            mediaType = MediaType.VIDEO,
            durationUs = 10_000_000L,
            width = videoWidth,
            height = videoHeight,
            rotation = rotation
        )
        val clip = EditorClip(
            id = "clip_v1",
            assetId = asset.id,
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 10_000_000L
        )
        return EditorProject(
            id = id,
            name = "Launch Reel",
            aspectRatio = aspect,
            width = projWidth,
            height = projHeight,
            assets = listOf(asset),
            tracks = listOf(
                EditorTrack(id = "t_v1", type = TrackType.VIDEO, name = "Video", clips = listOf(clip))
            )
        )
    }

    @Test
    fun resolveVideoAutoAspect_matchesLandscapeVerticalRotatedSquareAnd4x5() {
        // 1. Landscape 16:9 video in default project auto-frames to 16:9
        val landscapeProj = makeProjectWithVideo(videoWidth = 1920, videoHeight = 1080, rotation = 0)
        val landscapeAspect = ThumbnailStudioEngine.resolveVideoAutoAspect(landscapeProj)
        assertEquals(ThumbnailPresetSize.YOUTUBE_16_9, landscapeAspect.matchedPreset)
        assertEquals(1920, landscapeAspect.width)
        assertEquals(1080, landscapeAspect.height)
        assertEquals("16:9", landscapeAspect.aspectLabel)

        // 2. Rotated 90° 1920x1080 video (portrait phone recording) auto-frames to 9:16
        val rotatedVerticalProj = makeProjectWithVideo(videoWidth = 1920, videoHeight = 1080, rotation = 90)
        val verticalAspect = ThumbnailStudioEngine.resolveVideoAutoAspect(rotatedVerticalProj)
        assertEquals(ThumbnailPresetSize.REELS_9_16, verticalAspect.matchedPreset)
        assertEquals(1080, verticalAspect.width)
        assertEquals(1920, verticalAspect.height)
        assertEquals("9:16", verticalAspect.aspectLabel)

        // 3. Square 1:1 project auto-frames to 1:1
        val squareProj = makeProjectWithVideo(
            aspect = AspectRatioPreset.SQUARE_1_1,
            projWidth = 1080,
            projHeight = 1080,
            videoWidth = 1080,
            videoHeight = 1080
        )
        val squareAspect = ThumbnailStudioEngine.resolveVideoAutoAspect(squareProj)
        assertEquals(ThumbnailPresetSize.SOCIAL_SQUARE, squareAspect.matchedPreset)
        assertEquals(1080, squareAspect.width)
        assertEquals(1080, squareAspect.height)

        // 4. 4:5 Portrait video auto-frames to 4:5 (1080x1350)
        val fourFiveProj = makeProjectWithVideo(videoWidth = 1080, videoHeight = 1350)
        val fourFiveAspect = ThumbnailStudioEngine.resolveVideoAutoAspect(fourFiveProj)
        assertEquals(ThumbnailPresetSize.PORTRAIT_4_5, fourFiveAspect.matchedPreset)
        assertEquals(1080, fourFiveAspect.width)
        assertEquals(1350, fourFiveAspect.height)
        assertEquals("4:5", fourFiveAspect.aspectLabel)
    }

    @Test
    fun brandKitRepository_savesSwitchesDeletesProfilesAndExtractsLogoColors(): Unit = runBlocking {
        val repo = BrandKitRepository(context)
        val customA = BrandKitSpec(
            id = "brand_alpha",
            brandName = "Alpha Media",
            tagline = "@alphamedia",
            primaryColorHex = 0xFFFF5500,
            secondaryColorHex = 0xFF00D4FF,
            fontKey = "bebas_neue",
            watermarkPosition = BrandWatermarkPosition.BOTTOM_LEFT,
            watermarkScale = 1.25f,
            watermarkOpacity = 0.72f,
            watermarkEnabled = true
        )
        val savedA = repo.saveBrandProfile(customA, createNew = false)
        assertEquals("Alpha Media", savedA.brandName)
        assertTrue(repo.brandProfiles.value.any { it.id == "brand_alpha" && it.tagline == "@alphamedia" })

        val savedB = repo.saveBrandProfile(customA.copy(brandName = "Beta Labs"), createNew = true)
        assertNotEquals(savedA.id, savedB.id)
        assertTrue(repo.brandProfiles.value.any { it.id == savedB.id && it.brandName == "Beta Labs" })

        repo.deleteBrandProfile(savedB.id)
        assertFalse(repo.brandProfiles.value.any { it.id == savedB.id })

        // Verify offline dominant logo color extraction on a vivid two-tone PNG
        val logoFile = File(context.cacheDir, "test_brand_logo.png")
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawRect(0f, 0f, 32f, 64f, Paint().apply { color = Color.rgb(240, 48, 64) })
        canvas.drawRect(32f, 0f, 64f, 64f, Paint().apply { color = Color.rgb(24, 196, 224) })
        logoFile.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()

        val extracted = BrandKitRepository.extractBrandColorsFromImage(logoFile.absolutePath)
        assertNotNull("Expected extracted primary/secondary palette from logo", extracted)
        assertNotEquals(extracted!!.first, extracted.second)
        logoFile.delete()
        Unit
    }

    @Test
    fun renderStyledCoverFromSource_bakesExactAutoAspectWithTitleAndLogoWatermark(): Unit = runBlocking {
        // Create source photo and logo files
        val srcPhoto = File(context.cacheDir, "test_cover_src.jpg")
        val srcBmp = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(32, 48, 86))
        }
        srcPhoto.outputStream().use { srcBmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        srcBmp.recycle()

        val logoFile = File(context.cacheDir, "test_watermark_logo.png")
        val logoBmp = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(255, 200, 32))
        }
        logoFile.outputStream().use { logoBmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        logoBmp.recycle()

        val kit = BrandKitSpec(
            brandName = "Studio Pro",
            fontKey = "space_grotesk",
            logoAssetId = logoFile.absolutePath,
            watermarkPosition = BrandWatermarkPosition.TOP_LEFT,
            watermarkScale = 1.2f,
            watermarkOpacity = 0.9f,
            watermarkEnabled = true
        )

        val outPath = ThumbnailStudioEngine.renderStyledCoverFromSource(
            context = context,
            projectId = "proj_bake",
            sourceImagePath = srcPhoto.absolutePath,
            width = 1280,
            height = 720,
            title = "PRO WORKFLOW 2026",
            styleId = "bold_hook",
            accentColorHex = 0xFFFFB703,
            fontKey = kit.fontKey,
            brandKit = kit,
            includeBrandLogo = true,
            alsoSaveToGallery = false
        )

        assertNotNull("Styled cover output should be created", outPath)
        val outFile = File(outPath!!)
        assertTrue(outFile.exists() && outFile.length() > 1000L)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(outFile.absolutePath, bounds)
        assertEquals(1280, bounds.outWidth)
        assertEquals(720, bounds.outHeight)

        outFile.delete()
        srcPhoto.delete()
        logoFile.delete()
        Unit
    }

    @Test
    fun studioBrandKitDrawer_rendersLivePreviewProfilesAndAppliesWithSyncFlag() {
        var appliedKit: BrandKitSpec? = null
        var appliedSync = false
        val profileA = BrandKitSpec(
            id = "p_a",
            brandName = "Creator Studio",
            tagline = "@creatorstudio",
            primaryColorHex = 0xFF00E5FF,
            secondaryColorHex = 0xFFFFB703,
            watermarkPosition = BrandWatermarkPosition.BOTTOM_RIGHT
        )
        val profileB = BrandKitSpec(
            id = "p_b",
            brandName = "Podcast Co",
            tagline = "@podcastco",
            primaryColorHex = 0xFFFF4D6D,
            secondaryColorHex = 0xFF34D399
        )

        composeRule.setContent {
            KimoTheme {
                StudioBrandKitDrawer(
                    initialBrandKit = profileA,
                    savedProfiles = listOf(profileA, profileB),
                    hapticsEnabled = false,
                    onImportBrandLogo = { _, _, _ -> },
                    onApplyBrandKit = { kit, _, _, sync ->
                        appliedKit = kit
                        appliedSync = sync
                    },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("brand_kit_live_preview_card").assertIsDisplayed()
        composeRule.onNodeWithTag("brand_profile_chip_p_b").performClick()
        composeRule.onNodeWithTag("brand_kit_apply_button").performScrollTo().performClick()

        assertNotNull(appliedKit)
        assertEquals("Podcast Co", appliedKit?.brandName)
        assertTrue("Sync to project text & subtitles should be enabled by default", appliedSync)
    }

    @Test
    fun studioCoverStudioDrawer_showsAutoAspectAndPreservesCustomPhotoOnSave() {
        var bakedTitle: String? = null
        var bakedUseScrubbedFrame: Boolean? = null

        val landscapeAuto = ThumbnailStudioEngine.resolveVideoAutoAspect(
            makeProjectWithVideo(videoWidth = 1920, videoHeight = 1080)
        )

        composeRule.setContent {
            KimoTheme {
                StudioCoverStudioDrawer(
                    coverPreviewModel = null,
                    aspectRatio = AspectRatioPreset.LANDSCAPE_16_9,
                    autoCoverAspect = landscapeAuto,
                    brandKit = BrandKitSpec(brandName = "Kimo Pro", primaryColorHex = 0xFF00E5FF),
                    hasCustomCoverPhoto = true,
                    totalDurationUs = 12_000_000L,
                    currentPlayheadUs = 2_000_000L,
                    initialCoverTitle = "EPIC LAUNCH",
                    initialCoverStyleId = "bold_hook",
                    initialAccentColorHex = 0xFFFFB703,
                    initialCoverFrameUs = 1_500_000L,
                    filmstripThumbPaths = emptyList(),
                    hapticsEnabled = false,
                    onCaptureFrameAtUs = {},
                    onPickGalleryPhoto = {},
                    onOpenCoverDesigner = {},
                    onSaveCoverMeta = { _, _, _, _ -> },
                    onBakeAndSaveStyledCover = { title, _, _, _, useFrame, _, _ ->
                        bakedTitle = title
                        bakedUseScrubbedFrame = useFrame
                    },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("cover_studio_live_preview").assertIsDisplayed()
        composeRule.onNodeWithText("Auto 16:9 • 1920×1080").assertIsDisplayed()
        composeRule.onNodeWithTag("cover_studio_done_btn").performClick()

        assertEquals("EPIC LAUNCH", bakedTitle)
        assertEquals(
            "Custom cover photo must be preserved when user did not scrub a video frame",
            false,
            bakedUseScrubbedFrame
        )
    }

    @Test
    fun thumbnailStudioScreen_autoMatchesLandscapeVideoAspectOnLaunch() {
        val landscapeProject = makeProjectWithVideo(videoWidth = 1920, videoHeight = 1080)
        composeRule.setContent {
            KimoTheme {
                ThumbnailStudioScreen(
                    project = landscapeProject,
                    initialPlayheadUs = 0L,
                    defaultBrandKit = BrandKitSpec(brandName = "Kimo Studio"),
                    hapticsEnabled = false,
                    onCaptureTimelineFrame = { _, _ -> null },
                    onSaveThumbnailResult = { _, _, _ -> },
                    onSuggestCoverHooks = { listOf("HOOK ONE", "HOOK TWO") },
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("thumb_studio_aspect_label").assertIsDisplayed()
        composeRule.onNodeWithText("Auto 16:9 • 1920×1080").assertIsDisplayed()
        composeRule.onNodeWithTag("thumb_studio_save_button").assertIsDisplayed()
    }

    @Test
    fun simpleHomePageAndDockedBottomNav_renderWithoutFloatingPill() {
        var newProjectClicked = false
        var selectedNav = 0

        composeRule.setContent {
            KimoTheme {
                androidx.compose.material3.Scaffold(
                    bottomBar = {
                        com.kimo.design.components.FloatingGlassBottomNavBar(
                            items = listOf(
                                com.kimo.design.components.FloatingGlassNavItem(
                                    "home",
                                    "Home",
                                    com.kimo.core.ui.icons.NavigationIcons.DashboardSelected,
                                    com.kimo.core.ui.icons.NavigationIcons.Dashboard,
                                    "nav_tab_dashboard"
                                ),
                                com.kimo.design.components.FloatingGlassNavItem(
                                    "camera",
                                    "Camera",
                                    com.kimo.core.ui.icons.NavigationIcons.CameraRingSelected,
                                    com.kimo.core.ui.icons.NavigationIcons.CameraRing,
                                    "nav_tab_create"
                                )
                            ),
                            selectedIndex = selectedNav,
                            hapticsEnabled = false,
                            onSelectIndex = { selectedNav = it }
                        )
                    }
                ) { padding ->
                    com.kimo.features.home.HomeCreationScreen(
                        settings = com.kimo.core.database.AppSettings(),
                        recentProjects = emptyList(),
                        modelCatalog = emptyList(),
                        modelStates = emptyList(),
                        stagedMediaCount = 0,
                        onOpenBulkUpload = { newProjectClicked = true },
                        onCreateProject = { _, _, _, _, _, _, _ -> },
                        onOpenProject = {},
                        onViewAllProjects = {},
                        modifier = androidx.compose.ui.Modifier
                    )
                }
            }
        }

        composeRule.onNodeWithTag("kimo_simple_bottom_nav").assertIsDisplayed()
        composeRule.onNodeWithTag("floating_glass_active_pill").assertDoesNotExist()
        composeRule.onNodeWithTag("home_shortcut_import_takes").assertIsDisplayed().performClick()
        assertTrue(newProjectClicked)
        composeRule.onNodeWithTag("nav_tab_create").performClick()
        assertEquals(1, selectedNav)
    }
}
