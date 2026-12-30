package com.kimo

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.media3.common.util.UnstableApi
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.kimo.core.audio.DeepFilterAudioProcessor
import com.kimo.core.audio.DeviceAudioTierDetector
import com.kimo.core.audio.SoundLibraryCatalog
import com.kimo.core.audio.StudioAudioCleanupChainFactory
import com.kimo.core.database.KimoDatabase
import com.kimo.core.media.LocalStickerGraphicPack
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.CreationMode
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.ImageMaskShape
import com.kimo.core.model.KenBurnsPreset
import com.kimo.core.model.Keyframe
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.TrackType
import com.kimo.core.model.TransformSpec
import com.kimo.core.storage.ProjectRecoveryDraft
import com.kimo.core.storage.ProjectRecoveryManager
import com.kimo.core.storage.ProjectRepository
import com.kimo.core.timeline.EditHistoryEntry
import com.kimo.design.tokens.KimoTheme
import com.kimo.features.studio.StudioEditHistoryDialog
import com.kimo.features.studio.StudioRecoveryDraftDialog
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase20RobolectricCujTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: KimoDatabase
    private lateinit var recoveryManager: ProjectRecoveryManager
    private lateinit var repository: ProjectRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, KimoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        recoveryManager = ProjectRecoveryManager(context)
        repository = ProjectRepository(context, database.projectDao(), recoveryManager)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `schema v1 migrates to v2 with normalized IDs and bounds and persists non-destructive edits`() = runTest {
        val legacyV1 = EditorProject(
            id = "proj_legacy_v1",
            name = "Legacy v1 Project",
            version = 1,
            tracks = listOf(
                EditorTrack(
                    id = "",
                    name = "Video",
                    type = TrackType.VIDEO,
                    clips = listOf(
                        EditorClip(
                            id = "",
                            assetId = "ast_1",
                            timelineStartUs = -500_000L,
                            sourceStartUs = 0L,
                            sourceEndUs = 50L,
                            speed = 99f,
                            keyframes = listOf(Keyframe(id = "", timeOffsetUs = -100L, property = KeyframeProperty.SCALE, value = 1.2f))
                        )
                    )
                )
            ),
            assets = listOf(
                MediaAsset(id = "", uri = "file:///tmp/src.mp4", displayName = "src.mp4", mediaType = MediaType.VIDEO)
            )
        )

        val migrated = repository.migrateIfNeeded(legacyV1)
        assertEquals(EditorProject.CURRENT_SCHEMA_VERSION, migrated.version)
        assertTrue(migrated.tracks.first().id.isNotBlank())
        val normClip = migrated.tracks.first().clips.first()
        assertTrue(normClip.id.isNotBlank())
        assertEquals(0L, normClip.timelineStartUs)
        assertTrue(normClip.sourceEndUs >= 100_000L)
        assertEquals(8.0f, normClip.speed, 0.001f)
        assertTrue(normClip.keyframes.first().id.isNotBlank())
        assertEquals(0L, normClip.keyframes.first().timeOffsetUs)
        assertTrue(migrated.assets.first().id.isNotBlank())

        // Save non-destructive edits + thumbnail + favorite and verify persistence
        val created = repository.createProject(
            name = "NDE Persist",
            notes = "Check non-destructive roundtrip",
            creationMode = CreationMode.VIDEO_EDIT,
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            resolution = ExportResolution.FHD_1080P,
            noiseCleanEnabled = true,
            noiseCleanPreset = NoiseCleanPreset.STUDIO_SPEECH
        )
        val updatedProject = created.copy(
            tracks = created.tracks.map { track ->
                if (track.type == TrackType.VIDEO) {
                    track.copy(
                        clips = listOf(
                            EditorClip(
                                id = "c_nde",
                                assetId = "ast_orig",
                                label = "Untouched Source",
                                timelineStartUs = 0L,
                                sourceStartUs = 0L,
                                sourceEndUs = 3_000_000L,
                                transform = TransformSpec(scaleX = 1.4f, scaleY = 1.4f, rotationDegrees = 15f),
                                colorGrade = ColorGradeSpec(enabled = true, exposure = 0.3f, saturation = 0.2f),
                                audioEnhancement = AudioEnhancementSpec(noiseCleanEnabled = true, pitchFactor = 0.9f),
                                imageMaskShape = ImageMaskShape.CIRCLE,
                                borderWidthDp = 3f,
                                kenBurnsPreset = KenBurnsPreset.ZOOM_IN_SLOW
                            )
                        )
                    )
                } else track
            }
        )
        val thumbFile = File(context.cacheDir, "custom_thumb_test.png").apply {
            writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        }
        repository.saveProject(updatedProject)
        repository.toggleFavorite(created.id)
        repository.updateProjectThumbnail(
            projectId = created.id,
            thumbnailFilePath = thumbFile.absolutePath,
            isExportThumbnail = false
        )

        val reloaded = repository.loadProject(created.id)
        assertNotNull(reloaded)
        val reloadedClip = reloaded!!.tracks.first { it.type == TrackType.VIDEO }.clips.first()
        assertEquals(0.3f, reloadedClip.colorGrade.exposure, 0.001f)
        assertEquals(1.4f, reloadedClip.transform.scaleX, 0.001f)
        assertEquals(ImageMaskShape.CIRCLE, reloadedClip.imageMaskShape)

        val entity = repository.observeProjects().first().first { it.id == created.id }
        assertTrue(entity.isFavorite)
        assertEquals(android.net.Uri.fromFile(thumbFile).toString(), entity.thumbnailUri)
        thumbFile.delete()
    }

    @Test
    fun `atomic recovery draft saves reads detects newer checkpoints and clears on clean commit`() = runTest {
        val created = repository.createProject(
            name = "Recovery Target",
            notes = "",
            creationMode = CreationMode.VIDEO_EDIT,
            aspectRatio = AspectRatioPreset.LANDSCAPE_16_9,
            resolution = ExportResolution.FHD_1080P,
            noiseCleanEnabled = true,
            noiseCleanPreset = NoiseCleanPreset.STUDIO_SPEECH
        )

        val edited = created.copy(name = "Recovery Target (Edited)")
        recoveryManager.writeDraft(edited, actionLabel = "Color grade tweak")

        val read = recoveryManager.readDraft(created.id)
        assertNotNull(read)
        assertEquals("Color grade tweak", read!!.lastActionLabel)
        assertEquals("Recovery Target (Edited)", read.project.name)

        // Newer check triggers when committed timestamp is >1s older than draft
        assertNotNull(recoveryManager.hasNewerRecoveryDraft(created.id, read.savedAtMs - 5_000L))
        assertNull(recoveryManager.hasNewerRecoveryDraft(created.id, read.savedAtMs))

        // Clean commit via repository clears pending recovery draft automatically
        repository.saveProject(edited)
        assertNull(recoveryManager.readDraft(created.id))
    }

    @Test
    fun `offline sticker PNG generator and sound library WAV synthesizer attach cleanly`() = runTest {
        val base = EditorProject(id = "p_assets", name = "Local Packs")

        // 1. Offline transparent PNG sticker generation (verify real PNG signature + RGBA color type 6)
        val firstSticker = LocalStickerGraphicPack.builtInGraphics.first()
        val (spec, pngFile) = LocalStickerGraphicPack.ensureGraphicPngFile(context, firstSticker.id)
        assertTrue(pngFile.exists() && pngFile.length() > 100L)
        val bytes = pngFile.readBytes()
        assertEquals(0x89.toByte(), bytes[0])
        assertEquals('P'.code.toByte(), bytes[1])
        assertEquals('N'.code.toByte(), bytes[2])
        assertEquals('G'.code.toByte(), bytes[3])
        assertEquals(6.toByte(), bytes[25]) // PNG IHDR color type 6 = Truecolor with Alpha (RGBA)
        val decoded = BitmapFactory.decodeFile(pngFile.absolutePath)
        assertNotNull(decoded)

        val (withSticker, _) = LocalStickerGraphicPack.attachGraphicToProject(
            context = context,
            project = base,
            specId = spec.id,
            insertAtUs = 500_000L
        )
        assertTrue(withSticker.tracks.any { t -> t.type == spec.trackType && t.clips.isNotEmpty() })

        // 2. Offline SoundLibraryCatalog WAV generation + project attachment
        val sfx = SoundLibraryCatalog.builtInSounds.first()
        val readyItem = SoundLibraryCatalog.ensureSoundFileReady(context, sfx)
        val wavFile = File(readyItem.localPath!!)
        assertTrue(wavFile.exists() && wavFile.length() > 44L)
        val withSound = SoundLibraryCatalog.attachSoundToProject(
            project = withSticker,
            item = readyItem,
            startUs = 0L
        )
        assertTrue(withSound.tracks.any { t -> t.clips.any { c -> c.label == sfx.name } })

        // 3. DeviceAudioTierDetector, recommended LoadControl & full 4-step DeepFilterNet chain work cleanly
        val tier = DeviceAudioTierDetector.detectTier(context)
        val loadControl = DeviceAudioTierDetector.recommendedLoadControl(tier)
        assertNotNull(loadControl)
        val deepFilter = DeepFilterAudioProcessor(context = null, initialAttenuationLimitDb = 35f, initialEnabled = true)
        val chain = StudioAudioCleanupChainFactory.buildAudioCleanupChain(deepFilterProcessor = deepFilter)
        assertEquals(4, chain.size)
        assertTrue(chain.last() === deepFilter)
    }

    @Test
    fun `edit history dialog renders checkpoints and invokes jump action`() {
        val base = EditorProject(id = "p_dialog", name = "Dialog Project")
        val entries = listOf(
            EditHistoryEntry(index = 0, label = "Trim clip", timestampMs = 1_700_000_000_000L, snapshot = base),
            EditHistoryEntry(index = 1, label = "Add keyframe", timestampMs = 1_700_000_010_000L, snapshot = base)
        )
        var jumpedIndex = -1

        composeRule.setContent {
            KimoTheme {
                StudioEditHistoryDialog(
                    entries = entries,
                    hapticsEnabled = false,
                    onJumpToIndex = { jumpedIndex = it },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("studio_edit_history_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Trim clip").assertIsDisplayed()
        composeRule.onNodeWithTag("studio_edit_history_list").performScrollToNode(hasTestTag("history_entry_0"))
        composeRule.onNodeWithTag("history_entry_0").performClick()
        assertEquals(0, jumpedIndex)
    }

    @Test
    fun `recovery draft dialog renders checkpoint details and invokes restore action`() {
        val base = EditorProject(id = "p_dialog_rec", name = "Recovery Dialog Project")
        var restoredClicked = false

        val draft = ProjectRecoveryDraft(
            projectId = base.id,
            savedAtMs = 1_700_000_020_000L,
            lastActionLabel = "Split video clip",
            project = base
        )
        composeRule.setContent {
            KimoTheme {
                StudioRecoveryDraftDialog(
                    draft = draft,
                    hapticsEnabled = false,
                    onRestoreDraft = { restoredClicked = true },
                    onDiscardDraft = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("studio_recovery_draft_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("recovery_restore_button").performClick()
        assertTrue(restoredClicked)
    }
}
