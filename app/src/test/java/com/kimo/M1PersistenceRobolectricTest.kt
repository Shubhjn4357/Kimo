package com.kimo

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.kimo.core.database.AccentPalette
import com.kimo.core.database.KimoDatabase
import com.kimo.core.database.SettingsRepository
import com.kimo.core.database.ThemeMode
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.CreationMode
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.ModelInstallStatus
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.storage.ModelRegistryRepository
import com.kimo.core.storage.ProjectRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class M1PersistenceRobolectricTest {

    private lateinit var context: Context
    private lateinit var database: KimoDatabase
    private lateinit var projectRepository: ProjectRepository
    private lateinit var modelRegistryRepository: ModelRegistryRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, KimoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        projectRepository = ProjectRepository(context, database.projectDao())
        modelRegistryRepository = ModelRegistryRepository(database.modelRegistryDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `create reopen rename duplicate and delete project locally`() = runTest {
        val created = projectRepository.createProject(
            name = "Launch Teaser",
            notes = "Voiceover script in Hindi and English",
            creationMode = CreationMode.VIDEO_EDIT,
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            resolution = ExportResolution.FHD_1080P,
            noiseCleanEnabled = true,
            noiseCleanPreset = NoiseCleanPreset.MAX_CROWD_CUT
        )

        val loaded = projectRepository.loadProject(created.id)
        assertNotNull(loaded)
        assertEquals("Launch Teaser", loaded?.name)
        assertEquals(AspectRatioPreset.PORTRAIT_9_16, loaded?.aspectRatio)
        assertEquals(6, loaded?.tracks?.size)

        projectRepository.renameProject(created.id, "Launch Teaser v2")
        val renamed = projectRepository.loadProject(created.id)
        assertEquals("Launch Teaser v2", renamed?.name)

        val copy = projectRepository.duplicateProject(created.id)
        assertNotNull(copy)
        assertEquals("Launch Teaser v2 (Copy)", copy?.name)

        val allProjects = projectRepository.observeProjects().first()
        assertEquals(2, allProjects.size)

        projectRepository.deleteProject(created.id)
        assertNull(projectRepository.loadProject(created.id))
        assertEquals(1, projectRepository.observeProjects().first().size)
    }

    @Test
    fun `seed model catalog in Room with verified digests`() = runTest {
        modelRegistryRepository.ensureSeeded()
        val seeded = modelRegistryRepository.observeInstalledStates().first()
        assertEquals(modelRegistryRepository.catalog.size, seeded.size)

        val shruti = seeded.firstOrNull { it.id == "shruti_hi_en" }
        assertNotNull(shruti)
        assertEquals(ModelInstallStatus.NOT_DOWNLOADED.name, shruti?.installStatus)
        assertTrue(!shruti?.verifiedSha256.isNullOrBlank())

        val tts = seeded.firstOrNull { it.id == "android_offline_tts" }
        assertEquals(ModelInstallStatus.INSTALLED.name, tts?.installStatus)
    }

    @Test
    fun `settings datastore persists theme dynamic color and noise clean defaults`() = runTest {
        val settingsRepo = SettingsRepository(context)
        settingsRepo.setOnboardingCompleted(true)
        settingsRepo.setThemeMode(ThemeMode.LIGHT)
        settingsRepo.setDynamicColorEnabled(true)
        settingsRepo.setAccentPalette(AccentPalette.LAVENDER_SKY)
        settingsRepo.setDefaultNoiseCleanPreset(NoiseCleanPreset.MAX_CROWD_CUT)
        settingsRepo.setInferenceThreads(4)
        settingsRepo.setTimelineHeightFraction(0.62f)

        val current = settingsRepo.settingsFlow.first()
        assertTrue(current.onboardingCompleted)
        assertEquals(ThemeMode.LIGHT, current.themeMode)
        assertTrue(current.dynamicColorEnabled)
        assertEquals(AccentPalette.LAVENDER_SKY, current.accentPalette)
        assertEquals(NoiseCleanPreset.MAX_CROWD_CUT, current.defaultNoiseCleanPreset)
        assertEquals(4, current.inferenceThreads)
        assertEquals(0.62f, current.timelineHeightFraction, 0.001f)

        settingsRepo.setTimelineHeightFraction(0.95f)
        assertEquals(0.70f, settingsRepo.settingsFlow.first().timelineHeightFraction, 0.001f)
        settingsRepo.setTimelineHeightFraction(0.10f)
        assertEquals(0.10f, settingsRepo.settingsFlow.first().timelineHeightFraction, 0.001f)
        settingsRepo.setTimelineHeightFraction(-0.20f)
        assertEquals(0.0f, settingsRepo.settingsFlow.first().timelineHeightFraction, 0.001f)
    }
}
