package com.kimo

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.kimo.core.database.CameraPreferencesDataStore
import com.kimo.core.database.KimoDatabase
import com.kimo.core.ui.icons.NavigationIcons
import com.kimo.design.components.FloatingGlassBottomNavBar
import com.kimo.design.components.FloatingGlassNavItem
import com.kimo.design.tokens.KimoStickySwatches
import com.kimo.feature.camera.data.repository.CameraStudioRepository
import com.kimo.feature.camera.domain.model.CreatorIdea
import com.kimo.features.ideas.IdeasHubScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase4NavigationAndIdeasHubTest {

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @get:Rule
    val composeRule = createComposeRule(kotlinx.coroutines.test.UnconfinedTestDispatcher())

    @Test
    fun creatorIdeaRepositoryPersistsStickyFieldsAndPinnedOrder() {
        runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, KimoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = CameraStudioRepository(
                context = context,
                scriptDao = db.teleprompterScriptDao(),
                recordingDao = db.cameraRecordingDao(),
                storyboardDao = db.storyboardSceneDao(),
                ideaDao = db.creatorIdeaDao(),
                prefsDataStore = CameraPreferencesDataStore(context)
            )
            repo.upsertIdea(
                CreatorIdea(
                    id = "idea_regular",
                    title = "B-Roll List",
                    body = "Coffee pour + rooftop skyline",
                    collectionName = "B-Roll",
                    stickyColorHex = KimoStickySwatches.presets[1].paperHex,
                    isPinned = false
                )
            )
            repo.upsertIdea(
                CreatorIdea(
                    id = "idea_pinned",
                    title = "Spring Outfits Hook",
                    body = "Transitions and effects",
                    collectionName = "Hooks",
                    stickyColorHex = KimoStickySwatches.presets[0].paperHex,
                    stickyOverlayNote = "camera angle is a good hook",
                    isPinned = true
                )
            )

            val saved = repo.ideasFlow.first()
            assertEquals(2, saved.size)
            assertEquals("idea_pinned", saved[0].id)
            assertEquals("Hooks", saved[0].collectionName)
            assertEquals("camera angle is a good hook", saved[0].stickyOverlayNote)
            assertTrue(saved[0].isPinned)
            assertEquals(KimoStickySwatches.presets[1].paperHex, saved[1].stickyColorHex)
        } finally {
            db.close()
        }
        }
    }

    @Test
    fun migration5To6AddsStickyColumnsWithSafeDefaults() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_kimo_m5_6_${System.nanoTime()}.db"
        val callback = object : SupportSQLiteOpenHelper.Callback(5) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `creator_ideas` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `body` TEXT NOT NULL,
                        `kind` TEXT NOT NULL,
                        `isFavorite` INTEGER NOT NULL,
                        `linkedAssetPath` TEXT,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `creator_ideas` (`id`, `title`, `body`, `kind`, `isFavorite`, `linkedAssetPath`, `updatedAtMs`)
                    VALUES ('legacy_1', 'Old Hook', 'Keep this', 'IDEA', 1, NULL, 12345)
                    """.trimIndent()
                )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(callback)
                .build()
        )
        try {
            val db = helper.writableDatabase
            KimoDatabase.MIGRATION_5_6.migrate(db)
            db.query("SELECT id, collectionName, stickyOverlayNote, isPinned, stickyColorHex FROM creator_ideas WHERE id = 'legacy_1'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("legacy_1", cursor.getString(0))
                assertEquals("General", cursor.getString(1))
                assertEquals("", cursor.getString(2))
                assertEquals(0, cursor.getInt(3))
                assertEquals(0xFFC5B9FFL, cursor.getLong(4))
            }
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun ideasHubScreenDisplaysTilesMasonryAndCollectionFilters() {
        runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, KimoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = CameraStudioRepository(
                context = context,
                scriptDao = db.teleprompterScriptDao(),
                recordingDao = db.cameraRecordingDao(),
                storyboardDao = db.storyboardSceneDao(),
                ideaDao = db.creatorIdeaDao(),
                prefsDataStore = CameraPreferencesDataStore(context)
            )
            repo.upsertIdea(
                CreatorIdea(
                    id = "s1",
                    title = "Outfits for Spring",
                    body = "Fast cut transitions",
                    collectionName = "Hooks"
                )
            )
            repo.upsertIdea(
                CreatorIdea(
                    id = "s2",
                    title = "Golden Hour Drone",
                    body = "Slow reveal",
                    collectionName = "B-Roll"
                )
            )

            composeRule.setContent {
                MaterialTheme {
                    IdeasHubScreen(
                        projects = emptyList(),
                        templatePresets = emptyList(),
                        cameraRepository = repo,
                        hapticsEnabled = false,
                        onOpenCamera = {},
                        onOpenImportMedia = {},
                        onOpenProject = {},
                        onOpenTakeInEditor = {},
                        onLaunchCameraWithScript = {},
                        onLaunchCameraWithFilter = {},
                        onUseTemplate = {},
                        onOpenSavedVault = {},
                        onOpenClipStudio = {},
                        onOpenSettings = {}
                    )
                }
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("ideas_hub_screen").assertIsDisplayed()
            composeRule.onNodeWithTag("ideas_tile_stickies").assertIsDisplayed()
            composeRule.onNodeWithTag("ideas_tile_saved").assertIsDisplayed()
            composeRule.onNodeWithTag("ideas_tile_collections").assertIsDisplayed()
            composeRule.onNodeWithTag("idea_sticky_card_s1").assertIsDisplayed()
            composeRule.onNodeWithTag("idea_sticky_card_s2").assertIsDisplayed()

            // Switch to Collections and filter by Hooks
            composeRule.onNodeWithTag("ideas_tile_collections").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("ideas_collection_hooks").assertIsDisplayed().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("idea_sticky_card_s1").assertIsDisplayed()

            // Switch to Saved Vault tab
            composeRule.onNodeWithTag("ideas_tile_saved").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("ideas_saved_vault").assertIsDisplayed()
        } finally {
            db.close()
        }
        }
    }

    @Test
    fun fiveDestinationFloatingGlassNavBarSwitchesAllPrimaryTabs() {
        var selectedIndex = 0
        val items = listOf(
            FloatingGlassNavItem("ideas", "Ideas", NavigationIcons.IdeasSelected, NavigationIcons.Ideas, "nav_tab_ideas"),
            FloatingGlassNavItem("inspiration", "Inspiration", NavigationIcons.InspirationSelected, NavigationIcons.Inspiration, "nav_tab_templates"),
            FloatingGlassNavItem("projects", "Projects", NavigationIcons.ProjectsGridSelected, NavigationIcons.ProjectsGrid, "nav_tab_projects"),
            FloatingGlassNavItem("camera", "Camera", NavigationIcons.CameraRingSelected, NavigationIcons.CameraRing, "nav_tab_create"),
            FloatingGlassNavItem("settings", "Settings", NavigationIcons.SettingsSelected, NavigationIcons.Settings, "nav_tab_settings")
        )

        composeRule.setContent {
            MaterialTheme {
                FloatingGlassBottomNavBar(
                    items = items,
                    selectedIndex = selectedIndex,
                    hapticsEnabled = false,
                    onSelectIndex = { selectedIndex = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_tab_ideas").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_templates").assertIsDisplayed().performClick()
        assertEquals(1, selectedIndex)
        composeRule.onNodeWithTag("nav_tab_projects").assertIsDisplayed().performClick()
        assertEquals(2, selectedIndex)
        composeRule.onNodeWithTag("nav_tab_create").assertIsDisplayed().performClick()
        assertEquals(3, selectedIndex)
        composeRule.onNodeWithTag("nav_tab_settings").assertIsDisplayed().performClick()
        assertEquals(4, selectedIndex)
    }
}
